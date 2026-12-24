package net.createkombinat.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import net.createkombinat.block.MaterialPumpBlock;
import net.createkombinat.block.entity.*;
import net.createkombinat.narrow.NarrowBE;
import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEMachineSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** A controller owns one voice; a multi-part machine (e.g. a turbine housing) may list the parts that must all be present. */
public record MachineSoundSource(BlockEntity owner, Kind kind, Vec3 position, Group group) {
    /** Parts that must all be loaded, whether any of them is working, and whether the structure is still whole. */
    public record Group(List<? extends BlockEntity> parts, java.util.function.BooleanSupplier working, java.util.function.BooleanSupplier intact) { }

    public static final class Kind {
        private static final List<Kind> ALL = new ArrayList<>();
        public static List<Kind> values() { return List.copyOf(ALL); }

        public static final Kind REACTOR = new Kind(CEMachineSounds.REACTOR_CIRCULATION, .26f); 
                public static final Kind QUARRY = new Kind(CEMachineSounds.QUARRY, .27f);
        public static final Kind COMPRESSOR = new Kind(CEMachineSounds.COMPRESSOR, .55f); public static final Kind AGITATOR = new Kind(CEMachineSounds.AGITATOR, .20f, 16);
        public static final Kind HOT_PROCESS = new Kind(CEMachineSounds.HOT_PROCESS, .22f, 12); public static final Kind FLUID_PROCESS = new Kind(CEMachineSounds.FLUID_PROCESS, .17f, 12);
        public static final Kind BLOWER = new Kind(CEMachineSounds.BLOWER, .22f); public static final Kind FLARE = new Kind(CEMachineSounds.FLARE_ROAR, .65f, 96);
        public static final Kind SUMP_RAIN = new Kind(CEMachineSounds.SUMP_RAIN, .65f, 12);
        
        public static final Kind BOILER = new Kind(CEMachineSounds.BOILER, .22f);
        public static final Kind SHELL_EXCHANGER = new Kind(CEMachineSounds.SHELL_EXCHANGER, .16f, 12);
        public static final Kind PACKED_TOWER = new Kind(CEMachineSounds.PACKED_TOWER, .19f, 12); public static final Kind REACTION_TOWER = new Kind(CEMachineSounds.REACTION_TOWER, .20f, 16);
        public static final Kind VERTICAL_SEPARATOR = new Kind(CEMachineSounds.VERTICAL_SEPARATOR, .17f, 12); public static final Kind SEPARATOR_DRUM = new Kind(CEMachineSounds.SEPARATOR_DRUM, .17f, 12);
        public static final Kind DISTILLATION = new Kind(CEMachineSounds.DISTILLATION, .20f, 20);
        public static final Kind ELECTROLYSIS = new Kind(CEMachineSounds.ELECTROLYSIS, .18f, 6);
        
        public static final Kind GASIFIER = new Kind(CEMachineSounds.GASIFIER, .23f);
        public static final Kind MOTOR_GENERATOR = new Kind(CEMachineSounds.MOTOR_GENERATOR, .23f); public static final Kind FLYWHEEL = new Kind(CEMachineSounds.FLYWHEEL, .20f);
        public static final Kind VACUUM_PUMP = new Kind(CEMachineSounds.VACUUM_PUMP, .17f);
        public static final Kind CENTRIFUGAL = new Kind(CEMachineSounds.CENTRIFUGAL, .28f, 24);
        public static final Kind EXPANDER = new Kind(CEMachineSounds.EXPANDER, .26f, 24);
        public static final Kind FORCED_DRAFT = new Kind(CEMachineSounds.FORCED_DRAFT, .21f);
        public static final Kind CONTACT_COOLER = new Kind(CEMachineSounds.CONTACT_COOLER, .2f, 12);
        public static final Kind SPRAYER = new Kind(CEMachineSounds.SPRAYER, .13f, 12);
        public static final Kind TUBULAR_REACTOR = new Kind(CEMachineSounds.TUBULAR_REACTOR, .2f, 12);
        public static final Kind GAS_HOLDER = new Kind(CEMachineSounds.GAS_HOLDER, .16f, 16); public static final Kind CONSTRUCTOR = new Kind(CEMachineSounds.CONSTRUCTOR, .19f);
        
        public static final Kind PRESSURISED_GAS = new Kind(CEMachineSounds.PRESSURISED_GAS, .03f, 3);
        public static final Kind HIGH_PRESSURE_GAS = new Kind(CEMachineSounds.HIGH_PRESSURE_GAS, .055f, 6);

        public static final Kind NARROW = new Kind(CEMachineSounds.NARROW, .03f, 3);
        public static final Kind LIQUID = new Kind(CEMachineSounds.LIQUID, .15f, 8);

        final Supplier<SoundEvent> event;
        final float volume;
        final int range;
        public Kind(Supplier<SoundEvent> event, float volume) { this(event, volume, MachineSounds.RANGE); }
        public Kind(Supplier<SoundEvent> event, float volume, int range) { this.event = event;this.volume = volume;this.range = range;ALL.add(this); }
    }

    private record Rule<T extends BlockEntity>(Class<T> type, java.util.function.Function<T, Kind> kind) {
        Kind apply(BlockEntity be) { return kind.apply(type.cast(be)); }
    }

    private record Place<T extends BlockEntity>(Class<T> type, java.util.function.Function<T, Vec3> position) {
        Vec3 apply(BlockEntity be) { return position.apply(type.cast(be)); }
    }

    private static final List<Rule<?>> RULES = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<java.util.function.Function<BlockEntity, MachineSoundSource>> GROUPS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<Place<?>> PLACES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** The voice an addon's machine plays; null while it is idle. */
    public static <T extends BlockEntity> void register(Class<T> type, java.util.function.Function<T, Kind> kind) { RULES.add(new Rule<>(type, kind)); }

    /** An addon's multi-part machine: the finder returns its voice (with a Group), or null when this block is not the voice owner or the machine is not formed. */
    public static <T extends BlockEntity> void registerGroup(Class<T> type, java.util.function.Function<T, MachineSoundSource> finder) {
        GROUPS.add(be -> type.isInstance(be) ? finder.apply(type.cast(be)) : null);
    }

    /** Where an addon's machine is heard from when that is not the middle of its block; null keeps the middle. */
    public static <T extends BlockEntity> void registerPosition(Class<T> type, java.util.function.Function<T, Vec3> position) { PLACES.add(new Place<>(type, position)); }

    private static Vec3 place(BlockEntity be) {
        for (var place : PLACES) if (place.type().isInstance(be)) return place.apply(be);
        return null;
    }

    boolean pipe() { return kind == Kind.NARROW || kind == Kind.LIQUID || kind == Kind.PRESSURISED_GAS || kind == Kind.HIGH_PRESSURE_GAS; }

    float compressorRpm() {
        return present(owner) && owner instanceof ReciprocatingCompressorBlockEntity compressor ? shaftRpm(compressor) : 0;
    }

    private static float shaftRpm(ReciprocatingCompressorBlockEntity compressor) {
        if (compressor.connectedSides() == 0) return 0;
        var shaft = compressor.driveShaft();
        return shaft == null ? 0 : Math.abs(shaft.getSpeed());
    }

    private static PipeGasFlow gasFlow(BlockEntity be) {
        return com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(be, PipeGasFlow.TYPE);
    }

    // The controller already owns the blower loop. The cell's single fan owns the water loop,
    // whose sound is positioned at the sump three blocks below the fan.
    private static float sumpFlow(CoolingFanBlockEntity fan) {
        var level = fan.getLevel();
        if (level != null && level.getBlockEntity(fan.getBlockPos().below(3)) instanceof RadiatorBlockEntity tower)
            return tower.openSprayFlowMbPerTick();
        return 0;
    }

    float volume() {
        if (owner instanceof ElectrolysisControllerBlockEntity cell)
            return kind.volume * (.3f + .7f * (float)(cell.amps() / (cell.amps() + 50)));
        if (owner instanceof NarrowBE narrow) return kind.volume * (.4f + .15f * narrow.gasBand());
        if (owner instanceof SmartControlPipeBlockEntity valve)
            return kind.volume * valve.flowRate() * (1.4f - .6f * valve.opening());
        if (kind == Kind.SUMP_RAIN && owner instanceof CoolingFanBlockEntity fan) {
            float flow = sumpFlow(fan);
            return kind.volume * flow / (flow + 10f);
        }
        if (owner instanceof CentrifugalTurbomachineBlockEntity rotor)
            return kind.volume * (.3f + .7f * Math.min(1, rotor.rpm() / 192f)) * (rotor.flow() > 0 ? 1 : .6f);
        if (!pipe()) return kind.volume;
        var flow = gasFlow(owner);
        return kind.volume * (flow == null ? 0 : .34f + .16f * flow.flowBand());
    }

    float pitch() {
        if (owner instanceof ElectrolysisControllerBlockEntity cell)
            return 1.18f + .25f * (float)(cell.amps() / (cell.amps() + 50));
        if (owner instanceof StirredTankBlockEntity tank) return .65f + .55f * Math.min(1, Math.abs(tank.rotationSpeed()) / 256);
        if (owner instanceof NarrowBE narrow) return 1.07f + .07f * narrow.gasBand();
        if (owner instanceof SmartControlPipeBlockEntity valve) return (valve.liquidFlow() ? .55f : .85f) + .45f * (1 - valve.opening());
        if (kind == Kind.LIQUID) return .56f + .05f * gasFlow(owner).flowBand();
        if (owner instanceof CentrifugalTurbomachineBlockEntity rotor)
            return (rotor.expanding() ? 1.05f : .78f) + .85f * Math.min(1, rotor.rpm() / 256f);
        if (owner instanceof ForcedDraftCoolerBlockEntity cooler)
            return .62f + .56f * Math.min(1, cooler.peakFanSpeed() / 256f);
        if (kind == Kind.CONTACT_COOLER) return 1.32f;
        if (kind == Kind.SPRAYER) return 1.45f;
        if (kind == Kind.TUBULAR_REACTOR) return 1.22f;
        if (!pipe()) return 1;
        var flow = gasFlow(owner);
        return flow == null ? 1 : (.75f + .11f * flow.flowBand() + (flow.highPressure() ? .12f : 0));
    }

    static MachineSoundSource find(BlockEntity be) {
        for (var group : GROUPS) {
            var found = group.apply(be);
            if (found != null) return found;
        }
        Kind kind = kind(be);
        if (kind == null) return null;
        Vec3 position = Vec3.atCenterOf(be.getBlockPos());
        var placed = place(be);
        if (placed != null) position = placed;
        else if (kind == Kind.SUMP_RAIN) position = position.add(0, -3, 0);
        else if (be instanceof StirredTankBlockEntity vessel)
            position = Vec3.atLowerCornerOf(be.getBlockPos()).add(vessel.getWidth() / 2d, vessel.getHeight() / 2d, vessel.getWidth() / 2d);
        else if (be instanceof WetProcessBlockEntity clarifier) position = position.add(0, (1 - clarifier.height()) * .5, 0);
        else if (be instanceof ReactionTowerBlockEntity tower) position = position.add(0, (tower.layers() - 1) * .5, 0);
        return new MachineSoundSource(be, kind, position, null);
    }

    boolean active() {
        if (!present(owner)) return false;
        if (group == null) return kind(owner) == kind;
        for (var part : group.parts()) if (!present(part)) return false;
        return group.working().getAsBoolean();
    }
    int range() { return kind.range; }

    boolean intact() {
        return group == null || group.intact().getAsBoolean();
    }

    private static boolean present(BlockEntity be) {
        var level = be.getLevel();
        return !be.isRemoved() && level != null && level.hasChunkAt(be.getBlockPos()) && level.getBlockEntity(be.getBlockPos()) == be;
    }

    private static Kind kind(BlockEntity be) {
        for (var rule : RULES) if (rule.type().isInstance(be)) return rule.apply(be);
        if (be instanceof WetProcessBlockEntity wet) return wet.formed() && wet.getSpeed() != 0 ? Kind.FLUID_PROCESS : null;
        if (be instanceof FlareTipBlockEntity flare) return flare.burning() ? Kind.FLARE : null;
        if (be instanceof HorizontalTankBlockEntity boiler) return boiler.status().equals("running") ? Kind.BOILER : null;
        if (be instanceof StirredTankBlockEntity vessel && !vessel.isController()) return null;
        if (be instanceof ReactorMachineBlockEntity reactor) {
            if (!reactor.formed() || !reactor.running()) return null;
            var exchanger = reactor.exchanger();
            if (exchanger != null) return switch (exchanger) {
                case SHELL -> Kind.SHELL_EXCHANGER;
                case REACTOR -> Kind.TUBULAR_REACTOR;
            };
            return switch (reactor.module()) {
                case PREHEATER -> Kind.HOT_PROCESS;
                case STIRRED -> Kind.AGITATOR;
                case TOWER -> Kind.PACKED_TOWER;
                case NONE -> null;
            };
        }
        if (be instanceof ReactionTowerBlockEntity tower)
            return tower.status().equals("running") && tower.owner() == tower ? (tower.glazed() ? Kind.VERTICAL_SEPARATOR : Kind.REACTION_TOWER) : null;
        if (be instanceof AmmoniaSeparatorBlockEntity drum) return drum.separating() ? Kind.SEPARATOR_DRUM : null;
        if (be instanceof ReciprocatingCompressorBlockEntity compressor)
            return shaftRpm(compressor) > 0 ? Kind.COMPRESSOR : null;
        if (be instanceof CentrifugalTurbomachineBlockEntity machine)
            return machine.rpm() == 0 ? null : machine.expanding() ? Kind.EXPANDER : Kind.CENTRIFUGAL;
        if (be instanceof ForcedDraftCoolerBlockEntity cooler)
            return cooler.owner() == cooler && cooler.activeFans() > 0 ? Kind.FORCED_DRAFT : null;
        if (be instanceof DirectContactCoolerBlockEntity cooler) return cooler.cooling() ? Kind.CONTACT_COOLER : null;
        if (be instanceof AgriculturalSprayerBlockEntity sprayer) return sprayer.spraying() ? Kind.SPRAYER : null;
        if (be instanceof RadiatorBlockEntity radiator)
            return radiator.owner() == radiator && radiator.fanCount() > 0 && radiator.fanRpm() > 0 ? Kind.BLOWER : null;
        if (be instanceof CoolingFanBlockEntity fan)
            return sumpFlow(fan) > 0 ? Kind.SUMP_RAIN : null;
        if (be instanceof FractionatingColumnBlockEntity column)
            return column.isController() && column.running() ? Kind.DISTILLATION : null;
        if (be instanceof ElectrolysisControllerBlockEntity electrolysis) return electrolysis.isMaster() && electrolysis.running() > 0 ? Kind.ELECTROLYSIS : null;
        if (be instanceof GasifierBlockEntity gasifier)
            return gasifier.formed() && (gasifier.status().equals("running") || gasifier.status().equals("preheat")) ? Kind.GASIFIER : null;
        if (be instanceof LargeFlywheelBlockEntity flywheel) return flywheel.displayedRotorRpm() >= 1 ? Kind.FLYWHEEL : null;
        if (be instanceof PumpBlockEntity && be.getBlockState().getBlock() instanceof MaterialPumpBlock) return null;
        if (be instanceof GasHolderBlockEntity holder)
            return holder.formed() && Math.abs(holder.renderedLift(1) - holder.renderedLift(0)) > .001 ? Kind.GAS_HOLDER : null;
        if (be instanceof FacilityConstructorBlockEntity constructor)
            return constructor.state == SchematicannonBlockEntity.State.RUNNING ? Kind.CONSTRUCTOR : null;
        if (be instanceof NarrowBE narrow) return narrow.gasBand() > 0 ? Kind.NARROW : null;
        if (be instanceof SmartControlPipeBlockEntity valve) {
            if (valve.opening() <= 0 || valve.opening() >= .98f || valve.flowRate() <= (valve.liquidFlow() ? .49f : .03f))
                return null;
            return valve.liquidFlow() ? Kind.LIQUID : Kind.PRESSURISED_GAS;
        }
        var flow = gasFlow(be);
        if (flow == null || flow.flowBand() == 0) return null;
        if (flow.liquid()) return Kind.LIQUID;
        return flow.highPressure() ? Kind.HIGH_PRESSURE_GAS : Kind.PRESSURISED_GAS;
    }
}
