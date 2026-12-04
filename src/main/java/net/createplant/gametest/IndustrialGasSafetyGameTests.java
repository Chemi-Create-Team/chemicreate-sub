package net.createplant.gametest;

import net.createplant.CreatePlant;
import net.createplant.block.GasDetectorBlock;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CESharedChemicals;
import net.createplant.registry.CETransport;
import net.createplant.registry.CESafety;
import net.createplant.safety.CorrosiveContact;
import net.createplant.safety.ToxicGas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public final class IndustrialGasSafetyGameTests {
    @GameTest(template = "test_reactor", timeoutTicks = 100)
    public static void detectorPowersAnAlarmAndClearsAfterTheCloud(GameTestHelper h) {
        var detector = new BlockPos(5, 2, 5);
        var lamp = detector.east();
        // The gas lies on the floor, so a detector mounted higher up reads it more weakly.
        var remote = detector.west(2).above(3);
        h.setBlock(detector, CESafety.GAS_DETECTOR.get());
        h.setBlock(remote, CESafety.GAS_DETECTOR.get());
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        var world = h.getLevel();
        var emission = h.absolutePos(detector.north());
        h.startSequence().thenIdle(15).thenExecute(() -> {
            h.assertTrue(!h.getBlockState(lamp).getValue(BlockStateProperties.LIT), "An empty room has no alarm");
            ToxicGas.releasePoison(world, emission, new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 1000));
        }).thenWaitUntil(() -> {
            int nearPower = h.getBlockState(detector).getValue(GasDetectorBlock.POWER);
            int farPower = h.getBlockState(remote).getValue(GasDetectorBlock.POWER);
            h.assertTrue(farPower > 0 && nearPower > farPower && h.getBlockState(lamp).getValue(BlockStateProperties.LIT),
                "A nearer detector sends a stronger redstone signal and turns on the lamp");
        }).thenExecute(() -> net.createplant.cloud.GasClouds.in(world, new AABB(emission).inflate(2))
            .forEach(net.createplant.cloud.GasCloud::discard))
            .thenWaitUntil(() -> h.assertTrue(h.getBlockState(detector).getValue(GasDetectorBlock.POWER) == 0
                && !h.getBlockState(lamp).getValue(BlockStateProperties.LIT), "The alarm clears when the cloud is gone"))
            .thenSucceed();
    }
}
