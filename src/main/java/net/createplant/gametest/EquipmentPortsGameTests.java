package net.createplant.gametest;

import net.createplant.thermal.FluidForm;
import net.createplant.CreatePlant;
import net.createplant.block.CoolerRadiatorBlock;
import net.createplant.block.entity.*;
import net.createplant.registry.*;
import net.createplant.thermal.FluidThermal;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public class EquipmentPortsGameTests {
    private static RadiatorBlockEntity cell(ServerLevel level,BlockPos fan,Direction facing) {
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) for(int y=0;y<4;y++) {
            var block=y<3 ? CEProcessBlocks.COOLER_RADIATOR.get() : x==0 && z==0 ? CEProcessBlocks.COOLING_FAN.get() : CEProcessBlocks.COOLING_FAN_SHROUD.get();
            var state=block.defaultBlockState();if(y<3) state=state.setValue(CoolerRadiatorBlock.FACING,facing);
            level.setBlock(fan.offset(x,y-3,z),state,3);
        }
        var master=(RadiatorBlockEntity)level.getBlockEntity(fan.below(3));master.lazyTick();return master.owner();
    }
    @GameTest(template="test_fractionation")
    public static void exchangerHasNoShaftOrStressAndUsesAnUnpoweredSupport(GameTestHelper h) {
        var be=ThermalControlGameTests.build(h.getLevel(),h.absolutePos(new BlockPos(6,2,6)),Direction.NORTH,2);
        var block=(net.createplant.block.ThermalMachineBlock)be.getBlockState().getBlock();
        for(Direction side:Direction.values()) h.assertTrue(!block.hasShaftTowards(h.getLevel(),be.getBlockPos(),be.getBlockState(),side),"The exchanger cannot connect a shaft");
        h.assertTrue(be.calculateStressApplied()==0,"Passive heat exchange applies no stress");
        be.setSpeed(0);int flow=be.thermal().flowPerStep();be.setSpeed(256);
        h.assertTrue(be.thermal().flowPerStep()==flow,"Obsolete saved rotation cannot boost passive throughput");h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void radiatorHasThreeFixedPortsForEveryFacing(GameTestHelper h) {
        int index=0;
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            var fan=h.absolutePos(new BlockPos(5+index++*7,5,5));var master=cell(h.getLevel(),fan,facing);
            var a=(RadiatorBlockEntity)h.getLevel().getBlockEntity(fan.below().relative(facing));
            var b=(RadiatorBlockEntity)h.getLevel().getBlockEntity(fan.below(3).relative(facing.getOpposite()));
            ((RadiatorBlockEntity)h.getLevel().getBlockEntity(fan.below(3).relative(facing))).port(facing).fill(new FluidStack(Fluids.WATER,1000),EXECUTE);
            var inlet=a.port(facing);var outlet=b.port(facing.getOpposite());
            h.assertTrue(inlet!=null && outlet!=null && master.port(Direction.UP)==null,"Only central horizontal endpoints accept pipes");
            var fluid=FluidThermal.at(FluidForm.WARM_WATER.stack(100),400);
            h.assertTrue(inlet.fill(fluid,SIMULATE)==100 && outlet.fill(fluid,SIMULATE)==0,"Only the fixed feed connection accepts the process fluid");
            inlet.fill(fluid,EXECUTE);h.assertTrue(outlet.fill(fluid,EXECUTE)==0,"Opposing pumps cannot mix raw feed into the output");
            ((CoolingFanBlockEntity)h.getLevel().getBlockEntity(fan)).setSpeed(128);
            for(int tick=0;tick<5;tick++)master.tick();
            h.assertTrue(outlet.drain(100,EXECUTE).getAmount()==100,"Accepted fluid exits the opposite central port");
            h.assertTrue(outlet.fill(fluid,EXECUTE)==0 && inlet.drain(100,EXECUTE).isEmpty(),"An empty cell keeps the same port roles");
            for (var part:BlockPos.betweenClosed(fan.offset(-1,-3,-1),fan.offset(1,-1,1))) {
                var body=(RadiatorBlockEntity)h.getLevel().getBlockEntity(part);
                for (var side:Direction.values()) {
                    boolean exposed=(part.equals(fan.below().relative(facing)) || part.equals(fan.below(3).relative(facing))) && side==facing
                        || part.equals(fan.below(3).relative(facing.getOpposite())) && side==facing.getOpposite();
                    h.assertTrue((body.port(side)!=null)==exposed,"Only three outward faces accept pipes, including after rotation");
                }
            }
        }
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void legacyBankKeepsItsStockOnlyOnTheOldController(GameTestHelper h) {
        var level=h.getLevel();
        var fan=h.absolutePos(new BlockPos(8,5,8));
        var master=cell(level,fan,Direction.NORTH);
        var second=cell(level,fan.east(3),Direction.NORTH);
        var old=((RadiatorBlockEntity)level.getBlockEntity(fan.below().north())).port(Direction.NORTH);
        old.fill(FluidThermal.at(FluidForm.WARM_WATER.stack(50),400),EXECUTE);
        ((RadiatorBlockEntity)level.getBlockEntity(fan.below(3).north())).port(Direction.NORTH).fill(new FluidStack(Fluids.WATER,200),EXECUTE);
        ((CoolingFanBlockEntity)level.getBlockEntity(fan)).setSpeed(64);
        for (int tick=0;tick<5;tick++) master.tick();
        old.fill(FluidForm.WARM_WATER.stack(75),EXECUTE);
        int water=master.sprayWaterAmount();
        var saved=master.saveWithoutMetadata(level.registryAccess());
        saved.remove("IndependentCell");
        saved.putInt("FanCells",2);
        saved.putString("PipeDirection","east");
        saved.putInt("InletEnd",0);
        master.loadWithComponents(saved,level.registryAccess());
        var formerSlave=second.saveWithoutMetadata(level.registryAccess());
        formerSlave.remove("IndependentCell");
        formerSlave.putLong("Controller",master.getBlockPos().asLong());
        formerSlave.putInt("FanCells",0);
        second.loadWithComponents(formerSlave,level.registryAccess());
        second.lazyTick();
        master.lazyTick();
        h.assertTrue(old.fill(FluidForm.WARM_WATER.stack(1),EXECUTE)==0,"The cached legacy port is retired");
        var outlet=((RadiatorBlockEntity)level.getBlockEntity(fan.below(3).east())).port(Direction.EAST);
        h.assertTrue(master.owner()==master && master.fanCount()==1 && master.sprayWaterAmount()==water
            && master.port(null).getFluidInTank(0).getAmount()==75 && outlet.drain(100,EXECUTE).getAmount()==50,
            "Split retains process input, cooled output and water at their previous physical owner");
        h.assertTrue(second.owner()==second && second.fanCount()==1 && second.sprayWaterAmount()==0
            && second.port(null).getFluidInTank(0).isEmpty() && second.port(null).getFluidInTank(1).isEmpty(),
            "The old neighbour neither duplicates stock nor retains a cross-cell link");
        h.succeed();
    }
}
