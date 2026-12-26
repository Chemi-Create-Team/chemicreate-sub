package net.createkombinat.registry;

import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import java.util.function.Supplier;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ElectrodeHeadBlock;
import net.createkombinat.block.ElectrolysisCellBlock;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ElectrolysisCellBlockEntity;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEElectrolysis {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredItem<Item> ELECTRODE_PLATE = ITEMS.registerSimpleItem("asbestos_wrapped_electrode");
    public static final DeferredItem<Item> STAINLESS_STEEL_ELECTRODE_PLATE = ITEMS.registerSimpleItem("stainless_steel_electrode_plate");
    private static final DeferredRegister<ArmInteractionPointType> ARM_POINTS = DeferredRegister.create(CreateRegistries.ARM_INTERACTION_POINT_TYPE, CreateKombinat.MOD_ID);

    public enum Deposit {
        IRON("iron", () -> Items.IRON_INGOT, 3, 0xbcc4cb),
        COPPER("copper", () -> Items.COPPER_INGOT, 3, 0xd78255),
        RICH_COPPER("rich_copper", () -> Items.COPPER_INGOT, 4, 0xe59965),
        ZINC("zinc", () -> com.simibubi.create.AllItems.ZINC_INGOT.get(), 3, 0x92b4a6),
        LEAD("lead", CEMetals.LEAD_NUGGET, 27, 0x73758c);

        private final Supplier<Item> metal;
        public final int amount, color;
        private final DeferredItem<Item> plain, stainless;

        Deposit(String name, Supplier<Item> metal, int amount, int color) {
            this.metal = metal;
            this.amount = amount;
            this.color = color;
            plain = ITEMS.registerSimpleItem(name + "_plated_electrode");
            stainless = ITEMS.registerSimpleItem(name + "_plated_stainless_steel_electrode");
        }

        public ItemStack plate(boolean steel) { return (steel ? stainless : plain).toStack(); }
        public boolean stainless(ItemStack stack) { return stack.is(stainless.get()); }
        public static Deposit of(ElectrolysisProcess recipe) {
            for (var deposit : values()) if (recipe.metal() == deposit.metal.get() && recipe.metalAmount() == deposit.amount) return deposit;
            return null;
        }
        public static Deposit of(ItemStack stack) {
            for (var deposit : values()) if (stack.is(deposit.plain.get()) || deposit.stainless(stack)) return deposit;
            return null;
        }
    }

    public static final DeferredBlock<ElectrolysisCellBlock> CELL = BLOCKS.registerBlock("stainless_steel_basin", ElectrolysisCellBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredBlock<ElectrodeHeadBlock> HEAD = BLOCKS.registerBlock("electrolysis_electrode_head", ElectrodeHeadBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final Supplier<BlockEntityType<ElectrolysisCellBlockEntity>> CELL_ENTITY = TYPES.register("stainless_steel_basin",
        () -> BlockEntityType.Builder.of(ElectrolysisCellBlockEntity::new, CELL.get()).build(null));
    public static final Supplier<BlockEntityType<ElectrodeHeadBlockEntity>> HEAD_ENTITY = TYPES.register("electrolysis_electrode_head",
        () -> BlockEntityType.Builder.of(ElectrodeHeadBlockEntity::new, HEAD.get()).build(null));
    static {
        ITEMS.registerSimpleBlockItem(CELL);
        ITEMS.registerItem("electrolysis_electrode_head", properties -> new net.createkombinat.block.ElectrodeHeadItem(HEAD.get(), properties));
    }
    private CEElectrolysis() { }
    public static final Supplier<ArmInteractionPointType> HEAD_POINT =
        ARM_POINTS.register("electrode_head", () -> new ArmInteractionPointType() {
            @Override public boolean canCreatePoint(Level level, BlockPos pos, BlockState state) { return state.is(HEAD.get()); }
            @Override public ArmInteractionPoint createPoint(Level level, BlockPos pos, BlockState state) {
                return new ArmInteractionPoint(this, level, pos, state) {
                    @Override protected net.minecraft.world.phys.Vec3 getInteractionPositionVector() {
                        return net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(0, 1, 0);
                    }
                    @Override public int getSlotCount(ArmBlockEntity arm) { return 1; }
                    @Override public ItemStack insert(ArmBlockEntity arm, ItemStack stack, boolean simulate) {
                        if (!(level.getBlockEntity(pos) instanceof ElectrodeHeadBlockEntity head) || !head.raised() || head.lowering())
                            return stack;
                        return net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(head.rack(), stack, simulate);
                    }
                    @Override public ItemStack extract(ArmBlockEntity arm, int slot, int amount, boolean simulate) {
                        return slot == 0 && amount > 0 && level.getBlockEntity(pos) instanceof ElectrodeHeadBlockEntity head
                            ? head.takeDeposit(simulate) : ItemStack.EMPTY;
                    }
                };
            }
        });
    public static void register(IEventBus bus) {
        Deposit.values();
        ARM_POINTS.register(bus);
        BLOCKS.register(bus);TYPES.register(bus);ITEMS.register(bus);
        bus.addListener(ElectrolysisCellBlockEntity::registerCapabilities);
        bus.addListener(ElectrodeHeadBlockEntity::registerCapabilities);
    }
}
