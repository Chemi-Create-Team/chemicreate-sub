package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class FluidGradeGameTests {
    @GameTest(template="test_petrochemical")
    public static void allStatesSurviveStorageAndHeating(GameTestHelper h) {
        var heater=new TankHeating();
        var lookup=h.getLevel().registryAccess();
        var fluid=new FluidStack(net.createkombinat.registry.CEPetroFluids.HEAVY_OIL.get(),300);
        double lastKelvin=0,lastPascal=Double.MAX_VALUE;
        for(int step=0;step<=16;step++) {
            double kelvin=4+(1073.15-4)*step/16,pascal=1e4*Math.pow(3e4,(16-step)/16d);
            var sample=FluidState.with(fluid,kelvin,pascal);
            var restored=FluidStack.parseOptional(lookup,(net.minecraft.nbt.CompoundTag)sample.save(lookup));
            h.assertTrue(FluidStack.matches(sample,restored) && Math.abs(FluidState.kelvin(restored)-kelvin)<.01
                && Math.abs(FluidState.pascal(restored)-pascal)<1+pascal*1e-6,"All states survive save/reload");
            h.assertTrue(FluidState.kelvin(sample)>lastKelvin && FluidState.pascal(sample)<lastPascal,"Distinct states stay distinct");
            lastKelvin=FluidState.kelvin(sample);lastPascal=FluidState.pascal(sample);
            h.assertTrue(heater.tick(java.util.List.of(sample),0)==TankHeating.NOTHING && Math.abs(FluidState.kelvin(sample)-kelvin)<.01,"Without a burner nothing warms");
            double before=FluidState.kelvin(sample);
            for(int pass=0;pass<4;pass++)heater.tick(java.util.List.of(sample),TankHeating.LIT_WATTS);
            h.assertTrue(FluidState.kelvin(sample)>=before-1e-6 && FluidState.kelvin(sample)<=FluidState.MAX_K,"Heating only raises the temperature and stops at the ceiling");
        }
        var rating=new Rating(0,773.15,2e5);
        h.assertTrue(rating.verdict(698.15,1e4).equals("safe") && rating.verdict(823.15,1e4).equals("hot")
            && rating.verdict(298.15,1e4).equals("safe") && rating.verdict(298.15,300e5).equals("pressure"),"Pipe ratings judge the exact temperature and pressure");
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void mixingAveragesStatesAndPreservesPhaseQuantities(GameTestHelper h){
        var a=FluidState.with(new FluidStack(Fluids.WATER,300),298.15,1e5);
        var b=FluidState.with(new FluidStack(Fluids.WATER,1000),435.65,8e5);
        var result=FluidThermal.mix(a,b,500);
        h.assertTrue(result.getAmount()==800 && a.getAmount()==300 && b.getAmount()==1000 && Math.abs(FluidState.kelvin(result)-FluidState.average(298.15,300,435.65,500))<.5
            && Math.abs(FluidState.pascal(result)-FluidState.average(1e5,300,8e5,500))<2e3,"Mixing weights both states by the accepted quantities");
        var liquid=FluidForm.LIQUID_NITROGEN.stack(1000);
        var gas=new FluidStack(net.createkombinat.registry.CEFluids.NITROGEN_GAS.get(),PhaseChange.ratio(liquid)+1);
        var tank=new ThermalFluidTank(2000,ignored->{});
        tank.fill(liquid,EXECUTE);
        var veryColdGas=FluidState.with(gas,113.6,1e5);
        int amount=tank.fill(veryColdGas,EXECUTE);
        h.assertTrue(amount==PhaseChange.ratio(liquid) && tank.getFluidAmount()==1001 && !FluidState.gas(tank.getFluid()),
            "When a cold liquid absorbs gas, indivisible gas units stay in the input");
        h.succeed();
    }

    @GameTest(template="test_petrochemical")
    public static void legacyStacksAndMixturesMigrateTheirData(GameTestHelper h) {
        var lookup=h.getLevel().registryAccess();
        var encoded=new net.minecraft.nbt.CompoundTag();
        encoded.putString("id",CreateKombinat.location("steam").toString());
        encoded.putInt("amount",1001);
        h.assertTrue(FluidStack.parseOptional(lookup,encoded).isEmpty(),"The retired steam id is gone: steam is water carrying temperature and pressure");
        encoded.putString("id","minecraft:water");
        var oldGrade=new net.minecraft.nbt.CompoundTag();
        oldGrade.putInt(CreateKombinat.location("heat_grade").toString(),3);
        encoded.put("components",oldGrade);
        var graded=FluidStack.parseOptional(lookup,encoded);
        h.assertTrue(Math.abs(FluidState.kelvin(graded)-573.15)<.01 && !graded.has(net.createkombinat.registry.CEThermal.HEAT_GRADE.get()),
            "The old heat-grade component is replaced by its kelvin value");
        var oldBucket=new net.minecraft.nbt.CompoundTag();
        oldBucket.putString("id",CreateKombinat.location("liquid_nitrogen_bucket").toString());
        oldBucket.putInt("count",1);
        h.assertTrue(net.minecraft.world.item.ItemStack.parseOptional(lookup,oldBucket).isEmpty(),"The retired liquid nitrogen bucket id is gone");
        var carrier=new FluidStack(net.createkombinat.registry.CEMixtures.GAS_MIXTURE.get(),1200);
        carrier.set(net.createkombinat.registry.CEMixtures.MIXTURE_CONTENTS.get(),new net.createkombinat.mixture.MixtureContents(java.util.Map.of(
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("water"),1000,CreateKombinat.location("hydrogen_gas"),200)));
        var mixture=FluidStack.parseOptional(lookup,(net.minecraft.nbt.CompoundTag)carrier.save(lookup));
        var parts=net.createkombinat.mixture.MixtureHelper.extractContents(mixture);
        h.assertTrue(parts.amounts().getOrDefault(net.minecraft.resources.ResourceLocation.withDefaultNamespace("water"),0)==1000
            && parts.amounts().getOrDefault(CreateKombinat.location("hydrogen_gas"),0)==200,"Mixture ledger preserves both canonical materials and their quantities");
        var cooled=FluidState.with(mixture,FluidState.MIN_K,1e5);
        h.assertTrue(FluidState.gas(cooled) && FluidState.kelvin(cooled)<=FluidState.MIN_K+.01,"A gaseous mixture does not selectively condense");
        for(int step=0;step<=16;step++) {
            var source=FluidState.with(new FluidStack(net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get(),1000),298.15,1e4*Math.pow(3e4,step/16d));
            double pascal=FluidState.pascal(source);
            var up=Compression.convert(source,true);
            var down=Compression.convert(source,false);
            h.assertTrue(Math.abs(FluidState.pascal(up)-FluidState.clampPascal(pascal*8))<1+pascal*1e-5 && Math.abs(FluidState.pascal(down)-FluidState.clampPascal(pascal/8))<1+pascal*1e-5
                && up.getAmount()==1000 && down.getAmount()==1000 && Math.abs(FluidState.kelvin(up)-298.15)<.01,"Gas pressure changes by a fixed factor of eight with conserved amount");
        }
        h.succeed();
    }
    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void tankContentsKeepTheirStateAcrossWeatherDaytimeAndSaveReload(GameTestHelper h){
        var at=new BlockPos(2,2,2);h.setBlock(at,AllBlocks.FLUID_TANK.get());var tank=(FluidTankBlockEntity)h.getBlockEntity(at);tank.getTankInventory().fill(FluidForm.WARM_WATER.stack(1700),EXECUTE);
        var saved=tank.saveWithoutMetadata(h.getLevel().registryAccess());long oldTime=h.getLevel().getDayTime();h.getLevel().setDayTime(18000);
        h.runAfterDelay(45,()-> {h.getLevel().setDayTime(oldTime);tank.loadWithComponents(saved,h.getLevel().registryAccess());var fluid=tank.getTankInventory().getFluid();h.assertTrue(FluidForm.WARM_WATER.matches(fluid) && fluid.getAmount()==1700 && Math.abs(FluidState.kelvin(fluid)-FluidForm.WARM_WATER.kelvin())<.01 && Math.abs(FluidState.pascal(fluid)/FluidForm.WARM_WATER.pascal()-1)<1e-5,"No ambient cooling or regenerated energy occurs in storage");h.succeed();});
    }
}
