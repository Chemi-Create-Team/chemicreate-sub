package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.fluids.tank.CreativeFluidTankBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class TankGradeGameTests {
    private static final BlockPos AT=new BlockPos(3,2,3);
    private static FluidTankBlockEntity tank(GameTestHelper h,Block block) {
        h.setBlock(AT,Blocks.AIR);h.setBlock(AT,block);return (FluidTankBlockEntity)h.getBlockEntity(AT);
    }

    @GameTest(template="test_fractionation")
    public static void ironTankResistsTheSameChemicalsAsStainless(GameTestHelper h) {
        var be=tank(h,CETransport.IRON_TANK.get());
        var grade=TankGrade.of(be);
        h.assertTrue(grade.rating.equals(TankGrade.LIQUID.rating) && grade.gasPascal()==2e5,"Iron keeps the original pressure and temperature limits");
        for(var fluid:List.of(net.createkombinat.registry.CEMetals.DILUTE_SULFURIC_ACID.get(),
            net.createkombinat.registry.CEChlorAlkali.HYDROCHLORIC_ACID.get(),net.createkombinat.registry.CEChlorAlkali.CAUSTIC_SODA.get())) {
            var stack=new FluidStack(fluid,1000);
            h.assertTrue(grade.accepts(stack) && grade.attacking(stack)==TankGrade.STAINLESS.attacking(stack),"Stainless corrosion rating for "+stack);
        }
        h.runAfterDelay(2,()->{
            var wear=com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(be,net.createkombinat.transport.ContainmentWear.TYPE);
            h.assertTrue(be.getTankInventory().fill(new FluidStack(net.createkombinat.registry.CEMetals.DILUTE_SULFURIC_ACID.get(),1000),EXECUTE)==1000,"Iron stores electrolyte");
            for(int i=0;i<40;i++)wear.tick();
            h.assertTrue(net.createkombinat.transport.ContainmentWear.warning(be)==null,"No acid damage warning");
            h.succeed();
        });
    }

    @GameTest(template="test_fractionation")
    public static void everyStorageTankTakesAnUnratedFluidAndNamesTheHazard(GameTestHelper h) {
        for(var block:List.of(AllBlocks.FLUID_TANK.get(),CETransport.IRON_TANK.get(),CETransport.CRYOGENIC_TANK.get())) {
            var be=tank(h,block);var inventory=be.getTankInventory();
            var acid=new FluidStack(CEFluids.NITRIC_ACID.get(),1000);var hot=FluidState.with(FluidForm.HOT_NITRIC_OXIDE_MIXTURE.stack(1000),1073.15,1e5);
            h.assertTrue(TankGrade.of(be).accepts(acid)==(block==CETransport.IRON_TANK.get()) && inventory.fill(acid,EXECUTE)==1000,"Only the corrosion-resistant tank resists the acid among these tanks: "+block);
            inventory.setFluid(FluidStack.EMPTY);
            h.assertTrue(!TankGrade.of(be).accepts(hot) && inventory.fill(hot,EXECUTE)==1000,"A tank still takes a very hot gas, which wears it: "+block);
            inventory.setFluid(FluidStack.EMPTY);
        }
        h.assertTrue(TankGrade.STAINLESS.accepts(new FluidStack(CEFluids.NITRIC_ACID.get(),1000)),"Stainless accepts acid");
        h.assertTrue(!TankGrade.STAINLESS.accepts(new FluidStack(net.createkombinat.registry.CEChlorAlkali.CHLORINE.get(),1000)),"Stainless tanks are not rated for chlorine gas");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void waterAndSteamNeverBypassTheMaterialOrFluidFilter(GameTestHelper h) {
        var liquid=tank(h,AllBlocks.FLUID_TANK.get());var port=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(AT),Direction.UP);
        // Steam is dense (1 mB is 1 kg), so a rated tank holds little of it: 10 mB fill an 8 m3 tank to about 3 bar at 573 K.
        var steam=FluidForm.STEAM.stack(10);
        h.assertTrue(port.isFluidValid(0,steam) && port.fill(steam,EXECUTE)==10 && TankGrade.LIQUID.incompatibility(FluidState.with(steam,573.15,1e5)).equals("safe") && TankGrade.LIQUID.incompatibility(FluidState.with(steam,573.15,3e5)).equals("pressure"),"A liquid tank takes steam at its real port, rated for it up to 2 bar");
        var gas=tank(h,CETransport.IRON_TANK.get());
        h.assertTrue(gas.getTankInventory().fill(steam,EXECUTE)==10 && FluidForm.STEAM.matches(gas.getTankInventory().getFluid()),"Steam stays steam rather than becoming water in a liquid tank");
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void liquidStorageHoldsGasUpToTwoBar(GameTestHelper h) {
        var gas = new FluidStack(CEFluids.HYDROGEN_GAS.get(), 1000);
        for (var block : List.of(AllBlocks.FLUID_TANK.get(), CETransport.IRON_TANK.get())) {
            var be = tank(h, block);
            var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(AT), Direction.UP);
            h.assertTrue(port.fill(gas, SIMULATE) == 1000 && port.fill(gas, EXECUTE) == 1000 && TankGrade.of(be).incompatibility(FluidState.with(gas,293.15,2e5)).equals("safe")
                && TankGrade.of(be).incompatibility(FluidState.with(gas,293.15,2.5e5)).equals("pressure"),
                "Liquid storage takes gas through its real handler and holds it up to 2 bar: " + block);
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void gasHolderRefusesGasBelowZeroCelsius(GameTestHelper h) {
        var gas=new FluidStack(CEFluids.NITROGEN_GAS.get(),1000);
        h.assertTrue(TankGrade.HOLDER.incompatibility(FluidState.with(gas,200,1e5)).equals("cold") && !TankGrade.HOLDER.accepts(FluidState.with(gas,200,1e5)),"A water-sealed gas holder refuses nitrogen at 200 K");
        h.assertTrue(TankGrade.HOLDER.accepts(FluidState.with(gas,290,1e5)),"A gas holder accepts nitrogen at 290 K");h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void creativeTankSelectsGasFromABucketAndSuppliesItAfterReload(GameTestHelper h) {
        var be = (CreativeFluidTankBlockEntity) tank(h, AllBlocks.CREATIVE_FLUID_TANK.get());
        var level = h.getLevel();
        var at = h.absolutePos(AT);
        var gas = FluidForm.COMPRESSED_HYDROGEN.stack(1000);
        var port = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
        h.assertTrue(port != null && port.isFluidValid(0, gas), "The creative tank's actual fluid port validates gas");
        h.assertTrue(port.fill(gas, SIMULATE) == 1000 && port.fill(gas, EXECUTE) == 1000 && port.getFluidInTank(0).isEmpty(),
            "Pumped gas is accepted with Create's standard creative sink semantics");
        var player = h.makeMockPlayer(GameType.CREATIVE);
        var bucket = gas.getFluidType().getBucket(gas);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        var hit = new BlockHitResult(Vec3.atCenterOf(at).add(0, .5, 0), Direction.UP, at, false);
        level.getBlockState(at).useItemOn(bucket, level, player, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(FluidStack.isSameFluidSameComponents(be.getTankInventory().getFluid(), gas), "A real gas bucket sets the creative tank to its high-pressure gas");
        var saved = be.saveWithoutMetadata(level.registryAccess());
        be = (CreativeFluidTankBlockEntity) tank(h, AllBlocks.CREATIVE_FLUID_TANK.get());
        be.loadWithComponents(saved, level.registryAccess());
        port = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
        for (int i = 0; i < 10; i++) {
            var drained = port.drain(1000, EXECUTE);
            h.assertTrue(drained.getAmount() == 1000 && FluidStack.isSameFluidSameComponents(drained, gas), "Reload preserves an unlimited gas supply");
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void jeiBareMixtureSamplesAreRefusedWithoutBreakingFluidRecipes(GameTestHelper h) {
        var sample = new FluidStack(CEMixtures.CHEMICAL_MIXTURE.get(), 1000);
        for (var block : List.of(AllBlocks.FLUID_TANK.get(), AllBlocks.CREATIVE_FLUID_TANK.get())) {
            var be = tank(h, block);var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(AT), Direction.UP);
            h.assertTrue(!port.isFluidValid(0, sample) && port.fill(sample, SIMULATE) == 0 && port.fill(sample, EXECUTE) == 0 && be.getTankInventory().isEmpty(), "Component-free JEI samples cannot mutate storage or throw");
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void cryogenicLiquidsRequireCryogenicStorage(GameTestHelper h) {
        var liquid=FluidForm.LIQUID_NITROGEN.stack(1000);
        h.assertTrue(TankGrade.LIQUID.incompatibility(liquid).equals("cold"),"An ordinary tank is not rated for cryogenic nitrogen");
        var cold=tank(h,CETransport.CRYOGENIC_TANK.get());
        h.assertTrue(cold.getTankInventory().fill(liquid,EXECUTE)==1000,"Cryogenic tank accepts nitrogen");
        cold.getTankInventory().setFluid(FluidStack.EMPTY);
        h.assertTrue(TankGrade.CRYOGENIC.incompatibility(FluidForm.STEAM.stack(1000)).equals("gas"),"A cryogenic tank is not rated for steam");h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void gasCapacityUsesTheTankGradeAndSimulationDoesNotChangeIt(GameTestHelper h) {
        // A holder keeps its fixed ratio; a rated receiver takes the gas of its rating: n = pV/RT at the content's temperature.
        var blocks=List.of(CEGasBell.TANK.get(),CETransport.IRON_TANK.get());
        for(int index=0;index<blocks.size();index++) {
            var be=tank(h,blocks.get(index));var inventory=be.getTankInventory();int volume=inventory.getCapacity();
            var probe=new FluidStack(CEFluids.NITROGEN_GAS.get(),1000);
            double pascal=index==0 ? net.createkombinat.block.entity.GasHolderBlockEntity.PRESSURE : TankGrade.of(be).gasPascal();
            int expected=(int)Math.floor(volume*net.createkombinat.thermal.ThermalFluidTank.gasPerVolume(pascal,FluidState.kelvin(probe)));
            var gas=new FluidStack(CEFluids.NITROGEN_GAS.get(),expected+1000);
            var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());
            h.assertTrue(inventory.fill(gas,SIMULATE)==expected && be.saveWithoutMetadata(h.getLevel().registryAccess()).equals(saved),"Simulation is read-only at grade "+index+": "+inventory.fill(gas,SIMULATE)+" of "+expected);
            h.assertTrue(inventory.fill(gas,EXECUTE)==expected && inventory.getCapacity()==expected,"Gas quota follows tank grade "+index);
            saved=be.saveWithoutMetadata(h.getLevel().registryAccess());be.loadWithComponents(saved,h.getLevel().registryAccess());
            h.assertTrue(be.getTankInventory().getFluidAmount()==expected,"Reload does not multiply gas");
            h.assertTrue(be.getTankInventory().fill(gas,EXECUTE)==0,"Full storage rejects excess gas");
        }
        h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void compressedGasSurvivesNativeTankMergeAndSplit(GameTestHelper h) {
        var be=tank(h,CETransport.IRON_TANK.get());int amount=((net.createkombinat.thermal.ThermalFluidTank)be.getTankInventory()).gasCapacity();
        be.getTankInventory().fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),amount),EXECUTE);
        h.setBlock(AT.above(2),CETransport.IRON_TANK.get());var upper=(FluidTankBlockEntity)h.getBlockEntity(AT.above(2));
        upper.getTankInventory().fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),amount),EXECUTE);
        h.setBlock(AT.above(),CETransport.IRON_TANK.get());ConnectivityHandler.formMulti(be);
        var owner=be.getControllerBE();h.assertTrue(owner.getTankInventory().getFluidAmount()==amount*2,"Merge keeps both full gas stocks");
        ConnectivityHandler.splitMulti(owner);
        int total=0;for(int y=0;y<3;y++)total+=((FluidTankBlockEntity)h.getBlockEntity(AT.above(y))).getTankInventory().getFluidAmount();
        h.assertTrue(total==amount*2,"Split conserves compressed gas");h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void tankDamageSurvivesDrainingSafeStorageAndReload(GameTestHelper h) {
        var be=tank(h,AllBlocks.FLUID_TANK.get());
        // Create attaches behaviours when the block entity first ticks.
        h.runAfterDelay(2,()->{
            var wear=com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(be,net.createkombinat.transport.ContainmentWear.TYPE);
            var hot=FluidState.with(FluidForm.HOT_NITRIC_OXIDE_MIXTURE.stack(1000),1073.15,1e5);
            h.assertTrue(be.getTankInventory().fill(hot,EXECUTE)==1000,"The tank takes the very hot gas");
            for(int i=0;i<600;i++)wear.tick();
            h.assertTrue(wear.wear()==600 && wear.reason().equals("hot") && net.createkombinat.transport.ContainmentWear.warning(be)!=null && h.getBlockState(AT).is(AllBlocks.FLUID_TANK.get()),
                "Half a minute of wear leaves a cracked tank with a warning: "+wear.wear()+" "+wear.reason());
            be.getTankInventory().setFluid(FluidStack.EMPTY);
            for(int i=0;i<300;i++)wear.tick();
            h.assertTrue(wear.wear()==600 && wear.reason().isEmpty(),"Empty tank retains accumulated damage");
            var saved=be.saveWithoutMetadata(h.getLevel().registryAccess());
            be.loadWithComponents(saved,h.getLevel().registryAccess());
            be.getTankInventory().setFluid(new FluidStack(Fluids.WATER,1000));
            for(int i=0;i<1400;i++)wear.tick();
            h.assertTrue(wear.wear()==600,"Safe storage does not repair damage");
            be.getTankInventory().setFluid(FluidStack.EMPTY);
            be.getTankInventory().fill(hot,EXECUTE);
            for(int i=0;i<600;i++)wear.tick();
            h.assertTrue(h.getBlockState(AT).isAir(),"A full minute of wear bursts the tank");
            h.succeed();
        });
    }

    @GameTest(template="test_fractionation")
    public static void aCorrosiveFluidTheTankIsNotRatedForNamesItsKindInTheWarning(GameTestHelper h) {
        var be=tank(h,com.simibubi.create.AllBlocks.FLUID_TANK.get());
        h.runAfterDelay(2,()->{
            var wear=com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(be,net.createkombinat.transport.ContainmentWear.TYPE);
            h.assertTrue(be.getTankInventory().fill(new FluidStack(net.createkombinat.registry.CEChlorAlkali.HYDROCHLORIC_ACID.get(),1000),EXECUTE)==1000,"The plain tank takes the acid");
            for(int i=0;i<20;i++)wear.tick();
            var warning=net.createkombinat.transport.ContainmentWear.warning(be);
            var reason=warning==null ? null : ((net.minecraft.network.chat.contents.TranslatableContents)warning.getContents()).getArgs()[0];
            h.assertTrue(wear.reason().equals("halogen") && reason instanceof net.minecraft.network.chat.Component name
                && ((net.minecraft.network.chat.contents.TranslatableContents)name.getContents()).getKey().endsWith(".wear.halogen")
                && warning.getStyle().getColor()==net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED),
                "Hydrochloric acid in a plain tank warns in red that it does not resist halogens: "+wear.reason());
            h.succeed();
        });
    }
}
