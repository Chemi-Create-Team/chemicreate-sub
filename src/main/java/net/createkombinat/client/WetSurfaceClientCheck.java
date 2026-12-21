package net.createkombinat.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import net.createkombinat.block.WetProcessStructure;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.gametest.ReactorGameTests;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.thermal.FluidForm;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.block.entity.WetProcessBlockEntity;
import net.createkombinat.registry.CETransport;
import net.createkombinat.registry.CEWetProcessing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Client-only snapshots at fixed reaction progress, not a chemistry simulation. */
final class WetSurfaceClientCheck {
    private static final BlockPos DRIVE = new BlockPos(0, 8, 0);
    private static final BlockPos VESSEL = new BlockPos(9, 6, 0);
    private static final BlockPos LIVE = new BlockPos(-9, 6, 0);
    private static float firstProgress;
    private static boolean synchronizedBatch;
    private static volatile Throwable failure;
    private static volatile boolean ready;
    private static int originalFov;

    static void start(Minecraft mc) {
        firstProgress = 0;
        ready = synchronizedBatch = false;
        failure = null;
        mc.options.pauseOnLostFocus = false;
        originalFov = mc.options.fov().get();
        mc.options.hideGui = true;
        mc.setScreen(null);
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> {
            try {
                var level = server.overworld();
                level.setDayTime(6000);
                var player = server.getPlayerList().getPlayer(id);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(.5, 17, 6, 180, 62);
                for (var cell : WetProcessStructure.cells(DRIVE, Direction.NORTH, 11, 4))
                    level.setBlock(cell.pos(), cell.state(), 3);
                var drive = (WetProcessBlockEntity) level.getBlockEntity(DRIVE);
                drive.rebuild();
                if (!drive.formed()) throw new IllegalStateException("Unformed clarifier");
                drive.tanks[0].setFluid(new FluidStack(CEWetProcessing.SLURRIES.get("copper_leach_slurry").get(), 30000));
                drive.tanks[2].setFluid(new FluidStack(Fluids.WATER, 22000));
                drive.sendData();
                for (int dy = 0; dy < 2; dy++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
                    level.setBlock(VESSEL.offset(x,dy,z), CETransport.STIRRED_TANK.get().defaultBlockState(), 3);
                ReactorGameTests.assemble(level, LIVE, ReactorModule.STIRRED, 2);
                var cog = LIVE.offset(1, 2, 0);
                level.setBlock(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y), 3);
                level.setBlock(cog.above(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.DOWN), 3);
                ready = true;
            } catch (Throwable error) { failure = error; }
        });
    }

    private static void charge(ServerLevel level) {
        try {
            ((CreativeMotorBlockEntity) level.getBlockEntity(LIVE.offset(1, 3, 0))).generatedSpeed.setValue(64);
            level.setBlock(LIVE.below(), AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED), 3);
            ((BlazeBurnerBlockEntity) level.getBlockEntity(LIVE.below())).isCreative = true;
            var items = level.getCapability(Capabilities.ItemHandler.BLOCK, LIVE.offset(2, 0, 1), Direction.EAST);
            var liquid = level.getCapability(Capabilities.FluidHandler.BLOCK, LIVE.east(), Direction.NORTH);
            var gas = level.getCapability(Capabilities.FluidHandler.BLOCK, LIVE.offset(2, 1, 0), Direction.EAST);
            var ore = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "crushed_raw_copper"));
            if (items == null || liquid == null || gas == null || !items.insertItem(0, new ItemStack(ore, 3), false).isEmpty()
                || liquid.fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 750), EXECUTE) != 750
                || gas.fill(FluidForm.COMPRESSED_AIR.stack(250), EXECUTE) != 250)
                throw new IllegalStateException("Failed to charge the live stirred tank");
        } catch (Throwable error) { failure = error; }
    }

    static boolean tick(Minecraft mc, int ticks) {
        if (failure != null) throw new IllegalStateException(failure);
        if (!ready || ticks < 60) {
            if (ticks > 400) throw new IllegalStateException("World setup timed out");
            return false;
        }
        if (ticks <= 160) {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                if (server.overworld().getBlockEntity(DRIVE) instanceof WetProcessBlockEntity machine && machine.formed()) {
                    var feed = machine.fluidPort(net.createkombinat.block.WetProcessPartBlock.Role.FEED);
                    feed.fill(machine.tanks[0].getFluid().copyWithAmount(7),
                        net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                }
            });
        }
        if (ticks == 60) {
            mc.options.fov().set(52);
            var server = mc.getSingleplayerServer();
            server.execute(() -> charge(server.overworld()));
        }
        if (mc.level.getBlockEntity(LIVE) instanceof StirredTankBlockEntity live && live.leaching() && live.rotationSpeed() != 0) {
            if (firstProgress == 0) firstProgress = live.progress();
            if (live.progress() > firstProgress) synchronizedBatch = true;
        }
        if (!(mc.level.getBlockEntity(DRIVE) instanceof WetProcessBlockEntity drive) || !drive.formed() || drive.tanks[0].isEmpty())
            throw new IllegalStateException("Missing client clarifier contents");
        var tank = ((StirredTankBlockEntity) mc.level.getBlockEntity(VESSEL)).getControllerBE();
        if (tank == null || tank.getWidth() != 3) throw new IllegalStateException("Missing client tank");
        if (ticks == 90 && (drive.suspensionField() == null || drive.suspensionField().concentration(0, 0) < .4f))
            throw new IllegalStateException("Missing live feed plume");
        if (ticks == 91) {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var clarifier = (WetProcessBlockEntity) server.overworld().getBlockEntity(DRIVE);
                clarifier.items.setStackInSlot(4, new ItemStack(CEWetProcessing.TAILINGS.get(), 48));
                clarifier.sendData();
            });
        }
        if (ticks == 115 || ticks == 160) {
            if (drive.items.getStackInSlot(4).isEmpty()) throw new IllegalStateException("No settled mud");
            Screenshot.grab(mc.gameDirectory, "wet-sediment-" + ticks + ".png", mc.getMainRenderTarget(), message -> {});
        }
        if (ticks == 165) {
            mc.options.fov().set(34);
            var server = mc.getSingleplayerServer();
            var id = mc.player.getUUID();
            server.execute(() -> server.getPlayerList().getPlayer(id).connection.teleport(10.5, 10, 3, 180, 69));
        }
        if (ticks == 175 || ticks == 225) {
            var lookup = mc.level.registryAccess();
            var tag = tank.saveWithoutMetadata(lookup);
            tag.putString("Batch", "create_kombinat:pressure_reaction/copper_leaching");
            tag.putFloat("Progress", ticks == 175 ? 5 : 90);
            tag.putInt("CycleTicks", 100);
            tank.loadWithComponents(tag, lookup);
            tank.getTankInventory().setFluid(new FluidStack(Fluids.WATER, tank.getTankInventory().getCapacity() * 4 / 5));
        }
        if (ticks == 90 || ticks == 215 || ticks == 265) {
            if (ticks > 90 && (!tank.leaching() || tank.liquidLayers().isEmpty())) throw new IllegalStateException("No active liquid");
            String name = ticks == 90 ? "clarifier" : ticks == 215 ? "leach-start" : "leach-end";
            Screenshot.grab(mc.gameDirectory, "wet-" + name + ".png", mc.getMainRenderTarget(), message -> {});
        }
        if (ticks >= 285 && (synchronizedBatch || ticks >= 480)) {
            mc.options.hideGui = false;
            mc.options.fov().set(originalFov);
            if (!synchronizedBatch) throw new IllegalStateException("No synchronized progression on the powered leaching tank");
            org.slf4j.LoggerFactory.getLogger(WetSurfaceClientCheck.class).info("WET SURFACE PASS: live leaching progress and five snapshots");
            return true;
        }
        return false;
    }
}
