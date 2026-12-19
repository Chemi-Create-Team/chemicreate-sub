package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.List;
import java.util.Locale;
import net.createkombinat.block.SmartBoilerControllerBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.Steam;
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
public class SmartBoilerControllerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    /** Setting in 0.1 MPa steps (absolute), from just over atmospheric to the boiler's rating. */
    public static final int MIN_TENTHS = 2, MAX_TENTHS = 60;
    private static final String K = "smart_boiler_controller.create_kombinat.";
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

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var boiler = boiler();
        var reading = boiler == null ? null : boiler.boilerReading();
        var need = GoggleSpec.text("need.target", FluidState.pressureText(targetPascal()).getString());
        if (reading == null) return GoggleSpec.readout(false, boiler == null ? "unlinked" : "standby", Component.translatable(K + "no_boiler"), null, -1, List.of(GoggleSpec.slot("steam", FluidStack.EMPTY, 0)), Double.NaN, Double.NaN, null, null).needs(null, need);
        boolean running = reading.status().equals("running");
        var steam = reading.steamSample().isEmpty() ? FluidStack.EMPTY : reading.steamSample().copyWithAmount(reading.steamAmount());
        var text = GoggleSpec.why(reading.status(), "tubular_boiler.");
        return GoggleSpec.readout(running, reading.status(), text, running ? text : null, -1, List.of(GoggleSpec.slot("steam", steam, reading.steamCapacity())), GoggleSpec.kelvinOf(steam), GoggleSpec.pascalOf(steam),
            GoggleSpec.text("heat", String.format(Locale.ROOT, "%.2f", reading.heatWatts() / 1e6)), boiler).needs(null, need);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEPressure.BOILER_CONTROLLER_ENTITY.get(), (be, side) -> be.port(side));
    }
}
