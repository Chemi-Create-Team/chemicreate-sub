package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.List;
import java.util.Locale;
import net.createkombinat.block.BoilerSafetyValveBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/** The setting caps boiler pressure. Steam pipes attach directly to the boiler. */
public class BoilerSafetyValveBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    /** Setting in 0.1 MPa steps (absolute), from just over atmospheric to the boiler's rating. */
    public static final int MIN_TENTHS = 2, MAX_TENTHS = 60;
    private static final String K = "boiler_safety_valve.create_kombinat.";
    private ScrollValueBehaviour target;

    public BoilerSafetyValveBlockEntity(BlockPos pos, BlockState state) { super(CEPressure.SAFETY_VALVE_ENTITY.get(), pos, state); }

    @Override public void addBehaviours(List<BlockEntityBehaviour> list) {
        target = new ScrollValueBehaviour(Component.translatable(K + "target"), this, new CenteredSideValueBoxTransform(
            (state, side) -> side.getAxis() != state.getValue(BoilerSafetyValveBlock.FACING).getAxis()) {
            @Override protected Vec3 getSouthLocation() { return new Vec3(.5, .5, 12.05 / 16); }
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
        var behind = worldPosition.relative(getBlockState().getValue(BoilerSafetyValveBlock.FACING).getOpposite());
        if (!level.hasChunkAt(behind) || !level.getBlockState(behind).is(CETransport.STAINLESS_BOILER.get())) return null;
        return level.getBlockEntity(behind) instanceof HorizontalTankBlockEntity cell && cell.getControllerBE() instanceof HorizontalTankBlockEntity root ? root : null;
    }

    @Override public void tick() {
        super.tick();
        if (level == null) return;
        previousLift = lift;
        lift = level.getGameTime() - lastBurst <= 8 ? Math.min(1, lift + .5f) : Math.max(0, lift - .5f);
        if (level.isClientSide) return;
        var boiler = boiler();
        if (boiler != null) boiler.holdPressure(this);
    }

    private float previousLift, lift;
    private long lastBurst = -100;
    public boolean vent() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return false;
        var face = getBlockState().getValue(BoilerSafetyValveBlock.FACING);
        if (!level.isEmptyBlock(worldPosition.relative(face))) return false;
        if (level.getGameTime() - lastBurst >= 6) {
            lastBurst = level.getGameTime();
            server.blockEvent(worldPosition, getBlockState().getBlock(), 1, 0);
            net.createkombinat.registry.PlantWarnings.relief(server, worldPosition);
            var at = Vec3.atCenterOf(worldPosition).relative(face, .75);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                at.x, at.y, at.z, 8, .08, .08, .08, .06);
        }
        return true;
    }

    @Override public boolean triggerEvent(int id, int data) {
        if (id != 1) return super.triggerEvent(id, data);
        if (level != null) lastBurst = level.getGameTime();
        return true;
    }

    public float lift(float partial) {
        return net.minecraft.util.Mth.lerp(partial, previousLift, lift);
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
}
