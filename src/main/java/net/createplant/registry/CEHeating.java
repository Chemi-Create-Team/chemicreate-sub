package net.createplant.registry;

import net.createplant.CreatePlant;
import net.createplant.block.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CEHeating {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(CreatePlant.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreatePlant.MOD_ID);
    /** The stainless shell-and-tube exchanger's pipe, 2 to 12 long; a complete run turns its first block into the controller. */
    public static final DeferredBlock<ExchangerCasingBlock> FLUID_EXCHANGER=BLOCKS.registerBlock("fluid_heat_exchanger",ExchangerCasingBlock::new,properties());
    public static final DeferredBlock<ExchangerControllerBlock> EXCHANGER_CONTROLLER=BLOCKS.registerBlock("heat_exchanger_controller",p->new ExchangerControllerBlock(p,ExchangerStructure.Kind.SHELL),properties());
    /** The tubular reactor (PFR): the shell-and-tube exchanger's run, 2 to 12 long, whose tube-side stream reacts as it passes. */
    public static final DeferredBlock<ExchangerCasingBlock> TUBULAR_REACTOR=BLOCKS.registerBlock("tubular_reactor",ExchangerCasingBlock::new,properties());
    public static final DeferredBlock<ExchangerControllerBlock> TUBULAR_REACTOR_CONTROLLER=BLOCKS.registerBlock("tubular_reactor_controller",p->new ExchangerControllerBlock(p,ExchangerStructure.Kind.REACTOR),properties());
    public static final DeferredBlock<SmartControlPipeBlock> SMART_PIPE=BLOCKS.registerBlock("smart_control_pipe",SmartControlPipeBlock::new,properties());
    public static final DeferredBlock<InstrumentPanelBlock> INSTRUMENT_PANEL=BLOCKS.registerBlock("instrument_panel",InstrumentPanelBlock::new,properties());
    private static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> TYPES=DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE,CreatePlant.MOD_ID);
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createplant.block.entity.ThermalPartBlockEntity>> PART_ENTITY=TYPES.register("thermal_part",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createplant.block.entity.ThermalPartBlockEntity::new,FLUID_EXCHANGER.get(),TUBULAR_REACTOR.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createplant.block.entity.SmartControlPipeBlockEntity>> SMART_PIPE_ENTITY=TYPES.register("smart_control_pipe",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createplant.block.entity.SmartControlPipeBlockEntity::new,SMART_PIPE.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createplant.block.entity.InstrumentPanelBlockEntity>> PANEL_ENTITY=TYPES.register("instrument_panel",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createplant.block.entity.InstrumentPanelBlockEntity::new,INSTRUMENT_PANEL.get()).build(null));
    public static final DeferredBlock<net.createplant.block.FieldTransmitterBlock> FIELD_TRANSMITTER=BLOCKS.registerBlock("field_transmitter",net.createplant.block.FieldTransmitterBlock::new,properties().forceSolidOn());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createplant.block.entity.FieldTransmitterBlockEntity>> FIELD_TRANSMITTER_ENTITY=TYPES.register("field_transmitter",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createplant.block.entity.FieldTransmitterBlockEntity::new,FIELD_TRANSMITTER.get()).build(null));
    public static final DeferredBlock<net.createplant.block.DcsTerminalBlock> DCS_TERMINAL=BLOCKS.registerBlock("dcs_terminal",net.createplant.block.DcsTerminalBlock::new,properties().forceSolidOn());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createplant.block.entity.DcsTerminalBlockEntity>> DCS_TERMINAL_ENTITY=TYPES.register("dcs_terminal",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createplant.block.entity.DcsTerminalBlockEntity::new,DCS_TERMINAL.get()).build(null));
    public static final DeferredBlock<net.createplant.block.ProcessGraphicPanelBlock> GRAPHIC_PANEL=BLOCKS.registerBlock("process_graphic_panel",net.createplant.block.ProcessGraphicPanelBlock::new,properties());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createplant.block.entity.ProcessGraphicPanelBlockEntity>> GRAPHIC_PANEL_ENTITY=TYPES.register("process_graphic_panel",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createplant.block.entity.ProcessGraphicPanelBlockEntity::new,GRAPHIC_PANEL.get()).build(null));
    static { ITEMS.registerSimpleBlockItem(GRAPHIC_PANEL);ITEMS.register("instrument_link_tool",()->new net.createplant.item.InstrumentLinkToolItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));ITEMS.register("dcs_terminal",()->new net.createplant.item.DcsTerminalItem(DCS_TERMINAL.get(),new net.minecraft.world.item.Item.Properties()));ITEMS.register("field_transmitter",()->new net.createplant.item.FieldTransmitterItem(FIELD_TRANSMITTER.get(),new net.minecraft.world.item.Item.Properties()));ITEMS.registerSimpleBlockItem(FLUID_EXCHANGER);ITEMS.registerSimpleBlockItem(TUBULAR_REACTOR);ITEMS.registerSimpleItem("iron_pipe");ITEMS.register("smart_control_pipe",()->new net.createplant.item.ControlPairingItem(SMART_PIPE.get(),new net.minecraft.world.item.Item.Properties(),false));ITEMS.register("instrument_panel",()->new net.createplant.item.ControlPairingItem(INSTRUMENT_PANEL.get(),new net.minecraft.world.item.Item.Properties(),true)); }
    private static BlockBehaviour.Properties properties() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion(); }
    /** A whole tank cube, like Create's fluid tank, so the faces between the run's blocks are not drawn. */
    private static BlockBehaviour.Properties tank() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).sound(net.minecraft.world.level.block.SoundType.NETHERITE_BLOCK); }
    private CEHeating() { }
    public static void register(IEventBus bus) { BLOCKS.register(bus);ITEMS.register(bus);TYPES.register(bus); }
}
