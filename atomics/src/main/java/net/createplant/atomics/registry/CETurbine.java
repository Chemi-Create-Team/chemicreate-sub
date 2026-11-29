package net.createplant.atomics.registry;

import java.util.function.Supplier;
import net.createplant.CreatePlant;
import net.createplant.atomics.block.CondenserCoolingPortBlock;
import net.createplant.atomics.block.CondenserWaterboxBlock;
import net.createplant.atomics.block.HighPressureTurbineEndBlock;
import net.createplant.atomics.block.HighPressureTurbinePartBlock;
import net.createplant.atomics.block.SteamTurbineBlock;
import net.createplant.atomics.block.TurbineUnit;
import net.createplant.atomics.block.entity.CondenserCoolingPortBlockEntity;
import net.createplant.atomics.block.entity.CondenserWaterboxBlockEntity;
import net.createplant.atomics.block.entity.HighPressureTurbineEndBlockEntity;
import net.createplant.atomics.block.entity.HighPressureTurbinePartBlockEntity;
import net.createplant.atomics.block.entity.SteamTurbineBlockEntity;
import net.createplant.atomics.item.TurbineBladeItem;
import net.createplant.atomics.item.TurbineUnitItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Steam turbine set and surface condenser (ids stay in the shared namespace). */
public final class CETurbine {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreatePlant.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreatePlant.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreatePlant.MOD_ID);
    private static BlockBehaviour.Properties iron() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion(); }
    private static BlockBehaviour.Properties steel() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(6).sound(SoundType.NETHERITE_BLOCK).noOcclusion().forceSolidOn(); }

    public static final DeferredBlock<SteamTurbineBlock> STEAM_TURBINE = BLOCKS.registerBlock("steam_turbine",
        p -> new SteamTurbineBlock(p, CETurbine.LOW_PRESSURE_TURBINE_BLADE::get, true, 4, 2), iron());
    public static final DeferredBlock<SteamTurbineBlock> HIGH_PRESSURE_STEAM_TURBINE = BLOCKS.registerBlock("high_pressure_steam_turbine",
        p -> new SteamTurbineBlock(p, CETurbine.HIGH_PRESSURE_TURBINE_BLADE::get, false, 4, 6), iron());
    public static final DeferredBlock<SteamTurbineBlock> BOOSTED_STEAM_TURBINE = BLOCKS.registerBlock("boosted_steam_turbine",
        p -> new SteamTurbineBlock(p, CETurbine.LOW_PRESSURE_TURBINE_BLADE::get, true, 4, 2, true), iron());
    public static final DeferredBlock<SteamTurbineBlock> BOOSTED_HIGH_PRESSURE_STEAM_TURBINE = BLOCKS.registerBlock("boosted_high_pressure_steam_turbine",
        p -> new SteamTurbineBlock(p, CETurbine.HIGH_PRESSURE_TURBINE_BLADE::get, false, 4, 6, true), iron());
    public static final DeferredBlock<HighPressureTurbinePartBlock> HIGH_PRESSURE_TURBINE_PART = BLOCKS.registerBlock("high_pressure_turbine_part",
        HighPressureTurbinePartBlock::new, iron());
    public static final DeferredBlock<HighPressureTurbineEndBlock> HIGH_PRESSURE_TURBINE_END = BLOCKS.registerBlock("high_pressure_turbine_end",
        HighPressureTurbineEndBlock::new, iron());
    public static final DeferredBlock<HighPressureTurbineEndBlock> LOW_PRESSURE_TURBINE_END = BLOCKS.registerBlock("low_pressure_turbine_end",
        p -> new HighPressureTurbineEndBlock(p, true), iron());

    public static final DeferredBlock<CondenserWaterboxBlock> CONDENSER = BLOCKS.registerBlock("condenser_waterbox", CondenserWaterboxBlock::new, steel());
    public static final DeferredBlock<Block> CONDENSER_SHELL = BLOCKS.registerSimpleBlock("condenser_shell", steel());
    public static final DeferredBlock<Block> CONDENSER_TUBES = BLOCKS.registerSimpleBlock("condenser_tube_bundle", steel());
    public static final DeferredBlock<CondenserCoolingPortBlock> CONDENSER_INLET = BLOCKS.registerBlock("condenser_cooling_inlet", p -> new CondenserCoolingPortBlock(p, true), steel());
    public static final DeferredBlock<CondenserCoolingPortBlock> CONDENSER_OUTLET = BLOCKS.registerBlock("condenser_cooling_outlet", p -> new CondenserCoolingPortBlock(p, false), steel());
    static { java.util.List.of(CONDENSER, CONDENSER_SHELL, CONDENSER_TUBES, CONDENSER_INLET, CONDENSER_OUTLET).forEach(ITEMS::registerSimpleBlockItem); }

    public static final DeferredItem<TurbineBladeItem> HIGH_PRESSURE_TURBINE_BLADE = ITEMS.register("high_pressure_turbine_blade", () -> new TurbineBladeItem(new Item.Properties()));
    public static final DeferredItem<TurbineBladeItem> LOW_PRESSURE_TURBINE_BLADE = ITEMS.register("low_pressure_turbine_blade", () -> new TurbineBladeItem(new Item.Properties()));
    public static final DeferredItem<Item> LOW_PRESSURE_TURBINE_CASING = ITEMS.register("low_pressure_turbine_casing", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HIGH_PRESSURE_TURBINE_CASING = ITEMS.register("high_pressure_turbine_casing", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TARBIN_END = ITEMS.register("tarbin_end", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> LOW_PRESSURE_TURBINE_END_ITEM = ITEMS.register("low_pressure_turbine_end", () -> new Item(new Item.Properties()));
    public static final DeferredItem<TurbineUnitItem> HIGH_PRESSURE_TURBINE_UNIT = ITEMS.register("high_pressure_turbine_unit",
        () -> new TurbineUnitItem(new Item.Properties(), TurbineUnit.Stage.HIGH));
    public static final DeferredItem<TurbineUnitItem> LOW_PRESSURE_TURBINE_UNIT = ITEMS.register("low_pressure_turbine_unit",
        () -> new TurbineUnitItem(new Item.Properties(), TurbineUnit.Stage.LOW));

    public static final Supplier<BlockEntityType<SteamTurbineBlockEntity>> STEAM_TURBINE_ENTITY = TYPES.register("steam_turbine",
        () -> BlockEntityType.Builder.of(SteamTurbineBlockEntity::new, STEAM_TURBINE.get(), HIGH_PRESSURE_STEAM_TURBINE.get(),
            BOOSTED_STEAM_TURBINE.get(), BOOSTED_HIGH_PRESSURE_STEAM_TURBINE.get()).build(null));
    public static final Supplier<BlockEntityType<HighPressureTurbinePartBlockEntity>> HIGH_PRESSURE_TURBINE_PART_ENTITY = TYPES.register("high_pressure_turbine_part",
        () -> BlockEntityType.Builder.of(HighPressureTurbinePartBlockEntity::new, HIGH_PRESSURE_TURBINE_PART.get()).build(null));
    public static final Supplier<BlockEntityType<HighPressureTurbineEndBlockEntity>> HIGH_PRESSURE_TURBINE_END_ENTITY = TYPES.register("high_pressure_turbine_end",
        () -> BlockEntityType.Builder.of(HighPressureTurbineEndBlockEntity::new, HIGH_PRESSURE_TURBINE_END.get(), LOW_PRESSURE_TURBINE_END.get()).build(null));
    public static final Supplier<BlockEntityType<CondenserWaterboxBlockEntity>> CONDENSER_ENTITY = TYPES.register("condenser_waterbox",
        () -> BlockEntityType.Builder.of(CondenserWaterboxBlockEntity::new, CONDENSER.get()).build(null));
    public static final Supplier<BlockEntityType<CondenserCoolingPortBlockEntity>> CONDENSER_PORT_ENTITY = TYPES.register("condenser_cooling_port",
        () -> BlockEntityType.Builder.of(CondenserCoolingPortBlockEntity::new, CONDENSER_INLET.get(), CONDENSER_OUTLET.get()).build(null));

    private CETurbine() { }

    public static boolean isBoostedSteamTurbine(BlockState state) {
        return state.is(BOOSTED_STEAM_TURBINE.get()) || state.is(BOOSTED_HIGH_PRESSURE_STEAM_TURBINE.get());
    }
    public static boolean isLowPressureSteamTurbine(BlockState state) {
        return state.is(STEAM_TURBINE.get()) || state.is(BOOSTED_STEAM_TURBINE.get());
    }
    public static boolean isHighPressureSteamTurbine(BlockState state) {
        return state.is(HIGH_PRESSURE_STEAM_TURBINE.get()) || state.is(BOOSTED_HIGH_PRESSURE_STEAM_TURBINE.get());
    }
    public static boolean isCasedSteamTurbine(BlockState state) {
        return isHighPressureSteamTurbine(state) || isLowPressureSteamTurbine(state);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus); ITEMS.register(bus); TYPES.register(bus);
        bus.addListener(CETurbine::capabilities);
        bus.addListener(HighPressureTurbinePartBlockEntity::registerCapabilities);
        bus.addListener(SteamTurbineBlockEntity::registerCapabilities);
        bus.addListener(HighPressureTurbineEndBlockEntity::registerCapabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CONDENSER_PORT_ENTITY.get(), (be, side) -> {
            var owner = be.owner();
            return side == null || owner == null ? null : owner.coolingPort(((CondenserCoolingPortBlock) be.getBlockState().getBlock()).input);
        });
    }
}
