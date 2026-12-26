package net.createkombinat.registry;

import net.createkombinat.CreateKombinat;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEMachineSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CreateKombinat.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> REACTOR_CIRCULATION = sound("reactor_circulation");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMPRESSOR = sound("compressor");
    public static final DeferredHolder<SoundEvent, SoundEvent> AGITATOR = sound("agitator");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOT_PROCESS = sound("hot_process");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLUID_PROCESS = sound("fluid_process");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOWER = sound("blower");
    public static final DeferredHolder<SoundEvent, SoundEvent> SUMP_RAIN = sound("sump_rain");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARE_ROAR = SOUNDS.register("machine.flare_roar",()->SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.flare_roar"),96));

    public static final DeferredHolder<SoundEvent, SoundEvent> BOILER = sound("boiler");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHELL_EXCHANGER = sound("shell_exchanger");
    public static final DeferredHolder<SoundEvent, SoundEvent> PACKED_TOWER = sound("packed_tower");
    public static final DeferredHolder<SoundEvent, SoundEvent> REACTION_TOWER = sound("reaction_tower");
    public static final DeferredHolder<SoundEvent, SoundEvent> VERTICAL_SEPARATOR = sound("vertical_separator");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEPARATOR_DRUM = sound("separator_drum");
    public static final DeferredHolder<SoundEvent, SoundEvent> DISTILLATION = sound("distillation");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELECTROLYSIS = sound("electrolysis");
    public static final DeferredHolder<SoundEvent, SoundEvent> GASIFIER = sound("gasifier");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOTOR_GENERATOR = sound("motor_generator");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLYWHEEL = sound("flywheel");
    public static final DeferredHolder<SoundEvent, SoundEvent> VACUUM_PUMP = sound("vacuum_pump");
    public static final DeferredHolder<SoundEvent, SoundEvent> CENTRIFUGAL = sound("centrifugal");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXPANDER = sound("expander");
    public static final DeferredHolder<SoundEvent, SoundEvent> FORCED_DRAFT = sound("forced_draft");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPRAYER = sound("sprayer");
    public static final DeferredHolder<SoundEvent, SoundEvent> TUBULAR_REACTOR = sound("tubular_reactor");
    public static final DeferredHolder<SoundEvent, SoundEvent> GAS_HOLDER = sound("gas_holder");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSTRUCTOR = sound("constructor");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRESSURISED_GAS = sound("pressurised_gas");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIGH_PRESSURE_GAS = sound("high_pressure_gas");

    public static final DeferredHolder<SoundEvent, SoundEvent> STRAIN = SOUNDS.register("machine.strain", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.strain"), 16));
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOCK = SOUNDS.register("machine.knock", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.knock"), 24));
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGE = SOUNDS.register("machine.surge", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.surge"), 24));
    public static final DeferredHolder<SoundEvent, SoundEvent> VENT = SOUNDS.register("machine.vent", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.vent"), 24));
    public static final DeferredHolder<SoundEvent, SoundEvent> STEAM_VENT = SOUNDS.register("machine.steam_vent", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.steam_vent"), 16));
    public static final DeferredHolder<SoundEvent, SoundEvent> RELIEF = SOUNDS.register("machine.relief", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.relief"), 40));
    public static final DeferredHolder<SoundEvent, SoundEvent> BURST = SOUNDS.register("machine.burst", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.burst"), 48));
    public static final DeferredHolder<SoundEvent, SoundEvent> NARROW = SOUNDS.register("machine.narrow", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.narrow"), 6));
    public static final DeferredHolder<SoundEvent, SoundEvent> LIQUID = SOUNDS.register("machine.liquid", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.liquid"), 8));
    public static final DeferredHolder<SoundEvent, SoundEvent> VALVE = SOUNDS.register("machine.valve", () -> SoundEvent.createFixedRangeEvent(CreateKombinat.location("machine.valve"), 8));

    private CEMachineSounds() { }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register("machine." + name, () -> SoundEvent.createVariableRangeEvent(CreateKombinat.location("machine." + name)));
    }

    public static void register(IEventBus bus) { SOUNDS.register(bus); }
}
