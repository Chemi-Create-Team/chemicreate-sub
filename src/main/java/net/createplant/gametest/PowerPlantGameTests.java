package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.*;
import net.createplant.block.entity.*;
import net.createplant.registry.*;
import net.createplant.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PowerPlantGameTests {
    private static void near(GameTestHelper h, double a, double b, String message) {
        h.assertTrue(Double.isFinite(a) && Math.abs(a-b) <= Math.max(.001, Math.abs(b)*1e-8), message + ": " + a + " / " + b);
    }
    public static FluidStack water(int amount, double kelvin) { return FluidThermal.at(new FluidStack(Fluids.WATER, amount), kelvin); }
    @GameTest(template = "test_power_plant", timeoutTicks = 300)
    public static void compactTowerConvertsWarmWaterAndPreservesItsInventory(GameTestHelper h) {
        BlockPos centre = h.absolutePos(new BlockPos(20, 1, 20)), control = centre.offset(0, 1, -CoolingTowerStructure.RADIUS);
        for (var cell : CoolingTowerStructure.cells()) if (cell.role() != CoolingTowerStructure.Role.CLEAR)
            h.getLevel().setBlock(centre.offset(cell.offset()), cell.block().defaultBlockState(), 2);
        var tower = (CoolingTowerBlockEntity) h.getLevel().getBlockEntity(control);
        for (int i = 0; i < 200 && !tower.formed(); i++) tower.validateSlice();
h.assertTrue(tower.formed(), "The compact 25 x 25 x 36 tower forms");
        for (var cell : CoolingTowerStructure.cells()) {
            if (cell.role() != CoolingTowerStructure.Role.HOT && cell.role() != CoolingTowerStructure.Role.COLD) continue;
            BlockPos at = centre.offset(cell.offset());
            Direction outside = cell.role() == CoolingTowerStructure.Role.HOT ? Direction.NORTH : Direction.SOUTH;
            h.assertTrue(h.getLevel().isEmptyBlock(at.relative(outside)), "Every tower nozzle has an accessible external pipe connection");
            h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at, outside) != null,
                "Every tower nozzle exposes a standard handler after formation");
        }
        int flow=CoolingTowerBlockEntity.MAX_FLOW;long entered=0,returned=0;
        for(int tick=0;tick<100;tick++){
            entered+=tower.port(0).fill(FluidForm.WARM_WATER.stack(flow),EXECUTE);tower.process();var product=tower.port(1).drain(Integer.MAX_VALUE,EXECUTE);
            h.assertTrue(product.is(Fluids.WATER),"The tower turns warm water into ordinary water");returned+=product.getAmount();
        }
        h.assertTrue(entered==returned && tower.tank(0).isEmpty(),"A long fixed-grade run preserves all water without evaporation state");
        h.assertTrue(tower.port(0).fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==0,"The warm inlet rejects ordinary water");
        var saved=tower.saveWithoutMetadata(h.getLevel().registryAccess());tower.loadWithComponents(saved,h.getLevel().registryAccess());h.assertTrue(!tower.formed(),"Reload requires fresh complete validation");
        for (int i = 0; i < 200 && !tower.formed(); i++) tower.validateSlice();
        h.getLevel().setBlock(centre.offset(0, CoolingTowerStructure.HEIGHT - 1, 8), Blocks.AIR.defaultBlockState(), 3);
        tower.structureChanged();h.assertTrue(!tower.formed(), "Removing the tower rim stops cooling immediately");h.succeed();
    }

}
