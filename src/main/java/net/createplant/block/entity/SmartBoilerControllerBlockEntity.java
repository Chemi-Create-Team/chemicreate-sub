package net.createplant.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.List;
import java.util.Locale;
import net.createplant.block.SmartBoilerControllerBlock;
import net.createplant.registry.CEPressure;
import net.createplant.registry.CETransport;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.FluidThermal;
import net.createplant.thermal.Steam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Holds the stainless boiler it is fitted on at a set pressure, so the boiler makes saturated steam at that pressure and its boiling
 * temperature, and gives that steam from all rows through its front face.
 */
public class SmartBoilerControllerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    /** Setting in 0.1 MPa steps (absolute), from just over atmospheric to the boiler's rating. */
    public static final int MIN_TENTHS = 2, MAX_TENTHS = 60;
    private static final String K = "smart_boiler_controller.create_refinery_n_reactors.";
    private ScrollValueBehaviour target;

    public SmartBoilerControllerBlockEntity(BlockPos pos, BlockState state) { super(CEPressure.BOILER_CONTROLLER_ENTITY.get(), pos, state); }

    @Override public void addBehaviours(List<BlockEntityBehaviour> list) {
        target = new ScrollValueBehaviour(Component.translatable(K + "target"), this, new CenteredSideValueBoxTransform(
            (state, side) -> side.getAxis() != state.getValue(SmartBoilerControllerBlock.FACING).getAxis()) {
            @Override protected Vec3 getSouthLocation() { return new Vec3(.5, .5, 14.05 / 16); }
        }).between(MIN_TENTHS, MAX_TENTHS);
        target.withFormatter(v -> String.format(Locale.ROOT, "%.1f", v / 10d));
        target.value = MAX_TENTHS;
        list.add(target);
    }

    public double targetPascal() { return target.getValue() * 1e5; }
    public void setTargetPascal(double pascal) { target.setValue((int) Math.round(pascal / 1e5)); }

    /** The controller cell of the stainless boiler behind the flange, or null. */
    public HorizontalTankBlockEntity boiler() {
        if (level == null) return null;
        var behind = worldPosition.relative(getBlockState().getValue(SmartBoilerControllerBlock.FACING).getOpposite());
        if (!level.hasChunkAt(behind) || !level.getBlockState(behind).is(CETransport.STAINLESS_BOILER.get())) return null;
        return level.getBlockEntity(behind) instanceof HorizontalTankBlockEntity cell && cell.getControllerBE() instanceof HorizontalTankBlockEntity root ? root : null;
    }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        var boiler = boiler();
        if (boiler != null) boiler.holdPressure(targetPascal());
    }

    private IFluidHandler port(Direction side) {
        if (side != null && side != getBlockState().getValue(SmartBoilerControllerBlock.FACING)) return null;
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int tank) { var b = boiler(); return b == null ? FluidStack.EMPTY : b.drainSteam(Integer.MAX_VALUE, FluidAction.SIMULATE); }
            @Override public int getTankCapacity(int tank) { var b = boiler(); return b == null ? 0 : b.getWidth() * HorizontalTankBlockEntity.steamCapacity(); }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return false; }
            @Override public int fill(FluidStack stack, FluidAction action) { return 0; }
            @Override public FluidStack drain(int amount, FluidAction action) { var b = boiler(); return b == null ? FluidStack.EMPTY : b.drainSteam(amount, action); }
            @Override public FluidStack drain(FluidStack request, FluidAction action) {
                var offered = getFluidInTank(0);
                return FluidThermal.compatible(offered, request) ? drain(request.getAmount(), action) : FluidStack.EMPTY;
            }
        };
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        text.add(getBlockState().getBlock().getName());
        var saturated = Steam.saturated(targetPascal(), 1);
        text.add(Component.translatable(K + "target_line", FluidState.pressureText(targetPascal()), FluidState.temperatureText(FluidState.kelvin(saturated))));
        var boiler = boiler();
        if (boiler == null) { text.add(Component.translatable(K + "no_boiler"));return true; }
        var reading = boiler.boilerReading();
        if (reading == null) { text.add(Component.translatable(K + "idle"));return true; }
        if (!reading.steamSample().isEmpty()) text.add(FluidThermal.readout(reading.steamSample()));
        text.add(Component.translatable("tubular_boiler.contents", reading.steamAmount(), String.format(Locale.ROOT, "%.2f", reading.heatWatts() / 1e6)));
        return true;
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEPressure.BOILER_CONTROLLER_ENTITY.get(), (be, side) -> be.port(side));
    }
}
