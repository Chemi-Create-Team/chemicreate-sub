package net.createkombinat.safety;

import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CESafety;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class CorrosiveContact {
    public static final ResourceKey<DamageType> HOT_LIQUID = ResourceKey.create(Registries.DAMAGE_TYPE, CreateKombinat.location("hot_process_liquid"));
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, CreateKombinat.location("corrosive_contact"));
    private static final String LAST_HIT = CreateKombinat.MOD_ID + ".corrosive_contact_tick";

    private CorrosiveContact() { }

    public static boolean harmful(FluidState state) {
        if (state.isEmpty()) return false;
        if (!BuiltInRegistries.FLUID.getKey(state.getType()).getNamespace().equals(CreateKombinat.MOD_ID)) return false;
        var properties = FluidHazards.of(new FluidStack(state.getType(), 1));
        return properties.corrosive() && !properties.gas();
    }

    public static void touch(Level level, BlockPos pos, Entity entity, FluidState state) {
        if (level.isClientSide || !(entity instanceof LivingEntity living)
            || (living.tickCount + living.getId()) % 20 != 0) return;
        boolean acid = harmful(state);
        var type = FluidHazards.of(new FluidStack(state.getType(), 1));
        boolean hot = type.kelvin() > 773.15 && !type.gas();
        boolean lead = LeadPoisoning.lead(new FluidStack(state.getType(), 1));
        if (!acid && !hot && !lead) return;
        var box = living.getBoundingBox();
        if (box.maxX <= pos.getX() || box.minX >= pos.getX() + 1
            || box.maxZ <= pos.getZ() || box.minZ >= pos.getZ() + 1
            || box.maxY <= pos.getY() || box.minY >= pos.getY() + state.getHeight(level, pos)) return;
        if (lead) {
            LeadPoisoning.expose(living, 1);
            return;
        }
        var data = living.getPersistentData();
        long now = level.getGameTime();
        if (data.contains(LAST_HIT) && data.getLong(LAST_HIT) == now) return;
        data.putLong(LAST_HIT, now);
        living.hurt(living.damageSources().source(acid ? DAMAGE : net.createkombinat.safety.CorrosiveContact.HOT_LIQUID), 2);
    }

    /** A body in an acid or alkali vessel is burnt until it dies: the effect never expires and milk does not cure it. */
    public static void soak(LivingEntity living, FluidStack fluid) {
        if (LeadPoisoning.lead(fluid)) LeadPoisoning.expose(living, 1);
        if (fluid.isEmpty() || !harmful(fluid.getFluid().defaultFluidState())) return;
        var burn = living.getEffect(CESafety.ACID_BURN);
        if (burn != null && burn.isInfiniteDuration()) return;
        var infinite = new MobEffectInstance(CESafety.ACID_BURN, MobEffectInstance.INFINITE_DURATION, 0);
        infinite.getCures().clear();
        living.addEffect(infinite);
    }
}
