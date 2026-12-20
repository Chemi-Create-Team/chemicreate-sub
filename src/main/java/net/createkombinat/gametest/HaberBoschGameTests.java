package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.mixture.MixtureHelper;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class HaberBoschGameTests {
    public static AmmoniaSeparatorBlockEntity separator(ServerLevel level,BlockPos at){level.setBlock(at,CETransport.AMMONIA_SEPARATOR.get().defaultBlockState(),3);level.setBlock(at.above(),CETransport.AMMONIA_SEPARATOR.get().defaultBlockState(),3);var be=(AmmoniaSeparatorBlockEntity)level.getBlockEntity(at);ConnectivityHandler.formMulti(be);return (AmmoniaSeparatorBlockEntity)be.getControllerBE();}
    private static IFluidHandler port(ServerLevel level,BlockPos at,Direction side){var port=level.getCapability(Capabilities.FluidHandler.BLOCK,at,side);if(port==null)throw new AssertionError("Missing separator port at "+at+" "+side);return port;}
    /** A chilled, pressurised ammonia loop gas as one mixture: ammonia, nitrogen and hydrogen 1 : 2 : 6 at 8 bar and 230 K. */
    public static FluidStack coldLoop(int amount){return loop(amount,230);}
    public static FluidStack loop(int amount,double kelvin){
        var contents=new net.createkombinat.mixture.MixtureContents(java.util.Map.of(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.AMMONIA_GAS.get()),amount/9,
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.NITROGEN_GAS.get()),amount*2/9,net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get()),amount-amount/9-amount*2/9));
        return FluidState.with(MixtureHelper.createStack(contents,false),kelvin,8e5);
    }
    /** mB of ammonia vapour that make one mB of liquid ammonia. */
    public static int ammoniaRatio(){return net.createkombinat.thermal.PhaseChange.ofVapour(new FluidStack(CEFluids.AMMONIA_GAS.get(),1)).ratio();}
    @GameTest(template="test_empty")
    public static void theCatalystPileCanBeMadeInAHeatedMixer(GameTestHelper h){h.assertTrue(h.getLevel().getRecipeManager().byKey(CreateKombinat.location("mixing/triiron_tetroxide_pile")).isPresent(),"The existing heated mixer produces the iron catalyst");h.succeed();}
    @GameTest(template="test_fractionation")
    public static void cooledGasRetainsItsStateWhenTheDrumRemovesAmmonia(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(4,2,4));
        var drum=separator(h.getLevel(),at);
        var hot=FluidForm.HOT_AMMONIA.stack(1000);
        for(var gas:java.util.List.of(CEFluids.NITROGEN_GAS.get(),CEFluids.HYDROGEN_GAS.get()))
            hot=MixtureHelper.merge(hot,FluidState.with(new FluidStack(gas,2000),573.15,8e5),true);
        var cold=FluidState.with(hot,230,13e5);
        h.assertTrue(port(h.getLevel(),at.above(),Direction.NORTH).fill(cold,EXECUTE)==5000,"Chilled gas enters the drum");
        drum.process(.25);
        var recycle=port(h.getLevel(),at.above(),Direction.UP).drain(5000,EXECUTE);
        h.assertTrue(recycle.getAmount()==4000 && Math.abs(FluidState.kelvin(recycle)-230)<.01
            && Math.abs(FluidState.pascal(recycle)-13e5)<1,"Recycle keeps the cooled state, not the original hot component data");
        var binary=MixtureHelper.merge(FluidForm.HOT_AMMONIA.stack(1000),
            FluidState.with(new FluidStack(CEFluids.HYDROGEN_GAS.get(),2000),573.15,8e5),true);
        h.assertTrue(port(h.getLevel(),at.above(),Direction.NORTH).fill(FluidState.with(binary,230,13e5),EXECUTE)==3000,"Binary gas enters the drum");
        drum.process(.25);
        var pure=port(h.getLevel(),at.above(),Direction.UP).drain(3000,EXECUTE);
        h.assertTrue(pure.is(CEFluids.HYDROGEN_GAS.get()) && pure.getAmount()==2000 && Math.abs(FluidState.kelvin(pure)-230)<.01
            && Math.abs(FluidState.pascal(pure)-13e5)<1,"A single remaining gas also retains the drum state");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void aChilledLoopGasCondensesItsAmmoniaWithoutASimulationMutation(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(4,2,4));var be=separator(h.getLevel(),at);var inlet=port(h.getLevel(),at.above(),Direction.NORTH);var before=be.saveWithoutMetadata(h.getLevel().registryAccess());var feed=coldLoop(9000);
        h.assertTrue(inlet.fill(feed,SIMULATE)==9000 && before.equals(be.saveWithoutMetadata(h.getLevel().registryAccess())),"A separator simulation has no pressure or inventory side effects");
        h.assertTrue(!be.condenses(loop(9000,573.15)) && be.condenses(feed),"Hot gas does not condense, a chilled loop does");
        inlet.fill(feed,EXECUTE);for(int i=0;i<2;i++)be.process(.25);
        var liquid=port(h.getLevel(),at,Direction.DOWN).drain(100000,EXECUTE);var recycle=port(h.getLevel(),at.above(),Direction.UP).drain(100000,EXECUTE);
        int ratio=ammoniaRatio();
        h.assertTrue(FluidForm.LIQUID_AMMONIA.matches(liquid) && liquid.getAmount()==1000/ratio && recycle.getAmount()==9000-liquid.getAmount()*ratio-be.held().getAmount() && be.feed().isEmpty(),"1000 mB of ammonia vapour in 9000 mB of loop gas makes the whole millibuckets of liquid ammonia it can and leaves the rest as gas: "+liquid.getAmount()+" "+recycle.getAmount());
        h.assertTrue(Math.abs(FluidState.kelvin(recycle)-230)<.01
            && Math.abs(FluidState.pascal(recycle)-8e5)<1,"Recycle gas retains the drum inlet temperature and pressure");
        var gas=MixtureHelper.extractContents(recycle).amounts();
        h.assertTrue(gas.get(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.NITROGEN_GAS.get()))==2000 && gas.get(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get()))==6000,"The nitrogen and hydrogen leave the gas outlet untouched: "+gas);
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void aSavedSeparatorKeepsItsProductsAndCannotDuplicateThem(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(4,2,4));var be=separator(h.getLevel(),at);port(h.getLevel(),at.above(),Direction.NORTH).fill(coldLoop(9000),EXECUTE);be.process(.25);
        int liquid=be.liquid().getAmount(),recycle=be.recycle().getAmount();
        var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());be.loadWithComponents(saved,h.getLevel().registryAccess());for(int i=0;i<6;i++)be.process(.25);
        h.assertTrue(be.feed().isEmpty() && liquid>0 && be.liquid().getAmount()==liquid && be.recycle().getAmount()==recycle,"The products survive a reload once");for(int i=0;i<20;i++)be.process(.25);h.assertTrue(be.liquid().getAmount()==liquid && be.recycle().getAmount()==recycle,"An empty inlet cannot create products");h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void resizingAndReloadRetireOldPortsWithoutMovingOrCreatingStock(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(4,2,4));var be=separator(h.getLevel(),at);var oldIn=port(h.getLevel(),at.above(),Direction.NORTH);var oldOut=port(h.getLevel(),at.above(),Direction.UP);
        oldIn.fill(coldLoop(9000),EXECUTE);
        h.getLevel().setBlock(at.above(2),CETransport.AMMONIA_SEPARATOR.get().defaultBlockState(),3);ConnectivityHandler.formMulti(be);
        h.assertTrue(be.isController() && be.getHeight()==3 && be.feed().getAmount()==9000,"Growing upward keeps the original stock owner");
        h.assertTrue(oldIn.fill(coldLoop(9000),EXECUTE)==0 && oldOut.drain(1,EXECUTE).isEmpty(),"Geometry changes retire held capability objects");
        var newIn=port(h.getLevel(),at.above(2),Direction.NORTH);var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());be.loadWithComponents(saved,h.getLevel().registryAccess());
        h.assertTrue(newIn.fill(coldLoop(9000),SIMULATE)==0,"Reload retires the previous lease");
        for(int i=0;i<2;i++)be.process(.25);
        h.assertTrue(be.feed().isEmpty() && be.liquid().getAmount()==1000/ammoniaRatio() && be.recycle().getAmount()==9000-be.liquid().getAmount()*ammoniaRatio()-be.held().getAmount(),"The retained parcel is converted once");h.succeed();
    }
}
