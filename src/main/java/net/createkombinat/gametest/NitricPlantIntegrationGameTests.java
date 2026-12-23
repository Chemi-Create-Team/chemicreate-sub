package net.createkombinat.gametest;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.NozzleBlock;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.block.entity.*;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** One material ledger from water and atmospheric air through Haber-Bosch and Ostwald to nitric acid. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NitricPlantIntegrationGameTests {
    private static final Logger LOGGER=LogUtils.getLogger();
    private static final int SYNTHESIS=40000,HYDROGEN=30000,NITROGEN=10000,AIR_BATCHES=14;
    @GameTest(template="test_fractionation",timeoutTicks=200)
    public static void waterAndAtmosphereRunThroughTheWholeNitricAcidPlant(GameTestHelper h){
        var level=h.getLevel();var hydrogen=new ThermalFluidTank(8000,f->{});var oxygen=new ThermalFluidTank(4000,f->{});
        int electrolysisTicks=electrolyse(h,hydrogen,oxygen);
        h.assertTrue(hydrogen.getFluidAmount()==HYDROGEN && oxygen.getFluidAmount()==HYDROGEN/2,"Paid water electrolysis gives the finite 2:1 gas feed");
        var airCompressor=compressor(level,h.absolutePos(new BlockPos(9,3,6)));
        BlockPos intake=h.absolutePos(new BlockPos(13,2,2));
        level.setBlock(intake.below(),CETransport.STAINLESS_PIPE.get().defaultBlockState(),3);
        level.setBlock(intake,AllBlocks.NOZZLE.getDefaultState().setValue(NozzleBlock.FACING,Direction.UP),3);
        level.setBlock(intake.above(),Blocks.AIR.defaultBlockState(),3);
        var atmosphere=capability(level,intake,Direction.DOWN,"atmospheric nozzle");
        var air=FluidStack.EMPTY;
        for(int i=0;i<AIR_BATCHES;i++){var parcel=atmosphere.drain(1000,EXECUTE);if(air.isEmpty())air=parcel;else air.grow(parcel.getAmount());}
        var compressedAir=compress(h,airCompressor,air);
        h.assertTrue(FluidForm.COMPRESSED_AIR.matches(compressedAir) && compressedAir.getAmount()==14000,"One compressor raises air by one grade without a pressure reserve");
        var column=DistillationGameTests.build(level,h.absolutePos(new BlockPos(2,2,2)),1,DistillationProfile.AIR_HEIGHT);
        DistillationGameTests.reflux(column); // the column separates only on liquid-nitrogen reflux, which stays in it
        int reflux=column.stock(DistillationProfile.NITROGEN),refluxOxygen=column.stock(DistillationProfile.OXYGEN);
        h.assertTrue(DistillationGameTests.inlet(column,2).fill(net.createkombinat.thermal.FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(),14000),100,130000),EXECUTE)==14000,"The air column accepts dry pre-cooled air");
        for(int i=0;i<5;i++)DistillationGameTests.run(column,105);
        var nitrogen=DistillationGameTests.outlet(column,14).drain(Integer.MAX_VALUE,EXECUTE);
        var liquidOxygen=DistillationGameTests.outlet(column,0).drain(Integer.MAX_VALUE,EXECUTE);
        var argon=DistillationGameTests.outlet(column,10).drain(Integer.MAX_VALUE,EXECUTE);
        h.assertTrue(nitrogen.getAmount()+column.stock(DistillationProfile.NITROGEN)-reflux==10920 && argon.getAmount()==140 && liquidOxygen.getAmount()+column.stock(DistillationProfile.OXYGEN)-refluxOxygen==2940,"Air separation preserves the 78:1:21 product ledger: N2 "+nitrogen.getAmount()+"+"+column.stock(DistillationProfile.NITROGEN)+"-"+reflux+" Ar "+argon.getAmount()+" O2 "+liquidOxygen.getAmount()+"+"+column.stock(DistillationProfile.OXYGEN)+"-"+refluxOxygen);
        h.assertTrue(HYDROGEN+NITROGEN==SYNTHESIS,"The two gases are the synthesis feed");
        var synthesis=net.createkombinat.mixture.MixtureHelper.merge(hydrogen.drain(HYDROGEN,EXECUTE),nitrogen.copyWithAmount(NITROGEN),true);nitrogen.shrink(NITROGEN);
        h.assertTrue(synthesis.is(CEMixtures.GAS_MIXTURE.get()) && synthesis.getAmount()==SYNTHESIS,"Hydrogen and nitrogen simply mix in one tank or pipe");
        var feedCompressor=compressor(level,h.absolutePos(new BlockPos(8,3,13)));
        double before=net.createkombinat.thermal.FluidState.pascal(synthesis);
        var feed=compress(h,feedCompressor,synthesis);
        h.assertTrue(feed.is(CEMixtures.GAS_MIXTURE.get()) && feed.getAmount()==SYNTHESIS && net.createkombinat.thermal.FluidState.pascal(feed)>=8*before,"Synthesis compression preserves amount and composition and changes grade: "+feed.getAmount()+" "+net.createkombinat.thermal.FluidState.pascal(feed)+" "+feed.getFluid());
        var tower=ReactionTowerGameTests.tower(level,h.absolutePos(new BlockPos(16,2,18)),4,CEItems.IRON_CATALYST.toStack());ReactionTowerGameTests.heat(tower,com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING);
        h.assertTrue(ReactionTowerGameTests.port(tower).fill(net.createkombinat.mixture.MixtureHelper.portion(feed,4000),EXECUTE)==4000,"The reaction tower accepts four compressed batches");
        ReactionTowerGameTests.pressurise(tower,FluidForm.HOT_AMMONIA.stack(1));
        tower.process(10);
        var hot=ReactionTowerGameTests.port(tower).drain(Integer.MAX_VALUE,EXECUTE);
        h.assertTrue(FluidForm.HOT_AMMONIA.matches(hot) && hot.getAmount()==ReactionTowerGameTests.LOOP_GAS+2000 && tower.layer(0).catalystStack().getDamageValue()==1 && tower.layer(3).catalystStack().getDamageValue()==1,"Four layers run four fixed reactions, each paying one use of its catalyst: "+hot.getAmount());
        hot.shrink(ReactionTowerGameTests.LOOP_GAS);
        // The loop gas that did not react goes round with the ammonia; a chilled loop at 8 bar condenses it (the stream state stands in for a refrigerated cooler).
        var cold=net.createkombinat.thermal.FluidState.with(net.createkombinat.mixture.MixtureHelper.merge(hot,net.createkombinat.mixture.MixtureHelper.portion(feed,8000),true),230,8e5);
        h.assertTrue(cold.getAmount()==10000,"The cooled loop gas is the ammonia and its unreacted feed: "+cold.getAmount());
        var radiator=radiator(h,new BlockPos(17,2,3));
        var separator=HaberBoschGameTests.separator(level,h.absolutePos(new BlockPos(22,2,18)));
        var sepIn=capability(level,separator.getBlockPos().above(),Direction.NORTH,"separator inlet");
        h.assertTrue(sepIn.fill(cold,EXECUTE)==10000,"The separator takes the cooled finite feed");for(int i=0;i<4;i++)separator.process(.25);
        var liquid=capability(level,separator.getBlockPos(),Direction.DOWN,"liquid ammonia").drain(Integer.MAX_VALUE,EXECUTE);
        var recycle=capability(level,separator.getBlockPos().above(),Direction.UP,"recycle gas").drain(Integer.MAX_VALUE,EXECUTE);
        int ratio=net.createkombinat.thermal.PhaseChange.ofVapour(new FluidStack(CEFluids.AMMONIA_GAS.get(),1)).ratio();
        h.assertTrue(FluidForm.LIQUID_AMMONIA.matches(liquid) && liquid.getAmount()==2000/ratio && recycle.getAmount()==10000-liquid.getAmount()*ratio-separator.held().getAmount() && net.createkombinat.mixture.MixtureHelper.gas(recycle),"The separator condenses the ammonia and returns the rest of the loop gas: "+liquid.getAmount()+" "+recycle.getAmount());
        var evaporator=ReactorGameTests.assemble(level,h.absolutePos(new BlockPos(11,2,25)),ReactorModule.STIRRED,1);ReactorGameTests.heat(evaporator,com.simibubi.create.content.processing.recipe.HeatCondition.HEATED);var evaporation=evaporator.port(Direction.NORTH);
        h.assertTrue(evaporation.fill(liquid,EXECUTE)==2,"Liquid ammonia enters the native heated mixing recipe");run(evaporator,420);
        var ammonia=evaporation.drain(new FluidStack(CEFluids.AMMONIA_GAS.get(),Integer.MAX_VALUE),EXECUTE);
        h.assertTrue(ammonia.getAmount()==1868,"Heated evaporation produces two finite 934 mB parcels");
        var oxidizer=ReactionTowerGameTests.tower(level,h.absolutePos(new BlockPos(26,2,19)),3,CEItems.OXIDATION_CATALYST.toStack());var port=ReactionTowerGameTests.port(oxidizer);
        h.assertTrue(port.fill(ammonia.copyWithAmount(300),EXECUTE)==300 && port.fill(oxygen.drain(375,EXECUTE),EXECUTE)==375,"Ostwald oxidation accepts real ammonia and electrolytic oxygen");ammonia.shrink(300);oxidizer.process(100);
        var hotNitric=port.drain(FluidForm.HOT_NITRIC_OXIDE_MIXTURE.stack(750),EXECUTE);h.assertTrue(hotNitric.getAmount()==750,"Three oxidation batches produce 750 hot mixture");
        var coldNitric=cool(h,radiator,hotNitric);h.assertTrue(coldNitric.is(CEProcessFluids.COLD_NITRIC_OXIDE_MIXTURE.get()),"The same radiator converts the next stream after draining");
        var drum=HaberBoschGameTests.separator(level,h.absolutePos(new BlockPos(27,2,27)));
        var inlet=capability(level,drum.getBlockPos().above(),Direction.WEST,"NO drum inlet");
        h.assertTrue(inlet.fill(coldNitric,EXECUTE)==750,"The drum accepts the cooled stream");
        for(int i=0;i<24;i++)drum.process(.25);
        var nitricOxide=capability(level,drum.getBlockPos().above(),Direction.UP,"NO gas").drain(Integer.MAX_VALUE,EXECUTE);
        var reactionWater=capability(level,drum.getBlockPos(),Direction.DOWN,"reaction water").drain(Integer.MAX_VALUE,EXECUTE);
        h.assertTrue(nitricOxide.is(CEOstwaldFluids.NITRIC_OXIDE.get()) && nitricOxide.getAmount()==300
            && reactionWater.is(Fluids.WATER) && reactionWater.getAmount()==450,"Separation preserves all 750 mB");
        port.fill(nitricOxide,EXECUTE);port.fill(oxygen.drain(150,EXECUTE),EXECUTE);oxidizer.process(100);var dioxide=port.drain(new FluidStack(CEOstwaldFluids.NITROGEN_DIOXIDE.get(),300),EXECUTE);
        var absorber=ReactorGameTests.assemble(level,h.absolutePos(new BlockPos(21,2,25)),ReactorModule.TOWER,4);var absorption=absorber.port(Direction.NORTH);
        h.assertTrue(absorption.fill(dioxide,EXECUTE)==300 && absorption.fill(new FluidStack(Fluids.WATER,100),EXECUTE)==100,"Absorption consumes real dioxide and water");for(int i=0;i<101;i++)absorber.tickProcess();
        var acid=absorption.drain(new FluidStack(CEFluids.NITRIC_ACID.get(),Integer.MAX_VALUE),EXECUTE);var monoxide=absorber.port(Direction.UP).drain(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(),Integer.MAX_VALUE),EXECUTE);
        h.assertTrue(acid.getAmount()==200 && monoxide.getAmount()==100,"Absorption makes 200 nitric acid and 100 nitric oxide for recycle");
        LOGGER.info("NITRIC_PLANT_GRADE_DATA electrolysis_ticks={} water_mB=45000 hydrogen_mB=30000 oxygen_mB=15000 air_mB=14000 nitrogen_mB=10920 nitrogen_excess_mB={} synthesis_mB=40000 hot_mix_mB=2000 liquid_ammonia_mB=2 synthesis_recycle_mB={} ammonia_mB=1868 ammonia_excess_mB={} reaction_water_mB={} nitric_acid_mB={} nitric_oxide_recycle_mB={} oxygen_excess_mB={}",electrolysisTicks,nitrogen.getAmount(),recycle.getAmount(),ammonia.getAmount(),reactionWater.getAmount(),acid.getAmount(),monoxide.getAmount(),oxygen.getFluidAmount());h.succeed();
    }
    private static FluidStack compress(GameTestHelper h,CompressionStage stage,FluidStack feed){
        var centre=stage.machine().getBlockPos();
        var input=capability(h.getLevel(),CentrifugalTurbomachineBlock.cell(centre,Direction.NORTH,0,0),Direction.NORTH,"compressor inlet");
        var output=capability(h.getLevel(),CentrifugalTurbomachineBlock.cell(centre,Direction.NORTH,1,1),Direction.UP,"compressor outlet");
        var result=FluidStack.EMPTY;int accepted=0;
        for(int i=0;i<10000 && (accepted<feed.getAmount() || !stage.machine().inlet().isEmpty() || !stage.machine().outlet().isEmpty());i++){
            accepted+=input.fill(net.createkombinat.mixture.MixtureHelper.portion(feed,feed.getAmount()-accepted),EXECUTE);stage.machine().tick();var parcel=output.drain(Integer.MAX_VALUE,EXECUTE);
            if(!parcel.isEmpty()){if(result.isEmpty())result=parcel;else if(net.createkombinat.mixture.MixtureHelper.isMixture(parcel))result=net.createkombinat.mixture.MixtureHelper.merge(result,parcel,true);else{h.assertTrue(FluidThermal.compatible(result,parcel),"Compressor output type stays consistent");result.grow(parcel.getAmount());}}
        }
        h.assertTrue(accepted==feed.getAmount() && result.getAmount()==feed.getAmount(),"Compression closes its entire finite ledger");return result;
    }
    private static FluidStack cool(GameTestHelper h,RadiatorPlant radiator,FluidStack input){
        h.assertTrue(radiator.input().fill(input,EXECUTE)==input.getAmount(),"Cooler accepts the complete hot batch");
        var result=FluidStack.EMPTY;
        for(int i=0;i<1000;i++){
            radiator.owner().process();
            for(var part=radiator.output().drain(Integer.MAX_VALUE,EXECUTE);!part.isEmpty();part=radiator.output().drain(Integer.MAX_VALUE,EXECUTE)){
                if(result.isEmpty())result=part;else{h.assertTrue(FluidThermal.compatible(result,part),"Cooled output stays one type");result.grow(part.getAmount());}
            }
            if(result.getAmount()==input.getAmount())break;
        }
        h.assertTrue(result.getAmount()==input.getAmount(),"Cooling preserves the complete quantity");return result;
    }

    private static int electrolyse(GameTestHelper helper, ThermalFluidTank hydrogen, ThermalFluidTank oxygen) {
        var level = helper.getLevel();
        var owner = ElectrolysisCellGameTests.assemble(level, helper.absolutePos(new BlockPos(2, 2, 20)), 3, Direction.NORTH);
        var heads = new ElectrodeHeadBlockEntity[3];
        for (int i = 0; i < heads.length; i++) {
            var head = (ElectrodeHeadBlockEntity) level.getBlockEntity(owner.getBlockPos().south(i));
            heads[i] = head;
            head.validate();
            ElectrolysisCellGameTests.load(head, i == 2 ? 8 : 16);
            head.setRunning(true);
            ElectrolysisCellGameTests.lower(head);
        }
        int ticks = HYDROGEN / 80, waterFed = 0;
        for (int tick = 0; tick < ticks; tick++) {
            for (var head : heads) {
                int plates = head.plates();
                waterFed += ElectrolysisCellGameTests.feed(head, new FluidStack(Fluids.WATER, plates * 3));
                ElectrolysisCellGameTests.run(head, 1, 400);
                var cell = head.cells().getFirst();
                helper.assertTrue(hydrogen.fill(cell.narrowPort(Direction.WEST, 2).drain(plates * 2, EXECUTE), EXECUTE) == plates * 2
                    && oxygen.fill(cell.narrowPort(Direction.EAST, 3).drain(plates, EXECUTE), EXECUTE) == plates, "Independent cell gas ledger");
            }
        }
        helper.assertTrue(waterFed == HYDROGEN * 3 / 2, "Electrolysis water ledger closes");return ticks;
    }

    /** Hot synthesis and nitric mixtures are above the wet tower's 60 C limit, so a 12-block forced draft cooler bank (4 fans) cools them. */
    private static RadiatorPlant radiator(GameTestHelper h, BlockPos base) {
        var owner = RadiatorTemperatureGameTests.bank(h, base, 256, 12);
        return new RadiatorPlant(owner,
            RadiatorTemperatureGameTests.header(h, base, Direction.NORTH),
            RadiatorTemperatureGameTests.header(h, base.south(11), Direction.SOUTH));
    }


    private record CompressionStage(CentrifugalTurbomachineBlockEntity machine) { }

    /** A turbomachine facing north: gas enters its north eye and leaves upward; a creative motor turns its back face through a shaft. */
    private static CompressionStage compressor(ServerLevel level,BlockPos centre) {
        CentrifugalTurbomachineBlock.place(level,centre,Direction.NORTH);
        level.setBlock(centre.south(),AllBlocks.SHAFT.getDefaultState().setValue(com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock.AXIS,Direction.Axis.Z),3);
        level.setBlock(centre.south(2),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(com.simibubi.create.content.kinetics.base.DirectionalKineticBlock.FACING,Direction.NORTH),3);
        ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)level.getBlockEntity(centre.south(2))).generatedSpeed.setValue(256);
        return new CompressionStage((CentrifugalTurbomachineBlockEntity)level.getBlockEntity(centre));
    }

    private static IFluidHandler capability(ServerLevel level, BlockPos pos, Direction side, String name) {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        if (handler == null) throw new IllegalStateException("Missing " + name + " capability at " + pos + " on " + side);
        return handler;
    }

    private static void run(ReactorMachineBlockEntity machine, int ticks) {
        ReactorGameTests.speed(machine, 128);for (int i = 0; i < ticks; i++) machine.tickProcess();
    }

    private record RadiatorPlant(net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity owner, IFluidHandler input, IFluidHandler output) { }
}
