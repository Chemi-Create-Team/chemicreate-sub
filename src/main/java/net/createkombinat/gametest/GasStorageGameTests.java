package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.ThermalFluidTank;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class GasStorageGameTests {
    private static FluidStack gas(int amount) { return FluidThermal.at(new FluidStack(CEFluids.NITROGEN_GAS.get(),amount),300); }
    @GameTest(template="test_fractionation")
    public static void compressedGasStorageSeparatesReferenceQuotaFromPhysicalVolume(GameTestHelper h) {
        var tank=new ThermalFluidTank(1000,f->{});tank.fill(gas(12000),EXECUTE);
        int quota=(int)Math.floor(1000*ThermalFluidTank.gasPerVolume(net.createkombinat.thermal.VesselNode.VESSEL_RATING_PA,net.createkombinat.thermal.FluidState.kelvin(gas(1))));
        h.assertTrue(tank.getFluidAmount()==12000 && tank.getCapacity()==quota && tank.volumeCapacity()==1000,"Compressed stock and physical vessel volume use distinct units");
        int before=tank.getFluidAmount();tank.setCapacity(500);
        h.assertTrue(tank.getFluidAmount()==before && tank.fill(gas(1),EXECUTE)==0,"Shrinking retains finite gas stock and rejects additional filling until space returns");h.succeed();
    }
}
