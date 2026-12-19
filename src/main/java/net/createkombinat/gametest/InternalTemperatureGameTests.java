package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.thermal.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** Acceptance checks of docs/internal-temperature.md that need no machine: the heat balance of a tank and the burner heating. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class InternalTemperatureGameTests {
    private static final double WARM=366.9,AMBIENT=298.15,HOT_STEAM=435.65;
    private static FluidStack water(int amount,double kelvin) { return FluidState.with(new FluidStack(Fluids.WATER,amount),kelvin,FluidState.ATMOSPHERIC_PA); }
    private static double energy(FluidStack stack) { return stack.isEmpty() ? 0 : HeatContent.capacity(stack)*FluidState.kelvin(stack); }

    @GameTest(template = "test_empty")
    public static void fillingAndDrainingNeverMakesOrLosesHeat(GameTestHelper h) {
        var tank=new ThermalFluidTank(8000,ignored->{});
        double in=0,out=0;
        for(int round=0;round<20;round++) {
            var hot=water(500,WARM);var cold=water(500,AMBIENT);
            in+=energy(hot)+energy(cold);
            tank.fill(hot,EXECUTE);tank.fill(cold,EXECUTE);
            var drained=tank.drain(700,EXECUTE);
            out+=energy(drained);
            h.assertTrue(Math.abs(FluidState.kelvin(tank.getFluid())-tank.kelvin())<.05,"The stack keeps its real temperature");
        }
        double kept=HeatContent.capacity(tank.getFluid())*tank.kelvin()+tank.heat().residual();
        h.assertTrue(Math.abs(in-out-kept)<1,"Heat in equals heat out plus what the tank holds: "+(in-out-kept));
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void simulationAndSaveDoNotChangeTheTemperature(GameTestHelper h) {
        var tank=new ThermalFluidTank(8000,ignored->{});
        tank.fill(water(1000,WARM),EXECUTE);tank.fill(water(1000,AMBIENT),EXECUTE);tank.drain(300,EXECUTE);
        double kelvin=tank.kelvin(),residual=tank.heat().residual();int amount=tank.getFluidAmount();
        tank.fill(water(500,WARM),SIMULATE);tank.drain(500,SIMULATE);
        h.assertTrue(tank.kelvin()==kelvin && tank.heat().residual()==residual && tank.getFluidAmount()==amount,"Simulating changes nothing");
        var saved=tank.writeToNBT(h.getLevel().registryAccess(),new CompoundTag());
        var restored=new ThermalFluidTank(8000,ignored->{});
        restored.readFromNBT(h.getLevel().registryAccess(),saved);
        h.assertTrue(restored.kelvin()==kelvin,"The real temperature survives a reload");
        var old=new CompoundTag();old.put("Fluid",saved.get("Fluid"));
        var fresh=new ThermalFluidTank(8000,ignored->{});fresh.readFromNBT(h.getLevel().registryAccess(),old);
        h.assertTrue(Math.abs(fresh.kelvin()-FluidState.kelvin(fresh.getFluid()))<.01,"A tank saved without a temperature starts at its stack's temperature");
        h.succeed();
    }

    private static int passesToWarm(int amount) {
        var fluids=java.util.List.of(water(amount,AMBIENT));
        var heater=new TankHeating();
        int passes=0;
        while(FluidState.kelvin(fluids.get(0))<AMBIENT+.5 && passes<1000) { heater.tick(fluids,1e5);passes++; }
        return passes;
    }

    @GameTest(template = "test_empty")
    public static void warmingTimeFollowsHeatCapacity(GameTestHelper h) {
        int one=passesToWarm(1000),two=passesToWarm(2000);
        h.assertTrue(one>0 && Math.abs(two-2*one)<=1,"Twice the water takes twice as long: "+one+" and "+two);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aBoilingTankHoldsItsBoilingPointUntilTheLatentHeatIsIn(GameTestHelper h) {
        // Room for the steam of a litre of water: a mB of water boils to the generic ratio of mB of steam.
        var tank=new ThermalFluidTank(100_000,ignored->{});
        tank.fill(water(1000,AMBIENT),EXECUTE);
        var fluids=java.util.List.of(tank.getFluid());
        var heater=new TankHeating();
        boolean held=false,boiled=false;
        for(int pass=0;pass<1500 && !boiled;pass++) {
            heater.tick(fluids,TankHeating.LIT_WATTS,tank::capacityFor,java.util.List.of(tank.heat()));
            boiled=FluidState.gas(tank.getFluid());
            if(!boiled && Math.abs(tank.kelvin()-373.15)<.01)held=true;
        }
        h.assertTrue(held && boiled && tank.getFluidAmount()==1000*Steam.ratio(),"The water waits at 100 C and then turns to steam");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void exchangerOutletsFollowTheHeatBalance(GameTestHelper h) {
        var hot=water(1000,WARM);var cold=water(1000,AMBIENT);
        double hotK=WARM,coldK=AMBIENT,capacity=HeatContent.capacity(hot),delta=hotK-coldK;
        double parallel=capacity/2*delta, counter=ThermalEquipment.COUNTERFLOW_EFFICIENCY*capacity*delta;
        var a=HeatContent.shift(hot,hotK,-parallel);var b=HeatContent.shift(cold,coldK,parallel);
        h.assertTrue(Math.abs(a.kelvin()-(hotK+coldK)/2)<.01 && Math.abs(b.kelvin()-(hotK+coldK)/2)<.01,"Parallel flow ends at the mean temperature");
        a=HeatContent.shift(hot,hotK,-counter);b=HeatContent.shift(cold,coldK,counter);
        h.assertTrue(Math.abs(a.kelvin()-(hotK-.9*delta))<.01 && Math.abs(b.kelvin()-(coldK+.9*delta))<.01 && b.kelvin()>a.kelvin(),"Counterflow moves 0.9 of the difference and crosses over");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aRadiatorPassCondensesSteam(GameTestHelper h) {
        var steam=water(1000,HOT_STEAM);
        h.assertTrue(FluidState.gas(steam),"Water at 435.65 K and one atmosphere is steam");
        double kelvin=HOT_STEAM;
        double needed=(kelvin-WARM)*HeatContent.capacity(steam)+HeatContent.latent(steam);
        var out=HeatContent.shift(steam,kelvin,-needed,FluidState.AMBIENT_K);
        h.assertTrue(!out.gas() && out.kelvin()<=373.16,"The heat down to 366.9 K plus the latent heat turns steam to water");
        var partial=HeatContent.shift(steam,kelvin,-needed/2,FluidState.AMBIENT_K);
        h.assertTrue(partial.gas()==(partial.quality()>=.5) && partial.quality()>0 && partial.quality()<1,"Half the heat leaves the stream part way through condensing");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void drainingABoilingTankKeepsItsBoilingPointAndGasShare(GameTestHelper h) {
        var tank=new ThermalFluidTank(8000,ignored->{});
        tank.fill(water(1000,AMBIENT),EXECUTE);
        var heater=new TankHeating();
        for(int pass=0;pass<300;pass++)heater.tick(java.util.List.of(tank.getFluid()),TankHeating.LIT_WATTS,tank::capacityFor,java.util.List.of(tank.heat()));
        double quality=tank.heat().quality(tank.getFluid());
        h.assertTrue(quality>0 && quality<1 && !FluidState.gas(tank.getFluid()),"Three hundred passes leave the water part way through boiling");
        tank.drain(400,EXECUTE);
        h.assertTrue(tank.getFluidAmount()==600 && Math.abs(tank.kelvin()-373.15)<.01 && Math.abs(tank.heat().quality(tank.getFluid())-quality)<1e-9,"A part-way boiling tank keeps its temperature and gas share when some leaves");
        var other=new ThermalFluidTank(8000,ignored->{});
        int moved=tank.transferTo(other,300);
        h.assertTrue(moved==300 && Math.abs(other.kelvin()-373.15)<.01 && Math.abs(other.heat().quality(other.getFluid())-quality)<1e-9,"A transfer between tanks carries the temperature and gas share");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aSolutionHeatedAloneBoilsItsWaterOffAndStopsAtDoubleStrength(GameTestHelper h) {
        var solution=new FluidStack(net.createkombinat.registry.CEMetals.ZIRCONIUM_SULFATE_SOLUTION.get(),1000);
        h.assertTrue(Concentration.applies(solution),"A solution in water boils its water off");
        var heater=new TankHeating();
        var fluids=java.util.List.of(solution);
        int steam=0;
        for(int pass=0;pass<400;pass++){heater.tick(fluids,TankHeating.SUPERHEATED_WATTS);steam+=heater.takeSteam();}
        h.assertTrue(steam>0 && steam%Steam.ratio()==0 && solution.getAmount()==1000-steam/Steam.ratio(),"Every ratio of mB of steam is a mB less solution");
        h.assertTrue(Concentration.permille(solution)>=1980 && solution.getAmount()<=505,"The solution ends at about twice its strength in half the volume");
        var room=new TankHeating();var again=new FluidStack(net.createkombinat.registry.CEMetals.COPPER_SULFATE_SOLUTION.get(),1000);
        room.steamRoom(0);for(int pass=0;pass<50;pass++)room.tick(java.util.List.of(again),TankHeating.SUPERHEATED_WATTS);
        h.assertTrue(again.getAmount()==1000,"With no room for steam nothing boils off");
        var solute=Concentration.permille(solution)*solution.getAmount();
        var mixed=FluidThermal.mix(solution,new FluidStack(solution.getFluid(),500),500);
        h.assertTrue(Math.abs(Concentration.permille(mixed)*mixed.getAmount()-(solute+500*1000))<=1500 && Concentration.permille(mixed)<Concentration.MAXIMUM,"Pouring plain solution into a strong one dilutes it and keeps the solute");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void boilingWaterInAVesselGivesOffSteamAMilliBucketAtATime(GameTestHelper h) {
        var tank=new ThermalFluidTank(8000,ignored->{});
        tank.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),EXECUTE);
        var heater=new TankHeating();heater.boilWater(true);
        int steam=0,biggest=0;
        for(int tick=0;tick<60000 && tank.getFluidAmount()>0;tick++) {
            heater.tick(java.util.List.of(tank.getFluid()),TankHeating.LIT_WATTS,tank::capacityFor,java.util.List.of(tank.heat()),1);
            int made=heater.takeSteam();steam+=made;biggest=Math.max(biggest,made);
        }
        h.assertTrue(tank.getFluidAmount()==0 && steam==1000*Steam.ratio(),"All the water leaves as steam, a mB of water for the ratio of mB of steam");
        h.assertTrue(biggest<=((int)Math.ceil(TankHeating.LIT_WATTS/20/Concentration.JOULES_PER_MB)+1)*Steam.ratio(),"No tick gives off more steam than the heat of that tick can boil");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void waterWarmedFromColdBoilsOffWithoutAFirstLump(GameTestHelper h) {
        // The vessel's own schedule: a pass every INTERVAL ticks, and every tick once the heater says the water is boiling or about to.
        var tank=new ThermalFluidTank(16000,ignored->{});
        tank.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,400),EXECUTE);
        var heater=new TankHeating();heater.boilWater(true);
        int steam=0,biggest=0,last=0;
        for(int tick=1;tick<=6000;tick++) {
            if(!heater.boiling() && tick%TankHeating.INTERVAL!=0)continue;
            heater.tick(java.util.List.of(tank.getFluid()),TankHeating.LIT_WATTS,tank::capacityFor,java.util.List.of(tank.heat()),tick-last);
            last=tick;
            int made=heater.takeSteam();steam+=made;biggest=Math.max(biggest,made);
        }
        int steady=(int)Math.ceil(TankHeating.LIT_WATTS/20/Concentration.JOULES_PER_MB);
        h.assertTrue(steam>0 && steam%Steam.ratio()==0 && tank.getFluidAmount()+steam/Steam.ratio()==400,"The water boils, a mB of water for the ratio of mB of steam");
        h.assertTrue(biggest<=(steady+1)*Steam.ratio(),"No pass gives off more steam than one tick of the burner can boil, even the one that reaches 100 C: "+biggest+" vs "+steady);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void theFractionOfSteamStillOwedSurvivesASaveAndLoad(GameTestHelper h) {
        var lookup=h.getLevel().registryAccess();
        var water=new FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000);
        var heater=new TankHeating();heater.boilWater(true);
        // Bring it to the boil, then turn the burner down so a tick makes a small fraction of a mB and the rest waits in the carry.
        for(int tick=0;tick<6000 && !(heater.boiling() && water.getAmount()<1000);tick++)heater.tick(java.util.List.of(water),TankHeating.LIT_WATTS,ignored->Integer.MAX_VALUE,java.util.List.of(),1);
        for(int tick=0;tick<100;tick++) {
            heater.tick(java.util.List.of(water),TankHeating.LIT_WATTS*0.15,ignored->Integer.MAX_VALUE,java.util.List.of(),1);
            heater.takeSteam();
        }
        var saved=new net.minecraft.nbt.CompoundTag();heater.write(saved,lookup);
        var restored=new TankHeating();restored.boilWater(true);restored.read(saved,lookup);
        var copy=water.copy();
        int original=0,reloaded=0;
        for(int tick=0;tick<400;tick++) {
            heater.tick(java.util.List.of(water),TankHeating.LIT_WATTS*0.15,ignored->Integer.MAX_VALUE,java.util.List.of(),1);
            restored.tick(java.util.List.of(copy),TankHeating.LIT_WATTS*0.15,ignored->Integer.MAX_VALUE,java.util.List.of(),1);
            original+=heater.takeSteam();reloaded+=restored.takeSteam();
        }
        h.assertTrue(original>0 && original==reloaded && water.getAmount()==copy.getAmount(),"A heater loaded from its save makes the same steam as the one that was saved: "+original+" vs "+reloaded);
        h.succeed();
    }
}
