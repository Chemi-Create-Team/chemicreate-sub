package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import java.util.function.Predicate;
import net.createkombinat.block.StainlessEncasedPipeBlock;
import net.createkombinat.block.StainlessPipeBlock;
import net.createkombinat.block.StainlessGlassPipeBlock;
import net.createkombinat.block.StainlessStraightPipeBlock;
import net.createkombinat.block.MaterialPipeBlock;
import net.createkombinat.block.PlantFluidTankBlock;
import net.createkombinat.block.entity.GasOnlyFluidHandler;
import net.createkombinat.block.entity.MaterialPipeBlockEntity;
import net.createkombinat.block.entity.PlantFluidTankBlockEntity;
import net.createkombinat.transport.PipeMaterial;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CETransport {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,CreateKombinat.MOD_ID);
    public static final DeferredBlock<MaterialPipeBlock> NICKEL_ALLOY_PIPE=pipe("nickel_alloy_pipe",PipeMaterial.NICKEL_ALLOY);
    public static final DeferredBlock<MaterialPipeBlock> CERAMIC_PIPE=pipe("ceramic_pipe",PipeMaterial.CERAMIC,BlockBehaviour.Properties.ofFullCopy(Blocks.TERRACOTTA).noOcclusion());
    public static final DeferredBlock<com.simibubi.create.content.fluids.spout.SpoutBlock> IRON_SPOUT =
        BLOCKS.registerBlock("iron_spout", com.simibubi.create.content.fluids.spout.SpoutBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    public static final DeferredBlock<com.simibubi.create.content.fluids.drain.ItemDrainBlock> IRON_ITEM_DRAIN =
        BLOCKS.registerBlock("iron_item_drain", com.simibubi.create.content.fluids.drain.ItemDrainBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    static {
        ITEMS.registerSimpleItem("unfired_ceramic_pipe");
        ITEMS.registerSimpleBlockItem(IRON_SPOUT);
        ITEMS.registerSimpleBlockItem(IRON_ITEM_DRAIN);
    }
    public static final java.util.List<DeferredBlock<net.createkombinat.block.MaterialPumpBlock>> MATERIAL_PUMPS=
        java.util.List.of(pump("nickel_alloy", 1.11f, PipeMaterial.NICKEL_ALLOY),
            pump("stainless_steel", 1.04f, PipeMaterial.STAINLESS));
    public static final Supplier<BlockEntityType<com.simibubi.create.content.fluids.pump.PumpBlockEntity>> MATERIAL_PUMP_ENTITY=TYPES.register("material_pump",()->
        BlockEntityType.Builder.of((pos,state)->new com.simibubi.create.content.fluids.pump.PumpBlockEntity(CETransport.MATERIAL_PUMP_ENTITY.get(),pos,state),
            MATERIAL_PUMPS.stream().map(DeferredBlock::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    public static final Supplier<BlockEntityType<MaterialPipeBlockEntity>> PIPE=TYPES.register("material_pipe",()->
        BlockEntityType.Builder.of(MaterialPipeBlockEntity::new,NICKEL_ALLOY_PIPE.get(),CERAMIC_PIPE.get()).build(null));
    // Create's fluid pipe, encased pipe and glass pipe in stainless steel: Create's shapes and behaviour with their own material.
    public static final DeferredBlock<StainlessPipeBlock> STAINLESS_PIPE=BLOCKS.registerBlock("stainless_steel_pipe",StainlessPipeBlock::new,stainlessPipe().forceSolidOff());
    public static final DeferredBlock<StainlessEncasedPipeBlock> STAINLESS_ENCASED_PIPE=BLOCKS.registerBlock("stainless_steel_encased_pipe",StainlessEncasedPipeBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion().mapColor(MapColor.TERRACOTTA_LIGHT_GRAY));
    public static final DeferredBlock<StainlessGlassPipeBlock> STAINLESS_GLASS_PIPE=BLOCKS.registerBlock("stainless_steel_glass_pipe",StainlessGlassPipeBlock::new,stainlessPipe().noOcclusion());
    public static final DeferredBlock<StainlessStraightPipeBlock> STAINLESS_STRAIGHT_PIPE=BLOCKS.registerBlock("stainless_steel_straight_pipe",StainlessStraightPipeBlock::new,stainlessPipe().forceSolidOff());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> STAINLESS_PIPE_ITEM=ITEMS.registerSimpleBlockItem(STAINLESS_PIPE);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> STAINLESS_STRAIGHT_PIPE_ITEM=ITEMS.registerSimpleBlockItem(STAINLESS_STRAIGHT_PIPE);
    public static final Supplier<BlockEntityType<com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity>> STAINLESS_PIPE_ENTITY=TYPES.register("stainless_steel_pipe",()->
        BlockEntityType.Builder.of((pos,state)->new com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity(CETransport.STAINLESS_PIPE_ENTITY.get(),pos,state),STAINLESS_PIPE.get()).build(null));
    public static final Supplier<BlockEntityType<com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity>> STAINLESS_ENCASED_PIPE_ENTITY=TYPES.register("stainless_steel_encased_pipe",()->
        BlockEntityType.Builder.of((pos,state)->new com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity(CETransport.STAINLESS_ENCASED_PIPE_ENTITY.get(),pos,state),STAINLESS_ENCASED_PIPE.get()).build(null));
    public static final Supplier<BlockEntityType<com.simibubi.create.content.fluids.pipes.StraightPipeBlockEntity>> STAINLESS_GLASS_PIPE_ENTITY=TYPES.register("stainless_steel_glass_pipe",()->
        BlockEntityType.Builder.of((pos,state)->new com.simibubi.create.content.fluids.pipes.StraightPipeBlockEntity(CETransport.STAINLESS_GLASS_PIPE_ENTITY.get(),pos,state),STAINLESS_GLASS_PIPE.get()).build(null));
    public static final Supplier<BlockEntityType<com.simibubi.create.content.fluids.pipes.StraightPipeBlockEntity>> STAINLESS_STRAIGHT_PIPE_ENTITY=TYPES.register("stainless_steel_straight_pipe",()->
        BlockEntityType.Builder.of((pos,state)->new com.simibubi.create.content.fluids.pipes.StraightPipeBlockEntity(CETransport.STAINLESS_STRAIGHT_PIPE_ENTITY.get(),pos,state),STAINLESS_STRAIGHT_PIPE.get()).build(null));
    public static final DeferredBlock<net.createkombinat.block.HorizontalFluidTankBlock> STAINLESS_BOILER=BLOCKS.registerBlock("stainless_boiler",
        p->new net.createkombinat.block.HorizontalFluidTankBlock(p,()->CETransport.STAINLESS_BOILER_ENTITY.get()),
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().sound(SoundType.METAL));
    static { ITEMS.registerSimpleBlockItem(STAINLESS_BOILER); }
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.HorizontalTankBlockEntity>> STAINLESS_BOILER_ENTITY=TYPES.register("stainless_boiler",()->
        BlockEntityType.Builder.of(net.createkombinat.block.entity.HorizontalTankBlockEntity::stainless,STAINLESS_BOILER.get()).build(null));
    // The vacuum-jacketed cryogenic tank: an octagonal pressure vessel lying on saddles, formed only at the container sizes.
    public static final DeferredBlock<net.createkombinat.block.SizedCryogenicTankBlock> CRYOGENIC_TANK=cryogenic("cryogenic_tank",1,()->CETransport.CRYOGENIC_TANK_ENTITY.get());
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.SizedCryogenicTankBlockEntity>> CRYOGENIC_TANK_ENTITY=cryogenicEntity("cryogenic_tank",()->CETransport.CRYOGENIC_TANK_ENTITY.get(),CRYOGENIC_TANK);
    public static final DeferredBlock<net.createkombinat.block.SizedCryogenicTankBlock> CRYOGENIC_TANK_2X2=cryogenic("cryogenic_tank_2x2",2,()->CETransport.CRYOGENIC_TANK_2X2_ENTITY.get());
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.SizedCryogenicTankBlockEntity>> CRYOGENIC_TANK_2X2_ENTITY=cryogenicEntity("cryogenic_tank_2x2",()->CETransport.CRYOGENIC_TANK_2X2_ENTITY.get(),CRYOGENIC_TANK_2X2);
    public static final DeferredBlock<net.createkombinat.block.SizedCryogenicTankBlock> CRYOGENIC_TANK_3X3=cryogenic("cryogenic_tank_3x3",3,()->CETransport.CRYOGENIC_TANK_3X3_ENTITY.get());
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.SizedCryogenicTankBlockEntity>> CRYOGENIC_TANK_3X3_ENTITY=cryogenicEntity("cryogenic_tank_3x3",()->CETransport.CRYOGENIC_TANK_3X3_ENTITY.get(),CRYOGENIC_TANK_3X3);
    // The cells round a 2 x 2 or 3 x 3 cryogenic tank's blocks: its body and its pipe ports.
    public static final DeferredBlock<net.createkombinat.block.CryogenicTankShellBlock> CRYOGENIC_TANK_SHELL=BLOCKS.registerBlock("cryogenic_tank_shell",net.createkombinat.block.CryogenicTankShellBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).sound(SoundType.NETHERITE_BLOCK));
    public static final Supplier<BlockEntityType<net.minecraft.world.level.block.entity.BlockEntity>> CRYOGENIC_TANK_SHELL_ENTITY=TYPES.register("cryogenic_tank_shell",()->
        BlockEntityType.Builder.<net.minecraft.world.level.block.entity.BlockEntity>of((pos,state)->new net.minecraft.world.level.block.entity.BlockEntity(CETransport.CRYOGENIC_TANK_SHELL_ENTITY.get(),pos,state){},CRYOGENIC_TANK_SHELL.get()).build(null));
    // A riveted iron-grey Create-style tank body for the separator.
    public static final DeferredBlock<net.createkombinat.block.AmmoniaSeparatorBlock> AMMONIA_SEPARATOR=BLOCKS.registerBlock("ammonia_separator",p->new net.createkombinat.block.AmmoniaSeparatorBlock(p,()->CETransport.AMMONIA_SEPARATOR_ENTITY.get()),
        BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion());
    static { ITEMS.register("ammonia_separator",()->new net.createkombinat.item.PlantTankItem(AMMONIA_SEPARATOR.get(),new net.minecraft.world.item.Item.Properties())); }
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity>> AMMONIA_SEPARATOR_ENTITY=TYPES.register("ammonia_separator",()->
        BlockEntityType.Builder.of(net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity::new,AMMONIA_SEPARATOR.get()).build(null));
    // The Haber-Bosch tower: a 3x3 shell round a core of triiron tetroxide piles.
    public static final DeferredBlock<net.createkombinat.block.ReactionTowerBlock> REACTION_TOWER=BLOCKS.registerBlock("reaction_tower",p->new net.createkombinat.block.ReactionTowerBlock(p,()->CETransport.REACTION_TOWER_ENTITY.get()),
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().sound(SoundType.NETHERITE_BLOCK));
    static { ITEMS.register("reaction_tower",()->new net.createkombinat.item.PlantTankItem(REACTION_TOWER.get(),new net.minecraft.world.item.Item.Properties())); }
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.ReactionTowerBlockEntity>> REACTION_TOWER_ENTITY=TYPES.register("reaction_tower",()->
        BlockEntityType.Builder.of(net.createkombinat.block.entity.ReactionTowerBlockEntity::new,REACTION_TOWER.get()).build(null));
    // Any liquid or gas: the vacuum-jacketed cryogenic tank keeps its contents' temperature.
    public static final DeferredBlock<PlantFluidTankBlock> IRON_TANK=tank("iron_tank",()->CETransport.IRON_TANK_ENTITY.get(),stack->true);
    public static final Supplier<BlockEntityType<PlantFluidTankBlockEntity>> IRON_TANK_ENTITY=tankEntity("iron_tank",IRON_TANK);
    /** A cryogenic tank of section span x span, the octagonal vessel centred on one row of blocks. */
    private static DeferredBlock<net.createkombinat.block.SizedCryogenicTankBlock> cryogenic(String name,int span,Supplier<? extends BlockEntityType<? extends com.simibubi.create.content.fluids.tank.FluidTankBlockEntity>> type) {
        var block=BLOCKS.registerBlock(name,p->new net.createkombinat.block.SizedCryogenicTankBlock(p,span,type),BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().sound(SoundType.NETHERITE_BLOCK));
        ITEMS.registerItem(name,p->new net.createkombinat.item.SizedCryogenicTankItem(block.get(),p));
        return block;
    }
    private static Supplier<BlockEntityType<net.createkombinat.block.entity.SizedCryogenicTankBlockEntity>> cryogenicEntity(String name,Supplier<BlockEntityType<net.createkombinat.block.entity.SizedCryogenicTankBlockEntity>> self,DeferredBlock<net.createkombinat.block.SizedCryogenicTankBlock> block) {
        return TYPES.register(name,()->BlockEntityType.Builder.of((pos,state)->new net.createkombinat.block.entity.SizedCryogenicTankBlockEntity(self.get(),pos,state),block.get()).build(null));
    }
    // Old worlds: the retired "lidded_vessel" block becomes the stirred tank.
    static {
        BLOCKS.addAlias(CreateKombinat.location("lidded_vessel"),CreateKombinat.location("stirred_tank"));
        ITEMS.addAlias(CreateKombinat.location("lidded_vessel"),CreateKombinat.location("stirred_tank"));
        TYPES.addAlias(CreateKombinat.location("lidded_vessel"),CreateKombinat.location("stirred_tank"));
        // The high-pressure separator was removed: the ordinary gas-liquid separator now takes the wet steam.
        BLOCKS.addAlias(CreateKombinat.location("high_pressure_separator"),CreateKombinat.location("ammonia_separator"));
        ITEMS.addAlias(CreateKombinat.location("high_pressure_separator"),CreateKombinat.location("ammonia_separator"));
        BLOCKS.addAlias(CreateKombinat.location("gas_tank_container"),CreateKombinat.location("cryogenic_tank"));
        ITEMS.addAlias(CreateKombinat.location("gas_tank_container"),CreateKombinat.location("cryogenic_tank"));
        TYPES.addAlias(CreateKombinat.location("gas_tank_container"),CreateKombinat.location("cryogenic_tank"));
        // The pulsation damping tube is gone: an old gas receiver becomes the telescoping gas holder.
        BLOCKS.addAlias(CreateKombinat.location("gas_receiver"),CreateKombinat.location("gas_holder"));
        ITEMS.addAlias(CreateKombinat.location("gas_receiver"),CreateKombinat.location("gas_holder"));
        TYPES.addAlias(CreateKombinat.location("gas_receiver"),CreateKombinat.location("gas_holder"));
    }
    // The stirred tank: the same 3x3 vessel, the only one that stirs when a stirrer sits on its roof. A separate block entity type keeps it from joining a stainless tank.
    public static final DeferredBlock<net.createkombinat.block.StirredTankBlock> STIRRED_TANK=BLOCKS.registerBlock("stirred_tank",net.createkombinat.block.StirredTankBlock::new,
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().sound(SoundType.NETHERITE_BLOCK).dynamicShape());
    static { ITEMS.register("stirred_tank",()->new net.createkombinat.item.StirredTankItem(STIRRED_TANK.get(),new net.minecraft.world.item.Item.Properties())); }
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.StirredTankBlockEntity>> STIRRED_TANK_ENTITY=TYPES.register("stirred_tank",()->
        BlockEntityType.Builder.of((pos,state)->new net.createkombinat.block.entity.StirredTankBlockEntity(CETransport.STIRRED_TANK_ENTITY.get(),pos,state),STIRRED_TANK.get()).build(null));
    // The covered stirred tank: a stirred tank whose 3x3 roof is closed by a plate round the stirrer's shaft, so its gas stays in. Its own type keeps it
    // from joining an open one.
    public static final DeferredBlock<net.createkombinat.block.StirredTankBlock> COVERED_STIRRED_TANK=BLOCKS.registerBlock("covered_stirred_tank",net.createkombinat.block.StirredTankBlock::covered,
        BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().sound(SoundType.NETHERITE_BLOCK).dynamicShape());
    static { ITEMS.register("covered_stirred_tank",()->new net.createkombinat.item.StirredTankItem(COVERED_STIRRED_TANK.get(),new net.minecraft.world.item.Item.Properties())); }
    public static final Supplier<BlockEntityType<net.createkombinat.block.entity.StirredTankBlockEntity>> COVERED_STIRRED_TANK_ENTITY=TYPES.register("covered_stirred_tank",()->
        BlockEntityType.Builder.of((pos,state)->new net.createkombinat.block.entity.StirredTankBlockEntity(CETransport.COVERED_STIRRED_TANK_ENTITY.get(),pos,state),COVERED_STIRRED_TANK.get()).build(null));
    /** Legacy storable gases and every process gas flagged in the transport table. */
    public static boolean gas(FluidStack stack) { return net.createkombinat.thermal.FluidState.gas(stack); }
    private static DeferredBlock<MaterialPipeBlock> pipe(String id,PipeMaterial material) {
        return pipe(id,material,BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
    }
    private static DeferredBlock<MaterialPipeBlock> pipe(String id,PipeMaterial material,BlockBehaviour.Properties properties) {
        var block=BLOCKS.registerBlock(id,p->new MaterialPipeBlock(p,material),properties);
        ITEMS.registerSimpleBlockItem(block);return block;
    }
    private static DeferredBlock<net.createkombinat.block.MaterialPumpBlock> pump(String id,float pitch,PipeMaterial material) {
        var block=BLOCKS.registerBlock(id+"_pump",properties->new net.createkombinat.block.MaterialPumpBlock(properties,pitch,material),
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
        ITEMS.registerSimpleBlockItem(block);return block;
    }
    private static BlockBehaviour.Properties gauge() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion().mapColor(MapColor.PODZOL);
    }
    private static BlockBehaviour.Properties stainlessPipe() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).mapColor(MapColor.METAL).sound(SoundType.METAL);
    }
    private static DeferredBlock<PlantFluidTankBlock> tank(String id,Supplier<BlockEntityType<PlantFluidTankBlockEntity>> type,Predicate<FluidStack> accepts) {
        var block=BLOCKS.registerBlock(id,p->new PlantFluidTankBlock(p,type,accepts),BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().sound(SoundType.METAL));
        ITEMS.register(id,()->new net.createkombinat.item.PlantTankItem(block.get(),new net.minecraft.world.item.Item.Properties()));return block;
    }
    private static Supplier<BlockEntityType<PlantFluidTankBlockEntity>> tankEntity(String id,DeferredBlock<PlantFluidTankBlock> block) {
        return TYPES.register(id,()->BlockEntityType.Builder.of(PlantFluidTankBlockEntity::new,block.get()).build(null));
    }
    public static void register(IEventBus bus) {
        BLOCKS.register(bus);ITEMS.register(bus);TYPES.register(bus);
        bus.addListener((net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent event) -> {
            event.modify(com.simibubi.create.AllBlockEntityTypes.SPOUT.get(), IRON_SPOUT.get());
            event.modify(com.simibubi.create.AllBlockEntityTypes.ITEM_DRAIN.get(), IRON_ITEM_DRAIN.get());
        });
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event)->event.registerBlock(
            net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,net.createkombinat.transport.NozzleIntake::port,com.simibubi.create.AllBlocks.NOZZLE.get()));
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event)->event.enqueueWork(()-> {
            com.simibubi.create.content.decoration.encasing.EncasingRegistry.addVariant(STAINLESS_PIPE.get(),STAINLESS_ENCASED_PIPE.get());
            for (var pump:MATERIAL_PUMPS)
                com.simibubi.create.api.stress.BlockStressValues.IMPACTS.register(pump.get(),()->
                    com.simibubi.create.api.stress.BlockStressValues.getImpact(com.simibubi.create.AllBlocks.MECHANICAL_PUMP.get()));
        }));
    }
}
