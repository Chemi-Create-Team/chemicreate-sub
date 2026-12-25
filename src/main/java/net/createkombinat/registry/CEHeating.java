package net.createkombinat.registry;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CEHeating {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreateKombinat.MOD_ID);
    /** The stainless shell-and-tube exchanger's pipe, 2 to 12 long; a complete run turns its first block into the controller. */
    public static final DeferredBlock<ExchangerCasingBlock> FLUID_EXCHANGER=BLOCKS.registerBlock("fluid_heat_exchanger",ExchangerCasingBlock::new,properties());
    public static final DeferredBlock<ExchangerControllerBlock> EXCHANGER_CONTROLLER=BLOCKS.registerBlock("heat_exchanger_controller",p->new ExchangerControllerBlock(p,ExchangerStructure.Kind.SHELL),properties());
    /** The tubular reactor (PFR): the shell-and-tube exchanger's run, 2 to 12 long, whose tube-side stream reacts as it passes. */
    public static final DeferredBlock<ExchangerCasingBlock> TUBULAR_REACTOR=BLOCKS.registerBlock("tubular_reactor",ExchangerCasingBlock::new,properties());
    public static final DeferredBlock<ExchangerControllerBlock> TUBULAR_REACTOR_CONTROLLER=BLOCKS.registerBlock("tubular_reactor_controller",p->new ExchangerControllerBlock(p,ExchangerStructure.Kind.REACTOR),properties());
    public static final DeferredBlock<SmartControlPipeBlock> SMART_PIPE=BLOCKS.registerBlock("smart_control_pipe",SmartControlPipeBlock::new,properties());
    public static final DeferredBlock<InstrumentPanelBlock> INSTRUMENT_PANEL=BLOCKS.registerBlock("instrument_panel",InstrumentPanelBlock::new,properties());
    private static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> TYPES=DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE,CreateKombinat.MOD_ID);
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createkombinat.block.entity.ThermalPartBlockEntity>> PART_ENTITY=TYPES.register("thermal_part",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createkombinat.block.entity.ThermalPartBlockEntity::new,FLUID_EXCHANGER.get(),TUBULAR_REACTOR.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createkombinat.block.entity.SmartControlPipeBlockEntity>> SMART_PIPE_ENTITY=TYPES.register("smart_control_pipe",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createkombinat.block.entity.SmartControlPipeBlockEntity::new,SMART_PIPE.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createkombinat.block.entity.InstrumentPanelBlockEntity>> PANEL_ENTITY=TYPES.register("instrument_panel",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createkombinat.block.entity.InstrumentPanelBlockEntity::new,INSTRUMENT_PANEL.get()).build(null));
    public static final DeferredBlock<net.createkombinat.block.InstrumentLinkBlock> INSTRUMENT_LINK=BLOCKS.registerBlock("instrument_link",net.createkombinat.block.InstrumentLinkBlock::new,properties().forceSolidOn());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createkombinat.block.entity.InstrumentLinkBlockEntity>> INSTRUMENT_LINK_ENTITY=TYPES.register("instrument_link",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createkombinat.block.entity.InstrumentLinkBlockEntity::new,INSTRUMENT_LINK.get()).build(null));
    public static final DeferredBlock<net.createkombinat.block.InstrumentBoardBlock> INSTRUMENT_BOARD=BLOCKS.registerBlock("instrument_board",net.createkombinat.block.InstrumentBoardBlock::new,properties());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<net.createkombinat.block.entity.InstrumentBoardBlockEntity>> INSTRUMENT_BOARD_ENTITY=TYPES.register("instrument_board",()->net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(net.createkombinat.block.entity.InstrumentBoardBlockEntity::new,INSTRUMENT_BOARD.get()).build(null));
    static { ITEMS.registerSimpleBlockItem(INSTRUMENT_BOARD);
        ITEMS.register("instrument_link",()->new BlockItem(INSTRUMENT_LINK.get(),new Item.Properties()) {
            @Override protected SoundEvent getPlaceSound(BlockState state,Level level,BlockPos pos,Player player) {
                return SoundType.NETHERITE_BLOCK.getPlaceSound();
            }
        });
        ITEMS.registerSimpleBlockItem(FLUID_EXCHANGER);ITEMS.registerSimpleBlockItem(TUBULAR_REACTOR);ITEMS.register("smart_control_pipe",()->new net.createkombinat.item.ControlPairingItem(SMART_PIPE.get(),new net.minecraft.world.item.Item.Properties(),false));ITEMS.register("instrument_panel",()->new net.createkombinat.item.ControlPairingItem(INSTRUMENT_PANEL.get(),new net.minecraft.world.item.Item.Properties(),true)); }
    private static BlockBehaviour.Properties properties() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion(); }
    /** A whole tank cube, like Create's fluid tank, so the faces between the run's blocks are not drawn. */
    private static BlockBehaviour.Properties tank() { return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).sound(net.minecraft.world.level.block.SoundType.NETHERITE_BLOCK); }
    private CEHeating() { }
    public static void register(IEventBus bus) { BLOCKS.register(bus);ITEMS.register(bus);TYPES.register(bus); }
}
