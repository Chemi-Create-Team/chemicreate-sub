package net.createkombinat.safety;

import java.util.Set;
import net.createkombinat.CreateKombinat;
import net.createkombinat.cloud.GasCloudEvent;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CESafety;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Tetraethyl lead, leaded gasoline and their exhaust poison whoever touches, carries or breathes them unless a full hazard suit or a gas mask stands between. */
@EventBusSubscriber(modid = CreateKombinat.MOD_ID)
public final class LeadPoisoning {
    private static final Set<String> LEAD = Set.of("tetraethyl_lead", "leaded_gasoline", "lead_exhaust");
    private static final int EXHAUST_AMOUNT = 50;

    private LeadPoisoning() { }

    public static boolean lead(FluidStack fluid) {
        return !fluid.isEmpty() && LEAD.contains(BuiltInRegistries.FLUID.getKey(fluid.getFluid()).getPath().replace("flowing_", ""));
    }

    /** Strength 1 is contact with the liquid, 0 the exhaust: only the liquid withers. */
    public static void expose(LivingEntity living, int strength) {
        if (living.level().isClientSide || HazardSuit.full(living)) return;
        living.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        living.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160));
        living.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 200));
        if (strength > 0) living.addEffect(new MobEffectInstance(MobEffects.WITHER, 100));
    }

    /** A running engine on leaded gasoline lets out exhaust whenever its tank has dropped since the last check; returns the amount to compare with next time. */
    public static int exhaust(BlockEntity engine, FluidTank tank, int last) {
        var fluid = tank.getFluid();
        int now = fluid.getFluid().isSame(CEProcessFluids.LEADED_GASOLINE.get()) ? fluid.getAmount() : 0;
        if (now < last && engine.getLevel() instanceof ServerLevel level)
            ToxicGas.release(level, engine.getBlockPos().above(), new FluidStack(CEProcessFluids.LEAD_EXHAUST.get(), EXHAUST_AMOUNT));
        return now;
    }

    @SubscribeEvent
    public static void carry(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % 20 != 0) return;
        for (var stack : new net.minecraft.world.item.ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            var fluid = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
            String path = fluid.isEmpty() ? "" : BuiltInRegistries.FLUID.getKey(fluid.getFluid()).getPath();
            if (path.equals("tetraethyl_lead") || path.equals("leaded_gasoline")) {
                expose(player, 1);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void breathe(GasCloudEvent.Sample event) {
        var cloud = event.cloud;
        if (!CEProcessFluids.LEAD_EXHAUST.get().isSame(cloud.content().getFluid())) return;
        for (var living : cloud.level().getEntitiesOfClass(LivingEntity.class, cloud.getBoundingBox(),
                living -> living.isAlive() && cloud.contains(living.getEyePosition()))) {
            var mask = living.getItemBySlot(EquipmentSlot.HEAD);
            if (!mask.is(CESafety.GAS_MASK.get()) || mask.getDamageValue() >= mask.getMaxDamage()) expose(living, 0);
        }
    }
}
