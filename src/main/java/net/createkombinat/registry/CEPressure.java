package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CEPressure {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE,CreateKombinat.MOD_ID);
    public static final DeferredBlock<net.createkombinat.block.BoilerSafetyValveBlock> SAFETY_VALVE = BLOCKS.registerBlock("boiler_safety_valve", net.createkombinat.block.BoilerSafetyValveBlock::new, properties());
    public static final DeferredBlock<PressureValveBlock> REDUCER=BLOCKS.registerBlock("pressure_reducing_valve",PressureValveBlock::new,properties());
    public static final Supplier<BlockEntityType<PressureValveBlockEntity>> VALVE_ENTITY=TYPES.register("pressure_control_valve",()->BlockEntityType.Builder.of(PressureValveBlockEntity::new,REDUCER.get()).build(null));
    public static final DeferredBlock<net.createkombinat.block.SmartBoilerControllerBlock> BOILER_CONTROLLER=BLOCKS.registerBlock("smart_boiler_controller",net.createkombinat.block.SmartBoilerControllerBlock::new,properties());
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.SmartBoilerControllerBlockEntity>> BOILER_CONTROLLER_ENTITY=TYPES.register("smart_boiler_controller",()->BlockEntityType.Builder.of(net.createkombinat.block.entity.SmartBoilerControllerBlockEntity::new,BOILER_CONTROLLER.get()).build(null));
    private static BlockBehaviour.Properties properties() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion(); }
    public static void register(IEventBus bus) { for(var block:java.util.List.of(REDUCER,BOILER_CONTROLLER,SAFETY_VALVE)) ITEMS.registerSimpleBlockItem(block);BLOCKS.register(bus);ITEMS.register(bus);TYPES.register(bus);bus.addListener(PressureValveBlockEntity::registerCapabilities);bus.addListener(net.createkombinat.block.entity.SmartBoilerControllerBlockEntity::registerCapabilities); }
    private CEPressure() { }
}
