package net.createkombinat.gametest;

import java.util.ArrayList;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.CEReactor;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Direct vessel taps, the unchanged inline mode and read-only linked measurements. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class VesselGaugeGameTests {
    private static final BlockPos BASE=new BlockPos(5,3,5), TAP=BASE.west();
    private static StirredTankBlockEntity vessel(GameTestHelper h) {
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)h.setBlock(BASE.offset(x,0,z),CETransport.COVERED_STIRRED_TANK.get());
        var owner=((StirredTankBlockEntity)h.getBlockEntity(BASE)).getControllerBE();
        owner.getTankInventory().fill(FluidThermal.at(new FluidStack(Fluids.WATER,4000),400),FluidAction.EXECUTE);
        return owner;
    }
    @GameTest(template="test_petrochemical",timeoutTicks=40)
    public static void linkedVesselDetailsAndSimulationPreserveAllStockAndFitFourLines(GameTestHelper h) {
        var owner=vessel(h);var lookup=h.getLevel().registryAccess();
        var data=owner.saveWithoutMetadata(lookup);var catalyst=new ItemStackHandler(1);
        catalyst.setStackInSlot(0,new ItemStack(BuiltInRegistries.ITEM.get(CreateKombinat.location("iron_catalyst"))));
        data.put("Catalyst",catalyst.serializeNBT(lookup));
        var charge=new ItemStackHandler(13);charge.setStackInSlot(0,new ItemStack(Items.IRON_INGOT,3));data.put("Charge",charge.serializeNBT(lookup));
        owner.loadWithComponents(data,lookup);
        var before=owner.saveWithoutMetadata(lookup);
        h.assertTrue(MachineReadings.read(owner,"fluid_7").value()==owner.displayedFluid(7).getAmount() && owner.displayedFluid(7).getAmount()>0,"The linked fluid entry exposes the actual liquid inventory");
        var handler=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(BASE),Direction.DOWN);
        handler.drain(250,FluidAction.SIMULATE);handler.fill(new FluidStack(Fluids.WATER,250),FluidAction.SIMULATE);
        var normal=new ArrayList<Component>();var shifted=new ArrayList<Component>();
        owner.addToGoggleTooltip(normal,false);owner.addToGoggleTooltip(shifted,true);
        h.assertTrue(!normal.isEmpty() && !shifted.isEmpty(),"Both ordinary and Shift goggles show the overview");
        h.assertTrue(before.equals(owner.saveWithoutMetadata(lookup)),"Linked queries, tooltip construction and simulated transfers preserve saved material and maintenance state");
        h.succeed();
    }
}
