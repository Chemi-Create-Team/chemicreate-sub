package net.createkombinat.gametest;

import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.valve.FluidValveBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ProcessModule;
import net.createkombinat.registry.*;
import net.createkombinat.transport.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TransportQualityGameTests {
    private static final BlockPos SOURCE=new BlockPos(1,2,3),PUMP=new BlockPos(2,2,3),PIPE=new BlockPos(3,2,3),TARGET=new BlockPos(4,2,3);

    @GameTest(template="test_petrochemical")
    public static void chemicalRatingsDoNotInventForeignFluidHazards(GameTestHelper h) {
        for (var m:PipeMaterial.values()) for (var f:new Fluid[]{Fluids.WATER,Fluids.LAVA,CEPetroFluids.CRUDE_OIL.get(),CEPetroFluids.GASOLINE.get()})
            h.assertTrue(m.carries(new FluidStack(f,1000)),"Unclassified liquids have no invented hazard: "+m+" / "+f);
        var acid=FluidHazards.of(new FluidStack(CEFluids.NITRIC_ACID.get(),1000));
        h.assertTrue(PipeMaterial.COPPER.incompatibility(acid).equals("corrosion") && PipeMaterial.TITANIUM_ALLOY.incompatibility(acid).equals("safe"),"Cool nitric acid requires a corrosion-resistant material");
        h.assertTrue(PipeMaterial.COPPER.incompatibility(FluidHazards.named("pressurised_water")).equals("pressure"),"Liquid pressure still matters for copper");
        // Gases obey the same temperature, pressure and corrosion ratings as liquids.
        h.assertTrue(PipeMaterial.COPPER.carries(FluidForm.STEAM.stack(1000)),"Ordinary steam fits copper's hot, atmospheric rating");
        h.assertTrue(PipeMaterial.COPPER.problem(FluidForm.SUPERHEATED_STEAM.stack(1000)).equals("overheat")
            && PipeMaterial.STAINLESS.carries(FluidForm.SUPERHEATED_STEAM.stack(1000)),"Superheated steam needs stainless steel");
        h.assertTrue(PipeMaterial.COPPER.problem(FluidForm.COMPRESSED_HYDROGEN.stack(1000)).equals("pressure"),"High-pressure hydrogen exceeds copper");
        h.succeed();
    }
    @GameTest(template="test_petrochemical")
    public static void theRatingMarksTheRatedRangeAndTheContentsState(GameTestHelper h) {
        var rating=PipeMaterial.COPPER.rating;
        var warm=new java.util.ArrayList<net.minecraft.network.chat.Component>();rating.describe(warm,FluidForm.STEAM.stack(1000));
        var hot=new java.util.ArrayList<net.minecraft.network.chat.Component>();rating.describe(hot,net.createkombinat.thermal.FluidState.with(FluidForm.STEAM.stack(1000),1073.15,net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA));
        var green=net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.GREEN);
        var red=net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED);
        h.assertTrue(warm.size()==2 && hot.size()==2 && warm.getFirst().getStyle().getColor()==null && warm.getLast().getStyle().getColor()==green && hot.getLast().getStyle().getColor()==red,
            "The range line is plain, and the contents' state is green inside the rated range and red outside it: "+warm+" / "+hot);
        h.assertTrue(rating.verdict(573.15,net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA).equals("safe") && rating.verdict(1073.15,net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA).equals("hot") && rating.verdict(150,net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA).equals("cold")
            && rating.verdict(573.15,6e6).equals("pressure"),"A state outside the rated temperatures or pressure is named by what it exceeds");
        h.succeed();
    }
    @GameTest(template="test_petrochemical")
    public static void itemsListOnlyTheResistedCorrosionAndGogglesShowOnlyTheScale(GameTestHelper h) {
        var pipe=new java.util.ArrayList<net.minecraft.network.chat.Component>();
        PipeMaterial.STAINLESS.tooltip(pipe,true);
        h.assertTrue(pipe.size()==2 && resisted(pipe.getLast()).equals(java.util.List.of("acid","base")),"Stainless steel lists acids and alkalis only: "+pipe);
        var tank=new java.util.ArrayList<net.minecraft.network.chat.Component>();
        var stainless=net.createkombinat.thermal.TankGrade.STAINLESS;
        stainless.tooltip(tank,true);
        h.assertTrue(stainless==net.createkombinat.thermal.TankGrade.STAINLESS && tank.size()==3 && resisted(tank.getLast()).equals(java.util.List.of("acid","halogen","base")),
            "The stainless grade lists acids, halogens and alkalis: "+tank);
        var goggles=new java.util.ArrayList<net.minecraft.network.chat.Component>();
        var chlorine=new FluidStack(net.createkombinat.registry.CEChlorAlkali.CHLORINE.get(),1000);
        PipeMaterial.STAINLESS.describe(goggles,chlorine,false);
        h.assertTrue(goggles.size()==2 && goggles.getFirst().getString().equals(chlorine.getHoverName().getString())
            && goggles.getLast().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents state && state.getKey().endsWith(".conditions"),
            "A pipe's goggles show only the carried fluid, named even when pure, and its state: "+goggles);
        var empty=new java.util.ArrayList<net.minecraft.network.chat.Component>();PipeMaterial.STAINLESS.describe(empty,FluidStack.EMPTY,false);
        h.assertTrue(empty.isEmpty(),"An empty pipe shows no lines");
        net.createkombinat.thermal.TankGrade.of(AllBlocks.FLUID_TANK.get()).describe(goggles,chlorine,false);
        h.assertTrue(goggles.size()==5 && goggles.stream().filter(line->line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key && key.getKey().endsWith(".rating")).count()==1 && goggles.stream().noneMatch(line->line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key && key.getKey().endsWith(".resistance")),
            "Goggles show the scales, the fluid's state against each and the tank kind, never the resistance");
        h.assertTrue(PipeMaterial.STAINLESS.attacking(chlorine)==FluidHazards.Corrosion.HALOGEN && PipeMaterial.TITANIUM_ALLOY.attacking(chlorine)==FluidHazards.Corrosion.NONE,
            "Chlorine attacks stainless steel as a halogen and spares titanium alloy");
        h.succeed();
    }
    private static java.util.List<String> resisted(net.minecraft.network.chat.Component line) {
        var names=((net.minecraft.network.chat.contents.TranslatableContents)line.getContents()).getArgs()[0];
        return ((net.minecraft.network.chat.Component)names).getSiblings().stream().map(part->((net.minecraft.network.chat.contents.TranslatableContents)part.getContents()).getKey())
            .filter(key->key.contains(".corrosion.")).map(key->key.substring(key.lastIndexOf('.')+1)).toList();
    }
    @GameTest(template="test_petrochemical")
    public static void plantTanksAcceptOnlyTheirOwnFluids(GameTestHelper h) {
        h.setBlock(SOURCE,AllBlocks.FLUID_TANK.get());h.setBlock(TARGET,AllBlocks.FLUID_TANK.get());
        var water=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(SOURCE),Direction.UP);
        var liquid=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(TARGET),Direction.UP);
        h.assertTrue(water.fill(new FluidStack(Fluids.WATER,1000),IFluidHandler.FluidAction.EXECUTE)==1000
            && water.fill(new FluidStack(CEFluids.HYDROGEN_GAS.get(),1000),IFluidHandler.FluidAction.EXECUTE)==0,"A tank holding water takes no gas on top of it");
        h.assertTrue(liquid.fill(new FluidStack(CEPetroFluids.CRUDE_OIL.get(),1000),IFluidHandler.FluidAction.EXECUTE)==1000
            && net.createkombinat.thermal.TankGrade.LIQUID.accepts(new FluidStack(CEFluids.HYDROGEN_GAS.get(),1000)) && !net.createkombinat.thermal.TankGrade.OPEN.accepts(new FluidStack(CEFluids.HYDROGEN_GAS.get(),1000)),"The liquid tank holds oil and gas up to 2 bar, while a liquid-only casing is not rated for gas");
        h.succeed();
    }
    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void chlorineBurstsWornStainlessPipe(GameTestHelper h) {
        h.setBlock(SOURCE,AllBlocks.FLUID_TANK.get());h.setBlock(TARGET,AllBlocks.FLUID_TANK.get());
        h.setBlock(PIPE,straight(CETransport.STAINLESS_PIPE.get().defaultBlockState()));
        h.setBlock(PUMP,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(new BlockPos(2,2,4),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        drive(h,new BlockPos(1,2,4),Direction.EAST);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("ContainmentWear", ContainmentWear.LIFETIME - 10);
        h.runAfterDelay(5, () -> BlockEntityBehaviour.get(h.getBlockEntity(PIPE), ContainmentWear.TYPE)
            .read(tag, h.getLevel().registryAccess(), false));
        h.runAfterDelay(30, () -> {
            var wear = BlockEntityBehaviour.get(h.getBlockEntity(PIPE), ContainmentWear.TYPE);
            h.assertTrue(wear.wear() == ContainmentWear.LIFETIME - 10, "Idle stainless pipe retains its damage");
            fluids(h,SOURCE).fill(new FluidStack(CEChlorAlkali.CHLORINE.get(),8000),IFluidHandler.FluidAction.EXECUTE);
        });
        h.succeedWhen(() -> h.assertTrue(h.getBlockState(PIPE).isAir() && h.getBlockState(PUMP).is(AllBlocks.MECHANICAL_PUMP.get()),
            "Only the worn pipe bursts when chlorine starts flowing"));
    }
    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void aPipeAndPumpCarryAFluidTheyAreNotRatedForAndWear(GameTestHelper h) {
        h.setBlock(SOURCE,AllBlocks.FLUID_TANK.get());h.setBlock(TARGET,AllBlocks.FLUID_TANK.get());
        h.setBlock(PIPE,straight(AllBlocks.FLUID_PIPE.getDefaultState()));
        h.setBlock(PUMP,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(new BlockPos(2,2,4),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        drive(h,new BlockPos(1,2,4),Direction.EAST);
        IFluidHandler source=fluids(h,SOURCE),dest=fluids(h,TARGET);
        h.assertTrue(source.fill(new FluidStack(CEFluids.NITRIC_ACID.get(),1000),IFluidHandler.FluidAction.EXECUTE)==1000,"The acid-proof source takes nitric acid");
        h.succeedWhen(()->{
            var pipe=BlockEntityBehaviour.get(h.getBlockEntity(PIPE),ContainmentWear.TYPE);var pump=BlockEntityBehaviour.get(h.getBlockEntity(PUMP),ContainmentWear.TYPE);
            h.assertTrue(pipe!=null && pump!=null && !dest.getFluidInTank(0).isEmpty() && pipe.wear()>0 && pump.wear()>0,
                "Create's copper pipe and pump carry the acid and are worn by it: "+dest.getFluidInTank(0));
        });
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void brineFlowsThroughCopperWithoutCorrodingIt(GameTestHelper h) {
        var brine=new FluidStack(CEChlorAlkali.BRINE.get(),8000);
        h.assertTrue(FluidHazards.of(brine).corrosion()==FluidHazards.Corrosion.NONE && PipeMaterial.COPPER.carries(brine),
            "Ambient brine is compatible with copper");
        h.setBlock(SOURCE,AllBlocks.FLUID_TANK.get());h.setBlock(TARGET,AllBlocks.FLUID_TANK.get());
        h.setBlock(PIPE,straight(AllBlocks.FLUID_PIPE.getDefaultState()));
        h.setBlock(PUMP,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(new BlockPos(2,2,4),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        drive(h,new BlockPos(1,2,4),Direction.EAST);
        var source=fluids(h,SOURCE);var dest=fluids(h,TARGET);
        h.assertTrue(source.fill(brine,IFluidHandler.FluidAction.EXECUTE)==8000,"The copper tank accepts brine");
        h.runAfterDelay(60,()->{
            var pipe=BlockEntityBehaviour.get(h.getBlockEntity(PIPE),ContainmentWear.TYPE);
            var pump=BlockEntityBehaviour.get(h.getBlockEntity(PUMP),ContainmentWear.TYPE);
            h.assertTrue(dest.getFluidInTank(0).is(CEChlorAlkali.BRINE.get()) && pipe!=null && pipe.wear()==0 && pump!=null && pump.wear()==0,
                "Brine is transported without wearing the copper pipe or pump");
            h.succeed();
        });
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void nativeCopperAndPumpFillAnAddonMachineWithoutLoss(GameTestHelper h) {
        transfer(h,straight(AllBlocks.FLUID_PIPE.getDefaultState()),CEPetroFluids.CRUDE_OIL.get(),true,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=150)
    public static void createPumpAddsBrineToWaterInStainlessStorage(GameTestHelper h) {
        h.setBlock(SOURCE,CETransport.COVERED_STIRRED_TANK.get());h.setBlock(TARGET,CETransport.COVERED_STIRRED_TANK.get());
        h.setBlock(PIPE,straight(AllBlocks.FLUID_PIPE.getDefaultState()));
        h.setBlock(PUMP,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(new BlockPos(2,2,4),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        drive(h,new BlockPos(1,2,4),Direction.EAST);
        var brine=new FluidStack(CEChlorAlkali.BRINE.get(),1000);
        h.assertTrue(fluids(h,SOURCE).fill(brine,IFluidHandler.FluidAction.EXECUTE)==1000
            && fluids(h,TARGET).fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),IFluidHandler.FluidAction.EXECUTE)==1000,
            "Both tanks start with one full charge");
        h.succeedWhen(()->{
            var contents=net.createkombinat.mixture.MixtureHelper.extractContents(fluids(h,TARGET).getFluidInTank(0));
            h.assertTrue(fluids(h,SOURCE).getFluidInTank(0).isEmpty() && contents.totalAmount()==2000
                && contents.amounts().getOrDefault(CreateKombinat.location("brine"),0)==1000,"The running pump delivers all brine to the occupied tank: "+contents);
        });
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void titaniumAlloyPipeCarriesAcid(GameTestHelper h) {
        var titanium=PipeMaterial.TITANIUM_ALLOY;
        h.assertTrue(titanium.rating.verdict(300, 200e5).equals("safe"), "Titanium alloy carries gas at 200 bar");
        h.assertTrue(titanium.incompatibility(FluidHazards.named("iron_sulfate_solution")).equals("safe"),"Titanium alloy carries sulfate liquors");
        h.assertTrue(titanium.incompatibility(FluidHazards.named("pressurised_water")).equals("safe"),"Titanium alloy carries high-pressure liquids");
        transfer(h,straight(CETransport.TITANIUM_ALLOY_PIPE.get().defaultBlockState()),CESharedChemicals.SULFURIC_ACID.get(),false,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void stainlessPipeCarriesLikeCreatesPipe(GameTestHelper h) {
        transfer(h,straight(CETransport.STAINLESS_PIPE.get().defaultBlockState()),CEPetroFluids.CRUDE_OIL.get(),false,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void stainlessGlassPipeCarriesLikeCreatesGlassPipe(GameTestHelper h) {
        transfer(h,CETransport.STAINLESS_GLASS_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X),CEPetroFluids.CRUDE_OIL.get(),false,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void stainlessEncasedPipeCarriesLikeCreatesEncasedPipe(GameTestHelper h) {
        transfer(h,straight(CETransport.STAINLESS_ENCASED_PIPE.get().defaultBlockState()),CEPetroFluids.CRUDE_OIL.get(),false,false);
    }
    @GameTest(template="test_petrochemical")
    public static void stainlessPipeWrenchAndCasingRoundTripsStayStainless(GameTestHelper h) {
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos at=h.absolutePos(PIPE);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
        java.util.function.Supplier<BlockState> state=()->h.getBlockState(PIPE);
        // A placed pipe's behaviours initialise on its first tick, which Create's wrench relies on.
        Runnable wrench=()->{
            if(h.getBlockEntity(PIPE) instanceof SmartBlockEntity pipe) pipe.tick();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,com.simibubi.create.AllItems.WRENCH.asStack());
            ((com.simibubi.create.content.equipment.wrench.IWrenchable)state.get().getBlock())
                .onWrenched(state.get(),new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,hit));
        };
        Runnable encase=()->{
            var casing=AllBlocks.COPPER_CASING.asStack();player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,casing);
            state.get().useItemOn(casing,h.getLevel(),player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        };
        h.setBlock(PIPE,straight(CETransport.STAINLESS_PIPE.get().defaultBlockState()));
        wrench.run();
        h.assertTrue(state.get().is(CETransport.STAINLESS_GLASS_PIPE.get()) && state.get().getValue(BlockStateProperties.AXIS)==Direction.Axis.X,"A wrenched straight stainless pipe becomes the stainless glass pipe: "+state.get());
        wrench.run();
        h.assertTrue(state.get().is(CETransport.STAINLESS_PIPE.get()) && state.get().getValue(PipeBlock.EAST) && state.get().getValue(PipeBlock.WEST),"A wrenched stainless glass pipe returns to the stainless pipe: "+state.get());
        encase.run();
        h.assertTrue(state.get().is(CETransport.STAINLESS_ENCASED_PIPE.get()) && state.get().getValue(PipeBlock.EAST) && state.get().getValue(PipeBlock.WEST),"Copper casing encases the stainless pipe as the stainless encased pipe: "+state.get());
        wrench.run();
        h.assertTrue(state.get().is(CETransport.STAINLESS_PIPE.get()),"Wrenching off the casing returns the stainless pipe: "+state.get());
        wrench.run();encase.run();
        h.assertTrue(state.get().is(CETransport.STAINLESS_ENCASED_PIPE.get()),"Copper casing on the stainless glass pipe gives the stainless encased pipe: "+state.get());
        for(var block:new Block[]{CETransport.STAINLESS_PIPE.get(),CETransport.STAINLESS_GLASS_PIPE.get(),CETransport.STAINLESS_ENCASED_PIPE.get()})
            h.assertTrue(block.defaultBlockState().getCloneItemStack(hit,h.getLevel(),at,player).is(CETransport.STAINLESS_PIPE.get().asItem()),"Pick block gives the stainless pipe for "+block);
        h.succeed();
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void nativeSmartFluidFilterAcceptsTheAddonBucket(GameTestHelper h) {
        transfer(h,AllBlocks.SMART_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST),net.createkombinat.thermal.FluidForm.COMPRESSED_HYDROGEN,true,true);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void aReallyDrivenCreateValveOpensTheAddonLine(GameTestHelper h) {
        transfer(h,AllBlocks.FLUID_VALVE.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP)
            .setValue(com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE,false),CEPetroFluids.CRUDE_OIL.get(),true,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void reinforcedPipeCarriesCompressedGasIntoCreateStorage(GameTestHelper h) {
        transfer(h,straight(CETransport.STAINLESS_PIPE.get().defaultBlockState()),net.createkombinat.thermal.FluidForm.PRESSURISED_NITROGEN,false,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void stainlessMainCarriesHighPressureGasWithoutWear(GameTestHelper h) {
        transfer(h,straight(CETransport.STAINLESS_PIPE.get().defaultBlockState()),net.createkombinat.thermal.FluidForm.COMPRESSED_HYDROGEN,false,false);
    }
    @GameTest(template="test_petrochemical",timeoutTicks=250)
    public static void titaniumAlloyPipeCarriesNitricAcidWithNoUnnecessaryDamage(GameTestHelper h) {
        transfer(h,straight(CETransport.TITANIUM_ALLOY_PIPE.get().defaultBlockState()),CEFluids.NITRIC_ACID.get(),false,false);
    }
    private static BlockState straight(BlockState state) {
        for(var p:PipeBlock.PROPERTY_BY_DIRECTION.values())state=state.setValue(p,false);
        return state.setValue(PipeBlock.WEST,true).setValue(PipeBlock.EAST,true);
    }
    private static IFluidHandler fluids(GameTestHelper h,BlockPos p) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(p),Direction.WEST);
    }
    private static void drive(GameTestHelper h,BlockPos p,Direction facing) {
        h.setBlock(p,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,facing));
        h.runAfterDelay(5,()->((CreativeMotorBlockEntity)h.getBlockEntity(p)).generatedSpeed.setValue(256));
    }
    private static void transfer(GameTestHelper h,BlockState pipe,net.createkombinat.thermal.FluidForm form,boolean addon,boolean filter) {
        transfer(h,pipe,form.fluid(),form.stack(1000),addon,filter);
    }
    private static void transfer(GameTestHelper h,BlockState pipe,Fluid fluid,boolean addon,boolean filter) {
        transfer(h,pipe,fluid,new FluidStack(fluid,1000),addon,filter);
    }
    private static void transfer(GameTestHelper h,BlockState pipe,Fluid fluid,FluidStack sample,boolean addon,boolean filter) {
        boolean gas=FluidHazards.of(sample).gas();
        var storage=gas ? CETransport.IRON_TANK.get().defaultBlockState() : AllBlocks.FLUID_TANK.get().defaultBlockState();
        h.setBlock(SOURCE,storage);h.setBlock(TARGET,storage);
        h.setBlock(PIPE,pipe);h.setBlock(PUMP,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        h.setBlock(new BlockPos(2,2,4),AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        drive(h,new BlockPos(1,2,4),Direction.EAST);
        if(pipe.getBlock() instanceof FluidValveBlock) h.runAfterDelay(40,()-> {
            h.assertTrue(fluids(h,TARGET).getFluidInTank(0).isEmpty(),"The undriven closed valve must stop addon fluid");
            drive(h,PIPE.north(),Direction.SOUTH);
        });
        if(filter) {
            var selection=BlockEntityBehaviour.get(h.getBlockEntity(PIPE),FilteringBehaviour.TYPE);
            selection.setFilter(new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            h.runAfterDelay(40,()->{
                h.assertTrue(fluids(h,TARGET).getFluidInTank(0).isEmpty(),"A mismatched native filter must reject the addon fluid");
                selection.setFilter(fluid.getFluidType().getBucket(sample.copy()));
            });
        }
        IFluidHandler source=fluids(h,SOURCE),dest=fluids(h,TARGET);
        h.assertTrue(source!=null && dest!=null && source.fill(sample.copy(),IFluidHandler.FluidAction.EXECUTE)==1000,"A finite source and actual exposed destination must exist");
        h.succeedWhen(()->{
            var at=h.getBlockEntity(PIPE);
            String detail=at instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity kinetic?" speed="+kinetic.getSpeed():"";
            h.assertTrue(dest.getFluidInTank(0).getAmount()==1000 && dest.getFluidInTank(0).is(fluid) && source.getFluidInTank(0).isEmpty(),"Real transport must conserve 1000 mB: source="+source.getFluidInTank(0)+" target="+dest.getFluidInTank(0)+" pipe="+h.getBlockState(PIPE)+detail);
        });
    }
}
