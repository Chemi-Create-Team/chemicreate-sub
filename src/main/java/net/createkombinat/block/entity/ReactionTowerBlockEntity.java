package net.createkombinat.block.entity;

import java.util.ArrayList;
import java.util.List;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createmod.catnip.animation.LerpedFloat;
import net.createkombinat.block.ReactionTowerBlock;
import net.createkombinat.chemistry.ProcessModule;
import net.createkombinat.chemistry.ProcessRecipe;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.registry.CEItems;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * One block of a reaction tower, a 3x3 Create tank three to twelve layers high, with a sight glass in the middle of each side. The centre block of each
 * layer keeps the catalyst on that layer's built-in reaction tray. The
 * bottom centre owns the process and its fluids, so they stay put when the tower grows. Each layer whose tray holds a working catalyst runs one batch of
 * the catalytic recipe its catalyst and feed select. Fluid feed enters the outer sides of the
 * bottom layer and rises along the shell to meet the beds from the top; products leave the bottom layer, at its outer sides or under
 * its centre. Catalysts go in and spent ones come out through the top. The owner also keeps the readings of the tower's gauges: the loop pressure and the
 * temperature of each layer.
 */
public class ReactionTowerBlockEntity extends PlantFluidTankBlockEntity implements net.createkombinat.control.ProcessMeasurable, net.createkombinat.client.GoggleSpec.Source {
    public static final int MIN_LAYERS = 3, MAX_LAYERS = 12;
    /** Liquid each layer adds to every feed and product buffer; gas is held at high pressure, 64 times as much. */
    public static final int VOLUME_PER_LAYER = 2000;
    /** Gauge scales: a full feed buffer reads 25 MPa; beds stand at the heat source's temperature and rise by the reaction heat, at most 600 degrees. */
    public static final float FULL_PRESSURE = 25, MAX_PRESSURE = 30, AMBIENT = 20, BED_RISE = 150, MAX_TEMPERATURE = 600;
    private static final float ATMOSPHERE = (float) (FluidState.ATMOSPHERIC_PA / 1e6);
    /** The heat per mB of feed (J) at which the beds rise by {@link #BED_RISE}: ammonia synthesis, about 9,600 heat units for a 10,000 mB batch. */
    private static final double REFERENCE_JOULES_PER_MB = net.createkombinat.chemistry.Moles.PER_GAS_MILLIBUCKET * 92400 / 4 / 1000;
    /** Rate constant of a fresh third of the tower: most of a fresh tower's conversion, and so its heat, comes in the first beds the gas meets. */
    private static final float FRESH_THIRD_RATE = 1.6f;
    private static List<ProcessRecipe> recipes;
    /** Feeds in slots 0 and 1, products in 2 and 3, as the recipe lists them. Kept by the bottom centre. */
    private final FluidStack[] tanks = {FluidStack.EMPTY, FluidStack.EMPTY, FluidStack.EMPTY, FluidStack.EMPTY};
    private final IFluidHandler bottomSide = new Port(Port.BOTTOM_SIDE), bottomCentre = new Port(Port.BOTTOM_CENTRE), topSide = new Port(Port.TOP_SIDE);
    private final ItemStackHandler solids = new ItemStackHandler(2) {
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(slot == 0 ? CEMetals.RUTILE_POWDER.get() : CEItems.CARBON_POWDER.get());
        }
        @Override protected void onContentsChanged(int slot) { changed(); }
    };
    private final IItemHandler catalystPort = new Catalysts();
    private int progress, clock, wearCursor;
    /** How far through its current batch the catalytic reaction has converted, 0 up to 1: feed is converted a little every tick. */
    private double flow;
    /** Kinetics of the running recipe at the beds' temperature and the loop pressure (docs/reaction-kinetics.md): the speed against the recipe's own time, and the share of a batch that reacts before equilibrium stops it. Kept by the owner. */
    private float rateFactor = 1, conversion = 1, bedKelvin = (float) FluidState.AMBIENT_K, bedBar = 1;
    private boolean syncNeeded, glazed, hatchOpen;
    /** 0 closed to 1 fully open, eased on the client. Kept by the owner. */
    private final LerpedFloat lid = LerpedFloat.linear().startWithValue(0);
    /** Absolute loop pressure in MPa and the temperature of each layer, from the bottom, in degrees Celsius, as the gauges read them. Kept by the owner. */
    private float pressure = ATMOSPHERE;
    /** The id of the last recipe the tower ran, so the goggles keep naming it between batches. Kept by the owner. */
    private String lastRecipe = "";
    private final float[] temperatures = new float[MAX_LAYERS];
    private String status = "unformed";
    /** The length of the batch under way, for the goggles. Kept by the owner. */
    private int cycle;
    /** The side that faces whoever placed this block; the bottom centre's is the side its gauges are on. */
    private Direction front = Direction.NORTH;
    private ItemStack catalyst = ItemStack.EMPTY;

    public ReactionTowerBlockEntity(BlockPos pos, BlockState state) { super(pos, state);window = false;java.util.Arrays.fill(temperatures, AMBIENT); }

    /** The shell has no Create windows: neither Create's connectivity nor the wrench may add them; the sight glasses are its own. */
    @Override public void setWindows(boolean windows) { super.setWindows(false); }
    @Override public void toggleWindows() { }
    @Override protected void addVesselBehaviour(List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> behaviours) { }
    @Override public void updateBoilerState() { }

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CETransport.REACTION_TOWER_ENTITY.get(), (be, side) -> be.fluidPort(side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CETransport.REACTION_TOWER_ENTITY.get(), (be, side) -> be.itemPort(side));
    }

    /** Every recipe that runs on a catalyst, and the uncatalysed gas reactions that run over empty trays as packing. */
    public static List<ProcessRecipe> recipes() {
        if (recipes == null) recipes = ProcessRecipe.all().stream().filter(recipe -> recipe.catalyst() != Items.AIR || recipe.module() == ProcessModule.REACTION_VESSEL).toList();
        return recipes;
    }
    public static boolean catalyst(ItemStack stack) { return !stack.isEmpty() && recipes().stream().anyMatch(recipe -> stack.is(recipe.catalyst())); }
    private static boolean spent(ItemStack stack) { return stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage(); }

    /** Create notifies the parts before their controller knows its size, so the controller marks the outer walls of every part. */
    @Override public void notifyMultiUpdated() {
        super.notifyMultiUpdated();
        if (level == null || level.isClientSide || !isController()) return;
        boolean wide = getWidth() == 3;
        for (int x = 0; x < getWidth(); x++) for (int y = 0; y < getHeight(); y++) for (int z = 0; z < getWidth(); z++) {
            BlockPos at = worldPosition.offset(x, y, z);
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof ReactionTowerBlock)) continue;
            BlockState next = state.setValue(ReactionTowerBlock.NORTH, !wide || z == 0).setValue(ReactionTowerBlock.SOUTH, !wide || z == 2)
                .setValue(ReactionTowerBlock.WEST, !wide || x == 0).setValue(ReactionTowerBlock.EAST, !wide || x == 2);
            if (next != state) level.setBlock(at, next, 6);
            level.invalidateCapabilities(at);
        }
        // The controller now knows the complete structure. Pipes placed before formation may have cached a missing port.
        for (int x = 0; x < getWidth(); x++) for (int y = 0; y < getHeight(); y++) for (int z = 0; z < getWidth(); z++) {
            if (x == 0 || x == getWidth() - 1 || z == 0 || z == getWidth() - 1 || y == 0 || y == getHeight() - 1)
                refreshPipeNeighbours(worldPosition.offset(x, y, z));
        }
    }

    @Override public void removeController(boolean keepFluids) {
        boolean wide = getWidth() == 3;
        super.removeController(keepFluids);
        if (wide && level != null && !level.isClientSide) {
            level.invalidateCapabilities(worldPosition);
            refreshPipeNeighbours(worldPosition);
        }
    }

    private void refreshPipeNeighbours(BlockPos at) {
        var state = level.getBlockState(at);
        state.updateNeighbourShapes(level, at, net.minecraft.world.level.block.Block.UPDATE_ALL);
        level.updateNeighborsAt(at, state.getBlock());
    }

    private ReactionTowerBlockEntity part(BlockPos at) {
        return level != null && level.hasChunkAt(at) && level.getBlockEntity(at) instanceof ReactionTowerBlockEntity part ? part : null;
    }
    private BlockPos base() { return getController() == null ? null : getController().offset(1, 0, 1); }
    /** The tower's owner if this block belongs to a formed one: 3x3 and three to twelve layers high. */
    public ReactionTowerBlockEntity owner() {
        var controller = getControllerBE();
        if (controller == null || controller.getWidth() != 3 || controller.getHeight() < MIN_LAYERS || controller.getHeight() > MAX_LAYERS) return null;
        return part(controller.getBlockPos().offset(1, 0, 1));
    }
    /** The bottom centre draws the trays of every layer above it and the gauges on the shell round them. */
    @Override protected net.minecraft.world.phys.AABB createRenderBoundingBox() {
        return worldPosition.equals(base()) ? new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0, layers() + .5, 0).inflate(1.5, 0, 1.5) : super.createRenderBoundingBox();
    }
    public int layers() { return getControllerBE() == null ? 0 : getControllerBE().getHeight(); }
    /** The centre block of a layer, which keeps its catalyst. Called on the owner. */
    public ReactionTowerBlockEntity layer(int y) { return part(worldPosition.above(y)); }
    public Direction front() { return front; }
    public void face(Direction front) {
        if (this.front == front) return;
        this.front = front;
        setChanged();
        sendData();
    }
    public Direction ladderSide() { return front.getClockWise(); }
    public BlockPos ladderBase() { return worldPosition.relative(front.getOpposite()).relative(ladderSide()); }
    public ItemStack catalystStack() { return catalyst; }
    public String status() { return status; }
    public double heaterKelvin() {
        var level = heat();
        return level.isAtLeast(BlazeBurnerBlock.HeatLevel.SEETHING) ? 1073.15
            : level.isAtLeast(BlazeBurnerBlock.HeatLevel.KINDLED) ? 573.15 : FluidState.AMBIENT_K;
    }
    public FluidStack contents(int bank) { return tanks[bank].copy(); }
    /** The capacity of a bank; an empty one is sized for the fluid the shown recipe puts there, so a gas bank does not read as a liquid one between batches. */
    public int contentsCapacity(int bank) { return capacity(tanks[bank].isEmpty() ? expected(bank) : tanks[bank]); }
    /** The fluid the shown recipe feeds or makes in a bank, or empty. */
    public FluidStack expected(int bank) {
        var recipe = shownRecipe();
        if (recipe == null) return FluidStack.EMPTY;
        var fluids = bank < 2 ? recipe.inputs() : recipe.outputs();
        return bank % 2 < fluids.size() ? fluids.get(bank % 2) : FluidStack.EMPTY;
    }
    /** The recipe the tower is running, else the last one it ran, else null. */
    public ProcessRecipe shownRecipe() {
        var recipe = recipe();
        if (recipe != null || lastRecipe.isEmpty()) return recipe;
        for (var candidate : candidates()) if (candidate.id().equals(lastRecipe)) return candidate;
        return null;
    }
    @Override public net.createkombinat.client.GoggleSpec.Readout readout() { return net.createkombinat.client.GoggleSpec.tower(this); }
    public int progress() { return progress; }
    public int cycleTicks() { return cycle; }
    /** The layers in the tower, how many hold a working catalyst, and the most batches left in one: {trays, working, life}. */
    public int[] trayCounts() {
        int trays = 0, working = 0, life = 0;
        for (int y = 0; y < layers(); y++) {
            var layer = layer(y);
            if (layer == null) continue;
            trays++;
            if (!layer.catalyst.isEmpty() && !spent(layer.catalyst)) { working++;life = Math.max(life, layer.catalyst.getMaxDamage() - layer.catalyst.getDamageValue()); }
        }
        return new int[] {trays, working, life};
    }
    public FluidStack tank(int slot) { return tanks[slot].copy(); }

    private void changed() { syncNeeded = true;setChanged(); }
    private void setLayer(ItemStack catalyst) {
        this.catalyst = catalyst;
        layerChanged();
    }
    private void layerChanged() {
        setChanged();sendData();
        var owner = owner();
        if (owner != null) owner.syncNeeded = true;
    }

    /** Whether a catalyst can go in now. Called on the owner. */
    public boolean canInsert(ItemStack stack) { return slotFor(stack) != null; }
    private ReactionTowerBlockEntity slotFor(ItemStack stack) {
        if (!catalyst(stack) || !stack.is(catalystType(stack.getItem()))) return null;
        for (int y = 0; y < layers(); y++) {
            var layer = layer(y);
            if (layer != null && layer.catalyst.isEmpty()) return layer;
        }
        return null;
    }
    /** The catalyst the loaded layers share, or the offered one when there is none yet. Called on the owner. */
    private Item catalystType(Item offered) {
        for (int y = 0; y < layers(); y++) { var layer = layer(y); if (layer != null && !layer.catalyst.isEmpty()) return layer.catalyst.getItem(); }
        return offered;
    }
    public BlockPos insert(ItemStack stack) {
        var layer = slotFor(stack);
        if (layer == null) throw new IllegalStateException("No layer takes " + stack);
        layer.setLayer(stack);
        return layer.getBlockPos();
    }
    /** Takes out the highest catalyst. Called on the owner. */
    public ItemStack takeTop() {
        for (int y = layers() - 1; y >= 0; y--) { var layer = layer(y); if (layer != null && !layer.catalyst.isEmpty()) { var taken = layer.catalyst;layer.setLayer(ItemStack.EMPTY);return taken; } }
        return ItemStack.EMPTY;
    }
    private boolean holdsFluid() {
        for (var tank : tanks) if (!tank.isEmpty()) return true;
        return false;
    }
    /** Called on the owner: its fluids live in the bottom centre, so the tower must not be rebuilt round a new controller while it holds any. */
    public boolean blocksControllerMove() {
        return holdsFluid() || !solids.getStackInSlot(0).isEmpty() || !solids.getStackInSlot(1).isEmpty();
    }

    /** Drops this block's catalyst and releases the gas the owner held. */
    public void removed() {
        double x = worldPosition.getX() + .5, y = worldPosition.getY() + .5, z = worldPosition.getZ() + .5;
        for (int slot = 0; slot < solids.getSlots(); slot++) {
            var stack = solids.extractItem(slot, 64, false);
            if (!stack.isEmpty()) Containers.dropItemStack(level, x, y, z, stack);
        }
        if (!catalyst.isEmpty()) Containers.dropItemStack(level, x, y, z, catalyst);
        catalyst = ItemStack.EMPTY;
        for (int i = 0; i < tanks.length; i++) if (!tanks[i].isEmpty()) {
            if (net.createkombinat.thermal.FluidState.gas(tanks[i])) net.createkombinat.safety.ToxicGas.release(level, worldPosition, tanks[i]);
            tanks[i] = FluidStack.EMPTY;
        }
    }

    private boolean outer(Direction side, ReactionTowerBlockEntity owner) {
        return side.getAxis().isHorizontal() && worldPosition.relative(side.getOpposite()).get(side.getAxis()) == owner.worldPosition.get(side.getAxis());
    }
    private IFluidHandler fluidPort(Direction side) {
        var owner = side == null ? null : owner();
        if (owner == null) return null;
        // Gas that passes through leaves by the top, unless the products are gases that leave the bottom with it.
        if (side == Direction.DOWN && owner == this) return makesGas() ? net.createkombinat.mixture.GasMixturePort.outlet(bottomCentre, owner) : bottomCentre;
        if (!outer(side, owner)) return null;
        int y = worldPosition.getY() - owner.worldPosition.getY();
        return y == 0 ? net.createkombinat.mixture.GasMixturePort.both(owner.bottomSide, owner)
            : y == layers() - 1 ? net.createkombinat.mixture.GasMixturePort.outlet(owner.topSide, owner) : null;
    }
    /** Catalysts through the top. */
    private IItemHandler itemPort(Direction side) {
        var owner = side == null ? null : owner();
        if (owner == null) return null;
        if (side != Direction.UP) return null;
        return worldPosition.getY() - owner.worldPosition.getY() == layers() - 1 ? owner.catalystPort : null;
    }

    public boolean hasServiceHatch() {
        var owner = owner();
        return owner != null && worldPosition.equals(owner.getBlockPos().above(owner.layers() - 1));
    }
    public ItemStack topCatalyst() {
        for (int layer = layers() - 1; layer >= 0; layer--) {
            var part = layer(layer);
            if (part != null && !part.catalyst.isEmpty()) return part.catalyst.copy();
        }
        return ItemStack.EMPTY;
    }

    @Override public void tick() {
        super.tick();
        if (level != null && level.isClientSide) { lid.chase(hatchOpen ? 1 : 0, .12, LerpedFloat.Chaser.LINEAR);lid.tickChaser(); }
        if (level == null || level.isClientSide || !worldPosition.equals(base())) return;
        if (++clock % 5 == 0) process(5);
        if (syncNeeded && clock % 10 == 0) { syncNeeded = false;sendData(); }
    }

    /** The hottest heater under the bottom layer. */
    private BlazeBurnerBlock.HeatLevel heat() {
        var heat = BlazeBurnerBlock.HeatLevel.NONE;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var below = BasinBlockEntity.getHeatLevelOf(level.getBlockState(worldPosition.offset(x, -1, z)));
            if (below.isAtLeast(heat)) heat = below;
        }
        return heat;
    }

    /** Excess feed crosses the same heated beds as the product, even between reaction steps. */
    public void conditionPassThrough(FluidStack gas) {
        if (catalystType(Items.AIR) == net.createkombinat.registry.CEItems.IRON_CATALYST.get()
            && heat().isAtLeast(BlazeBurnerBlock.HeatLevel.KINDLED))
            FluidState.setKelvin(gas, net.createkombinat.thermal.FluidForm.HOT_AMMONIA.kelvin());
    }

    private int capacity(FluidStack fluid) { return VOLUME_PER_LAYER * Math.max(1, layers()) * (net.createkombinat.thermal.FluidState.gas(fluid) ? 64 : 1); }
    /** The recipes of the loaded catalyst and the uncatalysed ones. */
    private List<ProcessRecipe> candidates() {
        Item type = catalystType(Items.AIR);
        return recipes().stream().filter(recipe -> recipe.catalyst() == type || recipe.catalyst() == Items.AIR).toList();
    }
    /** Whether the loaded catalyst's recipes (else the uncatalysed ones) give a gas. */
    private boolean makesGas() {
        var all = candidates();
        var catalysed = all.stream().filter(recipe -> recipe.catalyst() != Items.AIR).toList();
        return (catalysed.isEmpty() ? all : catalysed).stream().anyMatch(recipe -> recipe.outputs().stream().anyMatch(net.createkombinat.mixture.MixtureHelper::gas));
    }
    /** The recipe the trays and the feed in the buffers select, or null. */
    public ProcessRecipe recipe() {
        for (var recipe : candidates()) if (feeds(recipe)) return recipe;
        return null;
    }
    /**
     * The part of each gas component of a mixed feed that a recipe the tower can run takes, in the recipe's proportions beside what the feed buffers already hold,
     * so the scarcest component sets the intake. The rest of the gas passes through. Called on the owner.
     */
    public List<FluidStack> usable(List<FluidStack> offered) {
        var used = new ArrayList<FluidStack>(java.util.Collections.nCopies(offered.size(), FluidStack.EMPTY));
        for (var recipe : candidates()) {
            int size = recipe.inputs().size();
            if (size > 2 || size < 2 && !tanks[1].isEmpty()) continue;
            int[] source = new int[size];
            double batches = Double.MAX_VALUE;
            for (int slot = 0; slot < size && batches > 0; slot++) {
                source[slot] = -1;
                for (int i = 0; i < offered.size() && source[slot] < 0; i++)
                    if (recipe.accepts(slot, offered.get(i)) && (tanks[slot].isEmpty() || FluidThermal.mixable(tanks[slot], offered.get(i)))) source[slot] = i;
                if (source[slot] < 0 && (tanks[slot].isEmpty() || !recipe.accepts(slot, tanks[slot]))) batches = 0;
                else batches = Math.min(batches, (tanks[slot].getAmount() + (source[slot] < 0 ? 0 : offered.get(source[slot]).getAmount())) / (double) recipe.inputs().get(slot).getAmount());
            }
            if (batches <= 0) continue;
            for (int slot = 0; slot < size; slot++) if (source[slot] >= 0) {
                var gas = offered.get(source[slot]);
                used.set(source[slot], gas.copyWithAmount(Math.clamp((long) Math.floor(batches * recipe.inputs().get(slot).getAmount()) - tanks[slot].getAmount(), 0, gas.getAmount())));
            }
            break;
        }
        return used;
    }
    private boolean feeds(ProcessRecipe recipe) {
        // A shared reactant such as oxygen alone cannot identify a reaction.
        for (int i = 0; i < 2; i++) {
            if (tanks[i].isEmpty()) {
                if (i < recipe.inputs().size()) return false;
                continue;
            }
            if (i >= recipe.inputs().size() || !recipe.accepts(i,tanks[i])) return false;
        }
        return !recipe.inputs().isEmpty();
    }
    /** Layers whose tray holds the shared catalyst with batches left, or every tray for an uncatalysed reaction, in the order the gas meets them: from the top down. */
    private List<ReactionTowerBlockEntity> working(Item type) {
        List<ReactionTowerBlockEntity> working = new ArrayList<>();
        for (int y = layers() - 1; y >= 0; y--) {
            var layer = layer(y);
            if (layer != null && (type == Items.AIR || layer.catalyst.is(type) && !spent(layer.catalyst))) working.add(layer);
        }
        return working;
    }
    private boolean mixed() {
        Item type = catalystType(Items.AIR);
        for (int y = 0; y < layers(); y++) { var layer = layer(y); if (layer != null && !layer.catalyst.isEmpty() && !layer.catalyst.is(type)) return true; }
        return false;
    }

    /** Advances the batch by the given ticks; feed and products are settled only when it completes. Public so tests can drive it. */
    public void process(int ticks) {
        boolean formed = owner() == this;
        glaze(formed);
        var recipe = formed ? recipe() : null;
        if (recipe != null && !recipe.id().equals(lastRecipe)) {
            lastRecipe = recipe.id();
            progress = 0;
            changed();
        }
        var charges = recipe == null ? List.<ItemStack>of() : recipe.solids();
        var working = recipe == null ? List.<ReactionTowerBlockEntity>of() : working(recipe.catalyst());
        int batches = working.size();
        int feedBatches = batches;
        if (recipe != null) {
            ProductionMonitor.plan(this, ProductionMonitor.batchRate(ProductionMonitor.fluids(recipe.outputs()), batches, ((recipe.ticks()+4)/5)*5, 1), 0, 0);
            for (int i = 0; i < recipe.inputs().size(); i++) feedBatches = Math.min(feedBatches, ceilDiv(tanks[i].getAmount(), recipe.inputs().get(i).getAmount()));
            batches = feedBatches;
            for (int i = 0; i < recipe.outputs().size(); i++) {
                FluidStack out = recipe.outputs().get(i), stored = tanks[2 + i];
                batches = !stored.isEmpty() && !FluidThermal.compatible(stored, out) ? 0 : Math.min(batches, ceilDiv(capacity(out) - stored.getAmount(), out.getAmount()));
            }
        }
        if (!charges.isEmpty()) {
            // Solid charges are indivisible. Reserve room and feed for whole batches only.
            for (int i = 0; i < recipe.inputs().size(); i++)
                feedBatches = Math.min(feedBatches, tanks[i].getAmount() / recipe.inputs().get(i).getAmount());
            for (int i = 0; i < charges.size(); i++)
                feedBatches = Math.min(feedBatches, solids.getStackInSlot(i).getCount() / charges.get(i).getCount());
            batches = Math.min(batches, feedBatches);
            for (int i = 0; i < recipe.outputs().size(); i++) {
                var output = recipe.outputs().get(i);
                batches = Math.min(batches, (capacity(output) - tanks[2 + i].getAmount()) / output.getAmount());
            }
        }
        String next = !formed ? "unformed" : hatchOpen ? "hatch"
            : mixed() ? "mixed" : recipe == null ? "no_feed" : working.isEmpty() ? "catalyst"
            : !recipe.heatAllowed(heat()) ? "heat" : batches > 0 ? "running"
            : feedBatches == 0 || feedShort(recipe) ? "no_feed" : "output";
        if (!next.equals(status)) { status = next;changed(); }
        ProductionMonitor.limitedBy(this, switch (next) {
            case "running" -> batches < feedBatches ? "output" : feedBatches < working.size() ? "feed"
                : working.size() < layers() ? "catalyst" : "rated";
            case "unformed" -> "structure";
            case "no_feed" -> "feed";
            case "mixed" -> "catalyst";
            default -> next;
        });
        instruments(ticks, status.equals("running") ? recipe : null);
        if (!status.equals("running")) return;
        cycle = recipe.ticks();
        // Fluid reactions run continuously. Solid charges settle only at whole batch boundaries.
        double f = working.size() * (double) ticks / recipe.ticks() * rateFactor * conversion;
        for (int i = 0; i < recipe.inputs().size(); i++) f = Math.min(f, net.createkombinat.chemistry.ReactionFlow.feedLimit(recipe.inputs().get(i).getAmount(), flow, tanks[i].getAmount()));
        for (int i = 0; i < recipe.outputs().size(); i++) f = Math.min(f, net.createkombinat.chemistry.ReactionFlow.roomLimit(recipe.outputs().get(i).getAmount(), flow, capacity(recipe.outputs().get(i)) - tanks[2 + i].getAmount()));
        if (!charges.isEmpty()) {
            int work = progress + ticks * batches;
            int completed = Math.min(batches, work / cycle);
            progress = work % cycle;
            changed();
            if (completed == 0) return;
            for (int i = 0; i < charges.size(); i++)
                solids.extractItem(i, completed * charges.get(i).getCount(), false);
            f = completed;
        }
        if (f <= 1e-9) return;
        int total = 0;
        for (int i = 0; i < recipe.inputs().size(); i++) tanks[i] = tanks[i].copyWithAmount(tanks[i].getAmount() - Math.min(tanks[i].getAmount(), owed(recipe.inputs().get(i).getAmount(), f)));
        for (int i = 0; i < recipe.outputs().size(); i++) {
            int give = made(recipe.outputs().get(i).getAmount(), f);
            if (give <= 0) continue;
            FluidStack portion = recipe.outputs().get(i).copyWithAmount(give);
            tanks[2 + i] = tanks[2 + i].isEmpty() ? portion : FluidThermal.mix(tanks[2 + i], portion, give);
            total += give;
        }
        double after = flow + f;
        int done = (int) Math.floor(after);
        flow = after - done;
        if (charges.isEmpty()) progress = (int) (flow * recipe.ticks());
        ProductionMonitor.produced(this, total, 0, 0);
        // Each batch that completes wears the catalyst of the next working layer by one.
        for (int i = 0; i < done && recipe.catalyst() != Items.AIR && !working.isEmpty(); i++) {
            var layer = working.get(wearCursor++ % working.size());
            var worn = layer.catalyst.copy();
            worn.setDamageValue(worn.getDamageValue() + 1);
            layer.setLayer(worn);
        }
        syncNeeded = true;
        if (done > 0) changed();
    }
    private static int ceilDiv(int amount, int per) { return amount <= 0 ? 0 : (amount + per - 1) / per; }
    /** What a reaction moving on by {@code f} batches takes from an amount per batch: ahead of the products, so nothing is made from nothing. */
    private int owed(int amount, double f) { return net.createkombinat.chemistry.ReactionFlow.owed(amount, flow, f); }
    private int made(int amount, double f) { return net.createkombinat.chemistry.ReactionFlow.made(amount, flow, f); }

    /** Opens the sight glasses in the middle of every side while the tower is formed. */
    private void glaze(boolean open) {
        if (open == glazed) return;
        glazed = open;setChanged();
        BlockPos corner = worldPosition.offset(-1, 0, -1);
        for (int y = 0; y < layers(); y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            if ((x == 1) == (z == 1)) continue;
            BlockPos at = corner.offset(x, y, z);
            BlockState state = level.getBlockState(at);
            if (state.getBlock() instanceof ReactionTowerBlock && state.getValue(ReactionTowerBlock.WINDOW) != open) level.setBlock(at, state.setValue(ReactionTowerBlock.WINDOW, open), 2);
        }
    }
    public boolean glazed() { return glazed; }
    public boolean hatchOpen() { return hatchOpen; }
    public float lidOpening(float partialTicks) { return lid.getValue(partialTicks); }
    /** Opens or shuts the hatch in the middle of the top. Opening lets out the gas the tower holds, as a cloud. Called on the owner. */
    public void toggleHatch() {
        hatchOpen = !hatchOpen;
        if (hatchOpen) for (int i = 0; i < tanks.length; i++) if (!tanks[i].isEmpty() && net.createkombinat.thermal.FluidState.gas(tanks[i])) {
            net.createkombinat.safety.ToxicGas.release(level, worldPosition.above(layers()), tanks[i]);
            tanks[i] = FluidStack.EMPTY;
        }
        level.playSound(null, worldPosition.above(layers()), hatchOpen ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
            SoundSource.BLOCKS, 1, .8f);
        changed();sendData();
    }
    public float pressure() { return pressure; }
    /** The temperature of a layer, counted from the bottom. */
    public float layerTemperature(int layer) { return temperatures[layer]; }

    /**
     * Moves the gauge readings toward the present state. The loop pressure follows the gas the tower holds. While a reactor runs, the gas meets the beds
     * from the top: each layer converts the share of the remaining approach to equilibrium its catalyst's activity allows, and is warmed by the
     * conversion in it, scaled so a third of the tower's height rises as one bed does. A fresh tower converts and heats most in its upper layers; as the
     * catalysts wear, the upper layers cool and the conversion, and the heat, move down into the lower ones.
     */
    private void instruments(int ticks, ProcessRecipe running) {
        long gas = 0;
        for (var tank : tanks) if (!tank.isEmpty() && net.createkombinat.thermal.FluidState.gas(tank)) gas += tank.getAmount();
        // Absolute pressure: that of the compressed gas the tower holds, raised further by the compression of its own fill above the atmosphere.
        double streamPascal = 0;
        for (var tank : tanks) if (!tank.isEmpty() && net.createkombinat.thermal.FluidState.gas(tank)) streamPascal = Math.max(streamPascal, FluidState.pascal(tank));
        float fill = ATMOSPHERE + FULL_PRESSURE * gas / (VOLUME_PER_LAYER * 64f * Math.max(1, layers()));
        float pressureTarget = Math.clamp(Math.max((float) (streamPascal / 1e6), fill), ATMOSPHERE, MAX_PRESSURE);
        var heat = heat();
        float inlet = heat.isAtLeast(BlazeBurnerBlock.HeatLevel.SEETHING) ? 450 : heat.isAtLeast(BlazeBurnerBlock.HeatLevel.KINDLED) ? 380 : AMBIENT;
        int layers = layers();
        float[] targets = new float[MAX_LAYERS];
        java.util.Arrays.fill(targets, inlet);
        var thermo = running == null ? null : net.createkombinat.chemistry.ReactionThermochemistry.of(running.id());
        rateFactor = 1;conversion = 1;
        if (running != null) {
            // A recipe with a heat of reaction heats its beds in proportion to the heat each mB of its feed gives; one without keeps the standard rise.
            double feed = running.inputs().stream().mapToInt(FluidStack::getAmount).sum();
            double rise = running.reactionHeat() > 0 && feed > 0 ? BED_RISE * running.reactionHeat() / feed / REFERENCE_JOULES_PER_MB : BED_RISE;
            bedBar = pressureTarget * 10;
            // The heat follows the share that reacts, and the equilibrium follows the temperature: a few damped rounds settle the pair.
            for (int round = 0; round < (thermo != null && thermo.reversible() ? 6 : 1); round++) {
                bedKelvin = (float) (bedTargets(running, targets, inlet, rise * conversion, layers) + 273.15);
                if (thermo == null) break;
                conversion = (float) (round == 0 ? thermo.conversion(bedKelvin, bedBar) : (conversion + thermo.conversion(bedKelvin, bedBar)) / 2);
            }
            if (thermo != null) rateFactor = (float) thermo.rateFactor(bedKelvin);
        }
        float settle = 1 - (float) Math.exp(-ticks / 60.0), quick = 1 - (float) Math.exp(-ticks / 20.0);
        float before = pressure;
        pressure += (pressureTarget - pressure) * quick;
        boolean moved = Math.round(before * 10) != Math.round(pressure * 10);
        for (int y = 0; y < MAX_LAYERS; y++) {
            float old = temperatures[y];
            temperatures[y] += (targets[y] - temperatures[y]) * settle;
            moved |= Math.round(old) != Math.round(temperatures[y]);
        }
        if (moved) changed();
    }
    /** Fills the beds' target temperatures for a rise, from the top down as the gas meets them, and returns their mean over the working beds in degrees Celsius. */
    private double bedTargets(ProcessRecipe running, float[] targets, float inlet, double rise, int layers) {
        double remaining = 1, rate = FRESH_THIRD_RATE * 3.0 / layers, sum = 0;
        int beds = 0;
        for (int y = layers - 1; y >= 0; y--) {
            var layer = layer(y);
            double activity = layer == null ? 0 : running.catalyst() == Items.AIR ? 1 : !layer.catalyst.is(running.catalyst()) || spent(layer.catalyst) ? 0
                : 1 - (double) layer.catalyst.getDamageValue() / layer.catalyst.getMaxDamage();
            double converted = remaining * (1 - Math.exp(-rate * activity));
            remaining -= converted;
            targets[y] = (float) Math.min(MAX_TEMPERATURE, inlet + rise * converted * layers / 3);
            if (activity > 0) { sum += targets[y];beds++; }
        }
        return beds == 0 ? inlet : sum / beds;
    }
    /** The kinetics the goggles read: speed against the recipe's own time, the share of a batch that reacts, and the beds' temperature in kelvin and pressure in bar. */
    public float rateFactor() { return rateFactor; }
    public float conversion() { return conversion; }
    public float bedKelvin() { return bedKelvin; }
    public float bedBar() { return bedBar; }
    private boolean feedShort(ProcessRecipe recipe) {
        for (int i = 0; i < recipe.inputs().size(); i++) if (tanks[i].isEmpty()) return true;
        return false;
    }

    private final class Port implements IFluidHandler {
        static final int BOTTOM_SIDE = 0, BOTTOM_CENTRE = 1, TOP_SIDE = 2;
        private final int place;
        Port(int place) { this.place = place; }
        private boolean live() { return !isRemoved() && level != null && !level.isClientSide && owner() == ReactionTowerBlockEntity.this; }
        /** Feed always enters the sides of the bottom layer. */
        private boolean feeds() { return live() && place == BOTTOM_SIDE; }
        /** A reactor's products leave the bottom layer, at its sides or under its centre. */
        private boolean gives(int slot) {
            if (!live() || tanks[slot].isEmpty()) return false;
            boolean top = place == TOP_SIDE;
            return !top;
        }
        @Override public int getTanks() { return 4; }
        /** The feeds this port takes, then the products it gives. */
        @Override public FluidStack getFluidInTank(int slot) {
            if (slot < 0 || slot >= 4) return FluidStack.EMPTY;
            return slot < 2 ? feeds() ? tanks[slot].copy() : FluidStack.EMPTY : gives(slot) ? tanks[slot].copy() : FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int slot) { var stored = getFluidInTank(slot);return stored.isEmpty() ? VOLUME_PER_LAYER * Math.max(1, layers()) : capacity(stored); }
        @Override public boolean isFluidValid(int slot, FluidStack stack) { return slot >= 0 && slot < 2 && feeds() && accepts(slot, stack); }
        /** A feed joins the slot that holds it, or an empty slot when a recipe the tower can run takes it there beside the other feed. */
        private boolean accepts(int slot, FluidStack stack) {
            if (!tanks[slot].isEmpty()) return FluidThermal.mixable(tanks[slot], stack);
            FluidStack other = tanks[1 - slot];
            for (var recipe : candidates()) {
                if (slot >= recipe.inputs().size() || !recipe.accepts(slot,stack)) continue;
                if (other.isEmpty() || 1 - slot < recipe.inputs().size() && recipe.accepts(1-slot,other)) return true;
            }
            return false;
        }
        @Override public int fill(FluidStack stack, FluidAction action) {
            if (stack.isEmpty() || !feeds()) return 0;
            for (int slot = 0; slot < 2; slot++) {
                if (!tanks[slot].isEmpty() && !FluidThermal.mixable(tanks[slot], stack)) continue;
                if (!accepts(slot, stack)) continue;
                int n = Math.max(0, Math.min(stack.getAmount(), capacity(stack) - tanks[slot].getAmount()));
                if (n > 0 && action.execute()) { tanks[slot] = tanks[slot].isEmpty() ? stack.copyWithAmount(n) : FluidThermal.mix(tanks[slot], stack, n);changed(); }
                return n;
            }
            return 0;
        }
        @Override public FluidStack drain(FluidStack request, FluidAction action) {
            for (int slot = 2; slot < 4; slot++) if (gives(slot) && FluidThermal.compatible(tanks[slot], request)) return drain(slot, request.getAmount(), action);
            return FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            for (int slot = 2; slot < 4; slot++) if (gives(slot)) return drain(slot, amount, action);
            return FluidStack.EMPTY;
        }
        private FluidStack drain(int slot, int amount, FluidAction action) {
            int n = Math.min(amount, tanks[slot].getAmount());
            if (n <= 0) return FluidStack.EMPTY;
            var out = tanks[slot].copyWithAmount(n);
            if (action.execute()) { tanks[slot] = n == tanks[slot].getAmount() ? FluidStack.EMPTY : tanks[slot].copyWithAmount(tanks[slot].getAmount() - n);changed(); }
            return out;
        }
    }

    /** One catalyst slot per layer, followed by the two solid feed slots. */
    private final class Catalysts implements IItemHandler {
        private ReactionTowerBlockEntity layer(int slot) { return owner() == ReactionTowerBlockEntity.this && slot >= 0 && slot < layers() ? ReactionTowerBlockEntity.this.layer(slot) : null; }
        private boolean solid(int slot) {
            return owner() == ReactionTowerBlockEntity.this && slot >= layers() && slot < getSlots();
        }
        @Override public int getSlots() { return layers() + solids.getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) {
            if (solid(slot)) return solids.getStackInSlot(slot - layers());
            var layer = layer(slot);
            return layer == null ? ItemStack.EMPTY : layer.catalyst;
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (solid(slot)) return solids.insertItem(slot - layers(), stack, simulate);
            var layer = layer(slot);
            if (layer == null || !layer.catalyst.isEmpty() || !isItemValid(slot, stack)) return stack;
            if (!simulate) layer.setLayer(stack.copyWithCount(1));
            return stack.copyWithCount(stack.getCount() - 1);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (solid(slot)) return solids.extractItem(slot - layers(), amount, simulate);
            var layer = layer(slot);
            if (layer == null || amount <= 0 || !spent(layer.catalyst)) return ItemStack.EMPTY;
            var taken = layer.catalyst;
            if (!simulate) layer.setLayer(ItemStack.EMPTY);
            return taken.copy();
        }
        @Override public int getSlotLimit(int slot) { return solid(slot) ? solids.getSlotLimit(slot - layers()) : 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            if (solid(slot)) return solids.isItemValid(slot - layers(), stack);
            return catalyst(stack) && stack.is(catalystType(stack.getItem())) && !spent(stack);
        }
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        var owner = owner();
        String key = "reaction_tower.create_kombinat.";
        text.add(getBlockState().getBlock().getName());
        if (owner == null) { text.add(Component.translatable(key + "size", MIN_LAYERS, MAX_LAYERS));return true; }
        text.add(Component.translatable(key + "status." + owner.status));
        int trays = 0, working = 0, life = 0;
        for (int y = 0; y < owner.layers(); y++) {
            var layer = owner.layer(y);
            if (layer == null) continue;
            trays++;
            if (!layer.catalyst.isEmpty() && !spent(layer.catalyst)) { working++;life = Math.max(life, layer.catalyst.getMaxDamage() - layer.catalyst.getDamageValue()); }
        }
        var recipe = owner.shownRecipe();
        if (recipe != null && !recipe.solids().isEmpty())
            text.add(Component.translatable(key + "solids", owner.solids.getStackInSlot(0).getCount(), owner.solids.getStackInSlot(1).getCount()));
        text.add(Component.translatable(key + "catalyst", working, trays, owner.layers(), life));
        text.add(Component.translatable(key + "contents", owner.tanks[0].getAmount() + owner.tanks[1].getAmount(), owner.tanks[2].getAmount() + owner.tanks[3].getAmount(),
            owner.progress, owner.cycle));
        MachineReadings.compact(text);
        return true;
    }

    @Override public void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        if (!solids.getStackInSlot(0).isEmpty() || !solids.getStackInSlot(1).isEmpty())
            tag.put("SolidFeed", solids.serializeNBT(lookup));
        if (cycle > 0) tag.putInt("TowerCycle", cycle);
        if (flow > 0) tag.putDouble("TowerFlow", flow);
        tag.putString("Front", front.getSerializedName());
        if (!catalyst.isEmpty()) tag.put("Catalyst", catalyst.save(lookup));
        if (!status.equals("unformed") || progress > 0) { tag.putString("TowerStatus", status);tag.putInt("TowerProgress", progress); }
        if (glazed) tag.putBoolean("Glazed", true);
        if (rateFactor != 1 || conversion != 1) { tag.putFloat("RateFactor", rateFactor);tag.putFloat("Conversion", conversion);tag.putFloat("BedKelvin", bedKelvin);tag.putFloat("BedBar", bedBar); }
        if (hatchOpen) tag.putBoolean("HatchOpen", true);
        if (pressure != ATMOSPHERE) tag.putFloat("Pressure", pressure);
        if (!lastRecipe.isEmpty()) tag.putString("LastRecipe", lastRecipe);
        for (int y = 0; y < MAX_LAYERS; y++) if (temperatures[y] != AMBIENT) tag.putFloat("Temperature" + y, temperatures[y]);
        for (int i = 0; i < tanks.length; i++) if (!tanks[i].isEmpty()) tag.put("TowerTank" + i, tanks[i].save(lookup));
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        if (tag.contains("SolidFeed")) solids.deserializeNBT(lookup, tag.getCompound("SolidFeed"));
        else for (int slot = 0; slot < solids.getSlots(); slot++) solids.setStackInSlot(slot, ItemStack.EMPTY);
        cycle = tag.getInt("TowerCycle");
        flow = Math.clamp(tag.getDouble("TowerFlow"), 0, 1);
        var facing = Direction.byName(tag.getString("Front"));
        front = facing != null && facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        catalyst = tag.contains("Catalyst") ? ItemStack.parseOptional(lookup, tag.getCompound("Catalyst")) : ItemStack.EMPTY;
        status = tag.contains("TowerStatus") ? tag.getString("TowerStatus") : "unformed";
        progress = Math.max(0, tag.getInt("TowerProgress"));
        glazed = tag.getBoolean("Glazed");
        rateFactor = tag.contains("RateFactor") ? tag.getFloat("RateFactor") : 1;
        conversion = tag.contains("Conversion") ? tag.getFloat("Conversion") : 1;
        bedKelvin = tag.contains("BedKelvin") ? tag.getFloat("BedKelvin") : (float) FluidState.AMBIENT_K;
        bedBar = tag.contains("BedBar") ? tag.getFloat("BedBar") : 1;
        hatchOpen = tag.getBoolean("HatchOpen");
        pressure = tag.contains("Pressure") ? Math.clamp(tag.getFloat("Pressure"), ATMOSPHERE, MAX_PRESSURE) : ATMOSPHERE;
        lastRecipe = tag.getString("LastRecipe");
        for (int y = 0; y < MAX_LAYERS; y++) temperatures[y] = tag.contains("Temperature" + y) ? tag.getFloat("Temperature" + y) : AMBIENT;
        for (int i = 0; i < tanks.length; i++) tanks[i] = tag.contains("TowerTank" + i) ? FluidStack.parseOptional(lookup, tag.getCompound("TowerTank" + i)) : FluidStack.EMPTY;
    }
    /** The tower's own feed and product tanks (its ports show them by side and only when a flow could pass); the beds and the gauge pressure are its own values. */
    private net.createkombinat.control.ProcessMeasurable measured() {
        int capacity=0;
        for (var tank:tanks) if (!tank.isEmpty()) capacity+=capacity(tank);
        return net.createkombinat.control.ProcessMeasurement.over(java.util.Arrays.asList(tanks),capacity>0 ? capacity : VOLUME_PER_LAYER*Math.max(1,layers()));
    }
    @Override public float getFillLevelRatio() { return measured().getFillLevelRatio(); }
    @Override public float getFluidCompositionRatio(net.minecraft.world.level.material.Fluid fluid) { return measured().getFluidCompositionRatio(fluid); }
    @Override public float getCurrentTemperature() { int n=Math.min(layers(),temperatures.length);float sum=0;for (int y=0;y<n;y++) sum+=temperatures[y];return n==0 ? AMBIENT : sum/n; }
    @Override public float getCurrentPressure() { return pressure; }
}
