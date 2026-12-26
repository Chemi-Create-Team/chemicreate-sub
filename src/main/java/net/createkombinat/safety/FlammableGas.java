package net.createkombinat.safety;

import java.util.Set;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.transport.TransportConfig;
import net.createkombinat.cloud.CloudVolume;
import net.createkombinat.cloud.GasCloud;
import net.createkombinat.cloud.GasCloudEvent;
import net.createkombinat.cloud.GasClouds;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

/** Burning gas clouds: which gases burn, what lights them, and the explosion when they do. */
@EventBusSubscriber(modid=CreateKombinat.MOD_ID)
public final class FlammableGas {
    private static final String TAG=CreateKombinat.MOD_ID+".flammable_gas",CONTENTS="FlammableContents",SETTLED="FlammableSettled";
    private static final Set<String> FUELS=Set.of("hydrogen_gas","pressurised_hydrogen","compressed_hydrogen","carbon_monoxide",
        "ethylene","propylene","ammonia_gas","vinyl_chloride","hydrogen_sulfide","hot_olefins","cooled_olefins",
        "pressurised_carbon_monoxide","ft_offgas","butadiene");

    static final Set<String> SOLVENTS = Set.of("methanol", "acetone", "benzene", "ethylbenzene", "toluene", "xylene", "ethanol");

    private FlammableGas() { }

    public static boolean fuel(FluidStack fluid) {
        if (fluid.isEmpty() || !net.createkombinat.thermal.FluidState.gas(fluid)) return false;
        if (net.createkombinat.mixture.MixtureHelper.isMixture(fluid)) return net.createkombinat.mixture.MixtureHelper.partsOrNone(fluid).stream().anyMatch(FlammableGas::fuel);
        if (net.createkombinat.chemistry.WasteGas.contaminated(fluid)) return (net.createkombinat.chemistry.WasteGas.of(fluid).hazards()&net.createkombinat.chemistry.WasteGas.FUEL)!=0;
        var id=BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        String path=id.getPath().replace("flowing_","");
        return id.getNamespace().equals(CreateKombinat.MOD_ID) && (FUELS.contains(path) || SOLVENTS.contains(path))
            || id.getNamespace().equals("createdieselgenerators") && path.equals("ethanol");
    }
    public static boolean cloud(AreaEffectCloud cloud) { return cloud.getTags().contains(TAG); }
    public static FluidStack contents(AreaEffectCloud cloud) {
        return cloud.level() instanceof ServerLevel level ? FluidStack.parseOptional(level.registryAccess(),cloud.getPersistentData().getCompound(CONTENTS)) : FluidStack.EMPTY;
    }
    private static void store(AreaEffectCloud cloud,FluidStack fluid) {
        cloud.getPersistentData().put(CONTENTS,fluid.save(cloud.level().registryAccess()));
        cloud.getPersistentData().putInt(SETTLED,cloud.tickCount);
    }
    private static void settle(AreaEffectCloud cloud) {
        var fluid=contents(cloud);int previous=cloud.getPersistentData().getInt(SETTLED);
        int life=Math.max(1,cloud.getDuration()-previous),left=Math.max(0,cloud.getDuration()-cloud.tickCount);
        if (!fluid.isEmpty() && cloud.tickCount>previous) {
            int amount=(int)((long)fluid.getAmount()*left/life);
            if (amount<=0) { cloud.discard();return; }
            store(cloud,fluid.copyWithAmount(amount));
        }
    }
    public static boolean ignition(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)
            || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH) || state.getFluidState().is(FluidTags.LAVA)
            || state.is(BlockTags.CAMPFIRES) && state.getValue(BlockStateProperties.LIT)
            || state.getBlock() instanceof BlazeBurnerBlock && state.getValue(BlazeBurnerBlock.HEAT_LEVEL).isAtLeast(BlazeBurnerBlock.HeatLevel.SMOULDERING)
            || state.is(net.createkombinat.registry.CEFlare.TIP.get()) && state.getValue(net.createkombinat.block.FlareTipBlock.PILOT);
    }
    /** Each second a burning cloud looks for a flame in or beside it, and for a burning creature inside it. */
    @SubscribeEvent
    public static void sample(GasCloudEvent.Sample event) {
        var cloud=event.cloud;
        if (cloud.inert() || !fuel(cloud.content()) || !(cloud.level() instanceof ServerLevel level)) return;
        var at=new BlockPos.MutableBlockPos();
        for (var pos:cloud.volume().positions()) {
            if (level.hasChunkAt(pos) && ignition(level.getBlockState(pos))) { ignite(cloud);return; }
            for (var side:Direction.values()) {
                at.setWithOffset(pos,side);
                if (!cloud.contains(at) && level.hasChunkAt(at) && ignition(level.getBlockState(at))) { ignite(cloud);return; }
            }
        }
        if (!level.getEntitiesOfClass(LivingEntity.class,cloud.getBoundingBox(),living->living.isOnFire() && cloud.contains(living.position())).isEmpty()) ignite(cloud);
    }

    private static boolean hydrogen(FluidStack gas) {
        if (gas.isEmpty()) return false;
        var id=BuiltInRegistries.FLUID.getKey(gas.getFluid());
        return id.getNamespace().equals(CreateKombinat.MOD_ID) && switch (id.getPath().replace("flowing_","")) {
            case "hydrogen_gas","pressurised_hydrogen","compressed_hydrogen" -> true;
            default -> false;
        };
    }

    private static java.util.List<BlockPos> cells(GasCloud cloud) {
        return cloud.volume().size()==0 ? java.util.List.of(cloud.blockPosition()) : cloud.volume().positions();
    }

    private static void propagate(ServerLevel level,GasCloud source,java.util.List<BlockPos> cells) {
        for (var next:GasClouds.in(level,source.getBoundingBox().inflate(3))) {
            if (next==source || next.inert() || !hydrogen(next.content())) continue;
            var nearby=next.getBoundingBox().inflate(3);
            var targets=cells(next);
            search:
            for (var pos:cells) {
                if (!nearby.contains(Vec3.atCenterOf(pos))) continue;
                for (var target:targets) {
                    if (pos.distSqr(target)>9) continue;
                    next.queueIgnition(level.getGameTime()+1);
                    break search;
                }
            }
        }
    }

    public static void ignite(GasCloud cloud) {
        if (!(cloud.level() instanceof ServerLevel level) || !cloud.isAlive() || cloud.inert()) return;
        var gas=cloud.content();var cells=cells(cloud);
        if (hydrogen(gas) && TransportConfig.GAS_EXPLOSIONS.get()) {
            propagate(level,cloud,cells);
            cloud.discard();
            // Split a merged release across occupied cells without multiplying the fuel.
            var centres=new java.util.ArrayList<BlockPos>();
            centres.add(cells.getFirst());
            int limit=Math.min(6,1+gas.getAmount()/1000);
            for (var pos:cells) {
                if (centres.size()>=limit) break;
                if (centres.stream().allMatch(other->other.distSqr(pos)>=16)) centres.add(pos);
            }
            int remaining=gas.getAmount();
            for (int i=0;i<centres.size();i++) {
                int share=remaining/(centres.size()-i);
                explode(level,Vec3.atCenterOf(centres.get(i)),gas.copyWithAmount(share));
                remaining-=share;
            }
            return;
        }
        double x=0,y=0,z=0;
        for (var pos:cells) { x+=pos.getX()+.5;y+=pos.getY()+.5;z+=pos.getZ()+.5; }
        int count=Math.max(1,cells.size());
        var at=cells.isEmpty() ? cloud.position() : new net.minecraft.world.phys.Vec3(x/count,y/count,z/count);
        cloud.discard();
        if (gas.isEmpty()) return;
        explode(level,at,gas);
    }

    private static void explode(ServerLevel level,net.minecraft.world.phys.Vec3 at,FluidStack gas) {
        int amount=gas.getAmount();
        float radius=(float)Math.clamp(2*Math.cbrt(amount/1000d),1,12);
        if (TransportConfig.GAS_EXPLOSIONS.get()) {
            boolean confined=CloudVolume.confined(level,BlockPos.containing(at));
            level.explode(null,at.x,at.y,at.z,radius,confined,
                confined ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
            boolean hydrogen=BuiltInRegistries.FLUID.getKey(gas.getFluid()).getPath().contains("hydrogen")
                && !BuiltInRegistries.FLUID.getKey(gas.getFluid()).getPath().contains("sulfide");
            int count=Math.min(56, 12 + (int)(radius * 7));
            level.sendParticles(ParticleTypes.FLASH,at.x,at.y,at.z,1,0,0,0,0);
            level.sendParticles(hydrogen ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                at.x,at.y,at.z,count,radius*.23,radius*.12,radius*.23,hydrogen ? .24 : .12);
            level.sendParticles(hydrogen ? ParticleTypes.CLOUD : ParticleTypes.LARGE_SMOKE,
                at.x,at.y+radius*.4,at.z,count/2,radius*.32,radius*.22,radius*.32,.06);
        }
        else level.sendParticles(ParticleTypes.FLAME,at.x,at.y,at.z,24,1,1,1,.02);
    }

    /** Clouds from before the gas cloud entity keep burning by their old rule until they fade. */
    @SubscribeEvent
    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AreaEffectCloud cloud) || !(cloud.level() instanceof ServerLevel level)
            || !cloud(cloud) || Math.floorMod(cloud.tickCount+cloud.getId(),10)!=0) return;
        settle(cloud);if (!cloud.isAlive()) return;
        int radius=(int)Math.ceil(cloud.getRadius());BlockPos centre=cloud.blockPosition();
        boolean lit=cloud.isOnFire();
        for (int x=-radius;x<=radius && !lit;x++) for (int z=-radius;z<=radius && !lit;z++) {
            if (x*x+z*z>(cloud.getRadius()+.5)*(cloud.getRadius()+.5)) continue;
            for (int y=-1;y<=2;y++) {
                var at=centre.offset(x,y,z);
                if (level.hasChunkAt(at) && ignition(level.getBlockState(at))) { lit=true;break; }
            }
        }
        if (lit) ignite(cloud);
    }
    public static void ignite(AreaEffectCloud cloud) {
        if (!(cloud.level() instanceof ServerLevel level) || !cloud(cloud) || !cloud.isAlive()) return;
        var gas=contents(cloud);var at=cloud.position();cloud.discard();
        if (!gas.isEmpty()) explode(level,at,gas);
    }
}
