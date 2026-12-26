package net.createkombinat.control;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Measurements of a multiblock master. Machines whose ports hide part of their contents implement {@link ProcessMeasurable} themselves; the rest are read through their fluid handler. */
public final class ProcessMeasurement {
    public static final float AMBIENT_C=25,NORMAL_MPA=0.1f;
    private ProcessMeasurement() { }

    /** The master of the machine the clicked block belongs to, or null when that machine cannot be measured. */
    public static BlockPos master(Level level,BlockPos clicked) {
        if (!level.hasChunkAt(clicked)) return null;
        var state=level.getBlockState(clicked);
        // Most of a cooler slice's casing has no block entity; it belongs to the slice at its base.
        if (state.getBlock() instanceof net.createkombinat.block.ForcedDraftCoolerPartBlock) clicked=net.createkombinat.block.ForcedDraftCoolerPartBlock.base(clicked,state);
        if (state.getBlock() instanceof net.createkombinat.block.ColumnRingBlock) {
            clicked=net.createkombinat.block.ColumnRingBlock.centre(level,clicked,state);
            if (clicked==null || !level.hasChunkAt(clicked)) return null;
        }
        var be=level.getBlockEntity(clicked);
        var owner=be==null ? null : MachineReadings.owner(be);
        return owner!=null && of(level,owner.getBlockPos())!=null ? owner.getBlockPos() : null;
    }

    /** The machine's own bounding box when it keeps one (a Create tank's covers the whole structure), else its block. */
    public static net.minecraft.world.phys.AABB bounds(net.minecraft.world.level.block.entity.BlockEntity be) {
        // getRenderBoundingBox is client-only in Create 6 (NoSuchMethodError on the server), so a multiblock's box comes from its size.
        var pos=be.getBlockPos();
        return be instanceof com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer multi && multi.isController()
            ? new net.minecraft.world.phys.AABB(pos).expandTowards(multi.getWidth()-1,multi.getHeight()-1,multi.getWidth()-1) : new net.minecraft.world.phys.AABB(pos);
    }

    /** Null when the chunk is unloaded, nothing is there, the machine is not formed, or it holds no fluid tank. */
    public static ProcessMeasurable of(Level level,BlockPos master) {
        if (level==null || !level.hasChunkAt(master)) return null;
        var be=level.getBlockEntity(master);
        if (be==null || be.isRemoved()) return null;
        if (be instanceof net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity drum)
            return drum.ready() ? over(List.of(drum.feed(), drum.liquid(), drum.recycle(), drum.water(), drum.steam()), drum.capacity()) : null;
        if (be instanceof net.createkombinat.block.entity.FractionatingColumnBlockEntity column && column.isController()) return column;
        var formed=MachineReadings.read(be,"formed");
        // A vessel is a tank with or without a reactor module; "formed" there only says a module is fitted.
        if (formed!=null && formed.value()==0 && !(be instanceof net.createkombinat.block.entity.StirredTankBlockEntity)) return null;
        if (be instanceof ProcessMeasurable measurable) return measurable;
        // A cooler bank keeps its fluid in the slices and opens it only at the headers, so it is read from its tanks.
        if (be instanceof net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity cooler) {
            var tanks=cooler.bankTanks();
            return tanks.isEmpty() ? null : over(tanks.stream().map(t->t.getFluidInTank(0)).toList(),tanks.stream().mapToInt(t->t.getCapacity()).sum());
        }
        IFluidHandler fluids=be instanceof net.createkombinat.block.entity.AbsorptionTowerBlockEntity tower ? tower.processRecoveryPort() : level.getCapability(Capabilities.FluidHandler.BLOCK,master,null);
        for (var side:Direction.values()) if (fluids==null) fluids=level.getCapability(Capabilities.FluidHandler.BLOCK,master,side);
        // A shell-and-tube controller left mid-run, when the run was laid on past its first end, opens no port of its own.
        if (fluids==null && be instanceof net.createkombinat.block.entity.ReactorMachineBlockEntity machine && machine.exchanger()!=null) fluids=machine.thermal().rowPort(0,0);
        if (fluids==null || fluids.getTanks()==0) return null;
        var stacks=new ArrayList<FluidStack>();int capacity=0;
        for (int i=0;i<fluids.getTanks();i++) { stacks.add(fluids.getFluidInTank(i));capacity+=fluids.getTankCapacity(i); }
        return over(stacks,capacity);
    }

    /** A snapshot over the given contents; capacity is the volume they share. */
    public static ProcessMeasurable over(List<FluidStack> contents,int capacity) {
        var stacks=contents.stream().filter(s->!s.isEmpty()).toList();
        int total=stacks.stream().mapToInt(FluidStack::getAmount).sum();
        return new ProcessMeasurable() {
            @Override public float getFillLevelRatio() { return capacity<=0 ? 0 : Math.min(1,total/(float)capacity); }
            @Override public int capacity() { return Math.max(0,capacity); }
            @Override public float getFluidCompositionRatio(Fluid fluid) {
                if (total==0) return 0;
                long amount=0;
                for (var stack:stacks) {
                    var parts=!MixtureHelper.composite(stack) ? List.<FluidStack>of() : MixtureHelper.isMixture(stack) ? MixtureHelper.partsOrNone(stack) : MixtureHelper.components(stack);
                    if (parts.isEmpty()) parts=List.of(stack);
                    for (var part:parts) if (part.is(fluid)) amount+=part.getAmount();
                }
                return Math.min(1,amount/(float)total);
            }
            @Override public float getCurrentTemperature() {
                if (total==0) return AMBIENT_C;
                double sum=0;
                for (var stack:stacks) sum+=FluidState.kelvin(stack)*stack.getAmount();
                return (float)(sum/total-273.15);
            }
            @Override public float getCurrentPressure() {
                if (total==0) return NORMAL_MPA;
                double pascal=0;
                for (var stack:stacks) pascal=Math.max(pascal,FluidState.pascal(stack));
                return (float)(pascal/1e6);
            }
        };
    }
}
