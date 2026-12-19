package net.createkombinat.item;

import net.createkombinat.registry.CEFluidBottles;
import net.createkombinat.registry.PlantFluid;
import net.createkombinat.safety.CorrosiveContact;
import net.createkombinat.safety.HazardSuit;
import net.createkombinat.safety.LeadPoisoning;
import net.createkombinat.safety.ToxicGas;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/** A thrown splash fluid bottle: it breaks where it lands and lets its 250 mB out there. */
public final class ThrownFluidBottle extends ThrowableItemProjectile {
    public static final double RADIUS=4;
    public ThrownFluidBottle(EntityType<? extends ThrownFluidBottle> type,Level level) { super(type,level); }
    public ThrownFluidBottle(Level level,LivingEntity owner) { super(CEFluidBottles.THROWN_FLUID_BOTTLE.get(),owner,level); }
    @Override protected Item getDefaultItem() { return CEFluidBottles.SPLASH_FLUID_BOTTLE.get(); }
    @Override protected double getDefaultGravity() { return .05; }
    @Override protected void onHit(HitResult result) {
        super.onHit(result);
        if(level() instanceof ServerLevel server) {
            splash(server,position(),FluidBottleHandler.contents(getItem()));
            discard();
        }
    }

    /** A gas makes a cloud as a released bucket does; a liquid splashes the living things within four blocks: an acid corrodes, a hot liquid scalds and one as hot as lava sets them alight, and lead poisons. */
    public static void splash(ServerLevel level,Vec3 at,FluidStack fluid) {
        var pos=BlockPos.containing(at);
        level.levelEvent(2002,pos,color(fluid));
        if(fluid.isEmpty())return;
        var hazards=FluidHazards.of(fluid);
        if(hazards.gas()) {ToxicGas.release(level,pos,fluid);return;}
        boolean acid=hazards.corrosive(), hot=hazards.kelvin()>373.15, burning=hazards.kelvin()>773.15, lead=LeadPoisoning.lead(fluid);
        if(!acid && !hot && !lead)return;
        for(var living:level.getEntitiesOfClass(LivingEntity.class,new AABB(pos).inflate(RADIUS,2,RADIUS))) {
            double distance=living.distanceToSqr(at);
            if(distance>=RADIUS*RADIUS)continue;
            float near=(float)(1-Math.sqrt(distance)/RADIUS);
            if(acid)living.hurt(living.damageSources().source(CorrosiveContact.DAMAGE),Math.max(1,6*near));
            if(hot)living.hurt(living.damageSources().source(HazardSuit.HOT_LIQUID),Math.max(1,4*near));
            if(burning)living.igniteForSeconds(4);
            if(lead)LeadPoisoning.expose(living,1);
        }
    }

    private static int color(FluidStack fluid) {
        if(fluid.isEmpty())return 0x385DC6;
        int color=PlantFluid.color(fluid.getFluid());
        if(color!=-1)return color&0xFFFFFF;
        var map=fluid.getFluid().defaultFluidState().createLegacyBlock().getMapColor(EmptyBlockGetter.INSTANCE,BlockPos.ZERO);
        return map==MapColor.NONE ? 0x385DC6 : map.col;
    }
}
