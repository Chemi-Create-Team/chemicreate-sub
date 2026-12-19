package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.chemistry.ContinuousReaction;
import net.createkombinat.chemistry.ReactionThermochemistry;
import net.createkombinat.registry.CEItems;
import net.createkombinat.thermal.FluidForm;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Rate (Arrhenius) and extent (chemical equilibrium) of the fixed-batch recipes follow temperature and pressure (docs/reaction-kinetics.md). */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class ReactionThermochemistryGameTests {
    private static final double C=273.15;

    @GameTest(template="test_fractionation")
    public static void rateDoublesPerTenKelvinNearAmbientForFiftyKilojoules(GameTestHelper h){
        double factor=ContinuousReaction.arrheniusFactor(50000,293.15+10,293.15);
        h.assertTrue(factor>1.8 && factor<2.2,"Ea 50 kJ/mol: +10 K gives about twice the rate: "+factor);
        var ammonia=ReactionThermochemistry.of("synthesize_ammonia");
        h.assertTrue(ammonia.rateFactor(ammonia.referenceKelvin())==1 && ammonia.rateFactor(ammonia.referenceKelvin()-50)<.5 && ammonia.rateFactor(ammonia.referenceKelvin()+20)>1,
            "A recipe runs at its own time at its reference temperature, slower colder and faster hotter");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void ammoniaEquilibriumRisesWithPressureAndFallsWithTemperature(GameTestHelper h){
        var nh3=ReactionThermochemistry.of("synthesize_ammonia");
        double k=nh3.equilibriumConstant(450+C);
        h.assertTrue(k>3.5e-5 && k<6e-5,"Kp(450 C) of N2 + 3 H2 -> 2 NH3 is about 4.5e-5 bar^-2: "+k);
        double low=nh3.equilibriumExtent(450+C,20),high=nh3.equilibriumExtent(450+C,200);
        h.assertTrue(low<.12 && high>.3 && high>3*low,"More pressure, more ammonia at 450 C: 20 bar "+low+", 200 bar "+high);
        double cool=nh3.equilibriumExtent(400+C,200),hot=nh3.equilibriumExtent(500+C,200);
        h.assertTrue(cool>high && high>hot,"The exothermic equilibrium falls with temperature: "+cool+", "+high+", "+hot);
        h.assertTrue(nh3.equilibriumExtent(1000+C,200)<.05 && nh3.deltaGasMoles()==-2,"Far too hot almost nothing is made: "+nh3.equilibriumExtent(1000+C,200));
        h.assertTrue(nh3.conversion(450+C,200)==1 && nh3.conversion(450+C,20)<.7 && nh3.conversion(500+C,20)<nh3.conversion(400+C,20),"One pass makes its 20 % at 200 bar and less at 20 bar");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void otherEquilibriaFollowLeChatelier(GameTestHelper h){
        var shift=ReactionThermochemistry.of("water_gas_shift");
        h.assertTrue(Math.abs(shift.equilibriumExtent(420+C,1.5)-shift.equilibriumExtent(420+C,200))<1e-9 && shift.deltaGasMoles()==0 && shift.equilibriumExtent(500+C,20)<shift.equilibriumExtent(300+C,20),
            "The shift does not depend on pressure and favours the cold");
        var methanol=ReactionThermochemistry.of("synthesize_methanol");
        h.assertTrue(methanol.equilibriumExtent(300+C,100)>3*methanol.equilibriumExtent(300+C,20) && methanol.equilibriumExtent(250+C,100)>methanol.equilibriumExtent(350+C,100),"Methanol wants pressure and cold");
        var sulfur=ReactionThermochemistry.of("oxidize_sulfur_dioxide");
        h.assertTrue(sulfur.equilibriumExtent(450+C,1.5)>.95 && sulfur.equilibriumExtent(700+C,1.5)<sulfur.equilibriumExtent(450+C,1.5),"SO2 -> SO3 is nearly complete at 450 C and falls when hotter");
        var nitric=ReactionThermochemistry.of("oxidize_nitric_oxide");
        h.assertTrue(nitric.conversion(293.15,1)==1 && nitric.equilibriumExtent(700+C,1.01)<.2,"NO oxidises completely at ambient and decomposes when hot");
        var burning=ReactionThermochemistry.of("oxidize_carbon_monoxide");
        h.assertTrue(!burning.reversible() && burning.conversion(293.15,1)==1 && burning.conversion(1200,200)==1 && burning.rateFactor(burning.referenceKelvin()+10)>1.3,"Irreversible CO oxidation completes and only speeds up");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void towerSynthesisYieldsLessAtLowPressureAndConservesMass(GameTestHelper h){
        double[] share=new double[2];
        int[] sizes={30000,250000};
        for(int run=0;run<2;run++){
            var owner=ReactionTowerGameTests.tower(h.getLevel(),h.absolutePos(new BlockPos(5+run*8,3,5)),3,new ItemStack(CEItems.IRON_CATALYST.get()));
            ReactionTowerGameTests.heat(owner);
            var port=ReactionTowerGameTests.port(owner);
            h.assertTrue(port.fill(ReactionTowerGameTests.synthesisFeed(sizes[run]),EXECUTE)==sizes[run],"The feed fits");
            owner.process(100);
            int left=owner.tank(0).getAmount()+owner.tank(1).getAmount(),made=owner.tank(2).getAmount(),used=sizes[run]-left;
            h.assertTrue(Math.abs(made*2L-used)<=4,"Mass is conserved exactly: "+used+" mB taken, "+made+" made");
            share[run]=owner.conversion();
            h.assertTrue(share[run]>0 && owner.bedKelvin()>650 && owner.bedBar()>1,"The beds report their conditions: "+owner.bedKelvin()+" K "+owner.bedBar()+" bar");
            if(run==0)h.assertTrue(share[0]<.9 && used>0 && used<sizes[0],"Low pressure converts only part of the batch: "+share[0]+" "+used);
        }
        h.assertTrue(share[1]>share[0] && share[1]>.99,"A well-filled loop converts its whole batch where a thin one does not: "+share[0]+" -> "+share[1]);
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void hotterBedsConvertLessOfAnExothermicEquilibrium(GameTestHelper h){
        double[] share=new double[2];
        var levels=new BlazeBurnerBlock.HeatLevel[] {BlazeBurnerBlock.HeatLevel.KINDLED,BlazeBurnerBlock.HeatLevel.SEETHING};
        for(int run=0;run<2;run++){
            var owner=ReactionTowerGameTests.tower(h.getLevel(),h.absolutePos(new BlockPos(5+run*8,3,5)),3,new ItemStack(CEItems.IRON_CATALYST.get()));
            owner.getLevel().setBlockAndUpdate(owner.getBlockPos().offset(-1,-1,-1),AllBlocks.BLAZE_BURNER.get().defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL,levels[run]));
            ReactionTowerGameTests.port(owner).fill(ReactionTowerGameTests.synthesisFeed(60000),EXECUTE);
            owner.process(5);
            share[run]=owner.conversion();
        }
        h.assertTrue(share[0]>share[1],"Kindled beds convert more of the batch than seething ones at the same pressure: "+share[0]+" vs "+share[1]);
        h.succeed();
    }
}
