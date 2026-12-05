package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.PulsationTubeBlock;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CETransport;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.createplant.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** 配管は気体を実体積で運ぶ: 同じポンプ回転数で、10 bar の窒素は 1 bar の約 10 倍、586 K なら約半分の標準 mB/tick を運ぶ。水は変わらない。 */
@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GasPipeTransportGameTests {
    private GasPipeTransportGameTests() { }

    private static FluidTank receiver(GameTestHelper h, BlockPos at) {
        h.setBlock(at, CETransport.GAS_RECEIVER.get().defaultBlockState().setValue(PulsationTubeBlock.AXIS, Direction.Axis.X));
        return ((FluidTankBlockEntity) h.getBlockEntity(at)).getControllerBE().getTankInventory();
    }

    /** 受け槽に気体を、その槽の中で目標圧(Pa)になる量だけ入れる。槽は中身の量から圧力を決めるので、量を圧力に合わせて 3 回補正する。 */
    private static void charge(FluidTank tank, FluidStack gas, double pascal) {
        int amount = 4000;
        for (int i = 0; i < 4; i++) {
            tank.drain(Integer.MAX_VALUE, EXECUTE);
            tank.fill(gas.copyWithAmount(amount), EXECUTE);
            amount = (int) Math.max(1, Math.round(amount * pascal / FluidState.pascal(tank.getFluid())));
        }
        tank.drain(Integer.MAX_VALUE, EXECUTE);
        tank.fill(gas.copyWithAmount(amount), EXECUTE);
    }

    private static FluidTank waterTank(GameTestHelper h, BlockPos at) {
        h.setBlock(at, AllBlocks.FLUID_TANK.get());
        return ((FluidTankBlockEntity) h.getBlockEntity(at)).getControllerBE().getTankInventory();
    }

    /** 供給槽 → ポンプ(東向き) → 管 → 受け槽。tick 後に供給槽が失った量を返す。 */
    private static java.util.function.IntSupplier rig(GameTestHelper h, BlockPos base, FluidStack gas, double pascal) {
        boolean liquid = gas.is(Fluids.WATER);
        var source = liquid ? waterTank(h, base) : receiver(h, base);
        var pump = base.east();
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        var pipe = AllBlocks.FLUID_PIPE.get().defaultBlockState();
        for (Direction side : Direction.values()) pipe = pipe.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), side == Direction.WEST || side == Direction.EAST);
        h.setBlock(pump.east(), pipe);
        if (liquid) waterTank(h, pump.east(2)); else receiver(h, pump.east(2));
        h.setBlock(pump.north(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(pump.north().west(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        ((CreativeMotorBlockEntity) h.getBlockEntity(pump.north().west())).generatedSpeed.setValue(16);
        if (liquid) source.fill(gas, EXECUTE); else charge(source, gas, pascal);
        int before = source.getFluidAmount();
        return () -> before - source.getFluidAmount();
    }

    private static FluidStack nitrogen(double kelvin) {
        return FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1), kelvin, 101325);
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 200)
    public static void gasMovesByItsActualVolume(GameTestHelper h) {
        var bar = rig(h, new BlockPos(2, 3, 2), nitrogen(293.15), 101325);
        var tenBar = rig(h, new BlockPos(2, 3, 8), nitrogen(293.15), 1013250);
        var hot = rig(h, new BlockPos(2, 3, 14), nitrogen(586.3), 101325);
        var water = rig(h, new BlockPos(2, 3, 20), new FluidStack(Fluids.WATER, 1000), 0);
        h.runAfterDelay(60, () -> {
            String log = " bar=" + bar.getAsInt() + " tenBar=" + tenBar.getAsInt() + " hot=" + hot.getAsInt() + " water=" + water.getAsInt();
            h.assertTrue(bar.getAsInt() > 0, "The pump moves gas at all:" + log);
            h.assertTrue(Math.abs(tenBar.getAsInt() / (double) bar.getAsInt() - 10) < 1.5, "10 bar gas moves about ten times the standard mB:" + log);
            h.assertTrue(Math.abs(hot.getAsInt() / (double) bar.getAsInt() - .5) < .1, "Gas at twice the kelvin moves about half:" + log);
            h.assertTrue(Math.abs(water.getAsInt() - bar.getAsInt()) <= Math.max(2, bar.getAsInt() / 10), "Water moves as before (factor 1):" + log);
            h.succeed();
        });
    }
}
