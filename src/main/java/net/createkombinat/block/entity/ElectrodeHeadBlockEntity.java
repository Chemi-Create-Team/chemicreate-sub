package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.createkombinat.registry.CEElectrolysis;
import net.createkombinat.registry.CEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Carries one top cell's electrode plates, the asbestos diaphragm and the metal won on them. The rack travels by itself between raised (0)
 * and lowered (1); the stack runs only with every rack lowered, and plates and metal change hands only with the rack raised.
 */
public class ElectrodeHeadBlockEntity extends ElectrolysisControllerBlockEntity implements IHaveGoggleInformation {
    /** Travel per tick: a full stroke takes 16 ticks. */
    private static final float STROKE = 1 / 16f;
    private boolean lower;
    private float position, previousPosition;

    public final ItemStackHandler electrodes = new ItemStackHandler(3) {
        @Override public int getSlotLimit(int slot) { return slot == 2 ? 64 : ElectrolysisProcess.PLATES_PER_HEAD; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is((slot == 0 ? CEElectrolysis.ELECTRODE_PLATE : slot == 1 ? CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE : CEItems.ASBESTOS).get());
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot < 2 && plates() + stack.getCount() > ElectrolysisProcess.PLATES_PER_HEAD) {
                int room = Math.max(0, ElectrolysisProcess.PLATES_PER_HEAD - plates());
                var remainder = super.insertItem(slot, stack.copyWithCount(room), simulate);
                return stack.copyWithCount(stack.getCount() - room + remainder.getCount());
            }
            return super.insertItem(slot, stack, simulate);
        }
        @Override protected void onContentsChanged(int slot) {
            changed();
            var owner = controller();if (slot < 2 && owner != null) owner.electrodeInventoryChanged();
        }
    };
    public final ItemStackHandler deposits = new ItemStackHandler(ElectrolysisProcess.PLATES_PER_HEAD);
    public final ItemStackHandler legacy = new ItemStackHandler(3);

    public int activePlates(ElectrolysisProcess recipe) { return recipe.electrowinning() ? cleanPlates() : plates(); }
    public int cleanPlates() { return electrodes.getStackInSlot(0).getCount() + cleanSteel(); }
    public int cleanSteel() { return electrodes.getStackInSlot(1).getCount(); }
    public ItemStack firstDeposit() {
        for (int i = 0; i < deposits.getSlots(); i++) if (!deposits.getStackInSlot(i).isEmpty()) return deposits.getStackInSlot(i);
        return ItemStack.EMPTY;
    }
    public int deposited() {
        int count = 0;
        for (int i = 0; i < deposits.getSlots(); i++) if (!deposits.getStackInSlot(i).isEmpty()) count++;
        return count;
    }
    public int metalStored() {
        int count = 0;
        for (int i = 0; i < deposits.getSlots(); i++) {
            var deposit = CEElectrolysis.Deposit.of(deposits.getStackInSlot(i));
            if (deposit != null) count += deposit.amount;
        }
        return count;
    }

    public boolean deposit(ElectrolysisProcess recipe, int cycles, boolean execute) {
        var metal = CEElectrolysis.Deposit.of(recipe);
        if (metal == null || cycles <= 0 || cycles > cleanPlates() || plates() > ElectrolysisProcess.PLATES_PER_HEAD) return false;
        if (!execute) return true;
        for (int i = 0; i < deposits.getSlots() && cycles > 0; i++) {
            if (!deposits.getStackInSlot(i).isEmpty()) continue;
            int slot = cleanSteel() > 0 ? 1 : 0;
            deposits.setStackInSlot(i, metal.plate(slot == 1));
            electrodes.extractItem(slot, 1, false);
            cycles--;
        }
        return true;
    }

    public ItemStack takeDeposit(boolean simulate) {
        if (!raised() || lower || level == null || level.isClientSide || level.getBlockEntity(worldPosition) != this) return ItemStack.EMPTY;
        for (int i = 0; i < deposits.getSlots(); i++) {
            var stack = deposits.extractItem(i, 1, simulate);
            if (stack.isEmpty()) continue;
            if (!simulate) {
                changed();
                var owner = controller();
                if (owner != null) owner.electrodeInventoryChanged();
            }
            return stack;
        }
        return ItemStack.EMPTY;
    }

    public ElectrodeHeadBlockEntity(BlockPos pos, BlockState state) { super(pos, state); }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public int plates() { return cleanPlates() + deposited(); }
    public int stainlessSteel() {
        int count = cleanSteel();
        for (int i = 0; i < deposits.getSlots(); i++) {
            var stack = deposits.getStackInSlot(i);
            var deposit = CEElectrolysis.Deposit.of(stack);
            if (deposit != null && deposit.stainless(stack)) count++;
        }
        return count;
    }
    public boolean lowered() { return position >= 1; }
    public boolean raised() { return position <= 0; }
    /** On its way down after START. */
    public boolean lowering() { return lower && !lowered(); }
    public float position(float partialTicks) { return previousPosition + (position - previousPosition) * partialTicks; }

    private void changed() { setChanged();if (level != null && !level.isClientSide) sendData(); }

    public void bind(BlockPos owner, boolean running) {
        super.bind(owner);
        lower(running);
    }
    public ElectrolysisControllerBlockEntity controller() {
        return controller != null && level != null && level.hasChunkAt(controller)
            && level.getBlockEntity(controller) instanceof ElectrolysisControllerBlockEntity owner && owner.formed() ? owner : null;
    }
    public void lower(boolean down) {
        if (lower == down) return;
        lower = down;changed();
    }

    @Override public void initialize() {
        super.initialize();
        if (level instanceof net.minecraft.server.level.ServerLevel server)
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    @Override public void tick() {
        super.tick();
        move();
        if (!level.isClientSide) for (int i = 0; i < legacy.getSlots(); i++) {
            var stack = legacy.extractItem(i, 64, false);
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, worldPosition, stack);
                setChanged();
            }
        }
    }

    /** One tick of travel towards the asked-for end of the stroke. */
    public void move() {
        previousPosition = position;
        float target = lower ? 1 : 0;
        if (position == target) return;
        position = position < target ? Math.min(target, position + STROKE) : Math.max(target, position - STROKE);
        if (level == null || level.isClientSide || position != target) return;
        var owner = controller();if (owner != null) owner.electrodeInventoryChanged();
        level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, .3f, lower ? .7f : .9f);
        changed();
    }

    public ItemInteractionResult use(ItemStack stack, Player player) {
        int slot = stack.is(CEElectrolysis.ELECTRODE_PLATE.get()) ? 0 : stack.is(CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.get()) ? 1 : stack.is(CEItems.ASBESTOS.get()) ? 2 : -1;
        if (slot < 0 && !stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.isEmpty() && !player.isShiftKeyDown() && (lower || deposited() == 0)) {
            if (!level.isClientSide) {
                if (controller() == null) validate();
                var owner = controller();
                if (owner != null) owner.setRunning(!owner.enabled());
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!raised()) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("electrolysis.head.lowered"), true);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (slot >= 0) {
            if (!electrodes.insertItem(slot, stack.copyWithCount(1), true).isEmpty()) return ItemInteractionResult.FAIL;
            if (!level.isClientSide) { electrodes.insertItem(slot, stack.copyWithCount(1), false);if (!player.getAbilities().instabuild) stack.shrink(1); }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            var taken = takeDeposit(false);
            for (int index = 2; taken.isEmpty() && index >= 0; index--) if (player.isShiftKeyDown()) taken = electrodes.extractItem(index, 1, false);
            if (taken.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            player.getInventory().placeItemBackInInventory(taken);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Funnels fit clean plates and diaphragms only while the rack is raised. */
    public IItemHandler rack() {
        return LiveMachinePorts.items(this, new IItemHandler() {
            @Override public int getSlots() { return 3; }
            @Override public ItemStack getStackInSlot(int slot) { return electrodes.getStackInSlot(slot); }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return slot < 3 && raised() ? electrodes.insertItem(slot, stack, simulate) : stack; }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
            @Override public int getSlotLimit(int slot) { return electrodes.getSlotLimit(slot); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return slot < 3 && electrodes.isItemValid(slot, stack); }
        });
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CEElectrolysis.HEAD_ENTITY.get(), (head, side) -> side == Direction.DOWN ? null : head.rack());
    }

    public Component outletTooltip(Direction side) {
        if (side == null || side == Direction.DOWN) return null;
        var owner = controller();
        var stored = firstDeposit();
        var recipe = owner == null ? null : owner.process();
        if (stored.isEmpty() && (recipe == null || !recipe.electrowinning())) return null;
        var product = stored.isEmpty() ? recipe.metal().getDescription() : stored.getHoverName();
        return Component.translatable(raised() ? "electrolysis.port.metal" : "electrolysis.port.metal_locked", product);
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        tag.put("Electrodes", electrodes.serializeNBT(lookup));tag.put("Deposits", deposits.serializeNBT(lookup));tag.put("Legacy", legacy.serializeNBT(lookup));
        tag.putBoolean("Lower", lower);tag.putFloat("Position", position);
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        electrodes.deserializeNBT(lookup, tag.getCompound("Electrodes"));
        deposits.deserializeNBT(lookup, tag.getCompound("Deposits"));
        legacy.deserializeNBT(lookup, tag.getCompound("Legacy"));
        // Old heads held loose metal and up to sixteen plates. Return excess once on the next server tick.
        if (tag.contains("Products")) {
            var old = new ItemStackHandler(1);
            old.deserializeNBT(lookup, tag.getCompound("Products"));
            legacy.setStackInSlot(2, old.getStackInSlot(0));
        }
        int room = ElectrolysisProcess.PLATES_PER_HEAD - deposited();
        for (int slot = 0; slot < 2; slot++) {
            var stack = electrodes.getStackInSlot(slot);
            if (stack.getCount() > room) {
                legacy.setStackInSlot(slot, stack.copyWithCount(stack.getCount() - room));
                electrodes.setStackInSlot(slot, stack.copyWithCount(room));
            }
            room -= electrodes.getStackInSlot(slot).getCount();
        }
        lower = tag.getBoolean("Lower");
        float saved = tag.getFloat("Position");position = Float.isFinite(saved) ? Math.clamp(saved, 0, 1) : 0;
        if (!clientPacket) previousPosition = position;
    }

    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        if (controller() == null) tooltip.add(Component.translatable("electrolysis.status.structure"));
        return true;
    }
}
