package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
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
    public static void radiatorHasThreeFixedPortsForEveryFacing(GameTestHelper h) {
        int index=0;
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            var fan=h.absolutePos(new BlockPos(5+index++*7,5,5));var master=cell(h.getLevel(),fan,facing);
            var a=(RadiatorBlockEntity)h.getLevel().getBlockEntity(fan.below().relative(facing));
            var b=(RadiatorBlockEntity)h.getLevel().getBlockEntity(fan.below(3).relative(facing.getOpposite()));
            ((RadiatorBlockEntity)h.getLevel().getBlockEntity(fan.below(3).relative(facing))).port(facing).fill(new FluidStack(Fluids.WATER,1000),EXECUTE);
            var inlet=a.port(facing);var outlet=b.port(facing.getOpposite());
            h.assertTrue(inlet!=null && outlet!=null && master.port(Direction.UP)==null,"Only central horizontal endpoints accept pipes");
            var fluid=RadiatorTemperatureGameTests.warm(100);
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
}
