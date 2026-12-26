package net.createkombinat.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.createmod.catnip.render.SuperRenderTypeBuffer;
import net.createmod.ponder.api.level.PonderLevel;
import net.createkombinat.CreateKombinat;
import net.createkombinat.cloud.CloudVolume;
import net.createkombinat.cloud.GasCloud;
import net.createkombinat.cloud.GasClouds;
import net.createkombinat.cloud.GroundGasField;
import net.createkombinat.cloud.PipeJet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

public final class GasCloudRenderer extends EntityRenderer<GasCloud> {
    private static final ResourceLocation PLUME_TEXTURE = CreateKombinat.location("textures/entity/gas_plume.png");
    private static final RenderType PLUME_LAYER = RenderType.entityTranslucentEmissive(PLUME_TEXTURE, false);
    private static final RenderType MIST_LAYER = RenderType.entityTranslucentEmissive(CreateKombinat.location("textures/entity/gas_mist.png"), false);
    private static final WeakHashMap<GasCloud, Mist> MISTS = new WeakHashMap<>();
    private static final WeakHashMap<ClientLevel, Map<UUID, GroundDraw>> GROUND = new WeakHashMap<>();

    private static final class GroundDraw {
        final GroundGasField field;
        final int color;
        final boolean tinted;

        GroundDraw(GasCloud source, int color) {
            field = new GroundGasField(source.volume().origin(), source.level().getGameTime());
            this.color = color;
            tinted = source.style().color() != null;
        }
    }

    private static final class Mist {
        private CloudVolume volume;
        private FallingGasMist falling;
        private RisingGasMist plume;
        private float previousCharge, targetCharge, chargeChangedAt;

        private Mist(GasCloud cloud) {
            previousCharge = targetCharge = (float) cloud.charge();
        }

        private FallingGasMist preview(GasCloud cloud, PonderLevel level) {
            if (volume == cloud.volume()) return falling;
            volume = cloud.volume();
            var field = new GroundGasField(volume.origin(), 0);
            var bounds = level.getBounds();
            field.preview(level, volume, pos -> bounds == null || bounds.isInside(pos));
            return falling = new FallingGasMist(field);
        }

        private float charge(float syncedCharge, float time) {
            float charge = Mth.lerp(Mth.clamp((time - chargeChangedAt) / 12, 0, 1), previousCharge, targetCharge);
            if (syncedCharge != targetCharge) {
                previousCharge = charge;
                targetCharge = syncedCharge;
                chargeChangedAt = time;
            }
            return charge;
        }
    }

    public GasCloudRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(GasCloud cloud) {
        return PLUME_TEXTURE;
    }

    @Override public boolean shouldRender(GasCloud cloud, Frustum frustum, double x, double y, double z) {
        return cloud.level() instanceof PonderLevel;
    }

    // Ponder draws into its own buffers without the world's particle engine.
    @Override public void render(GasCloud cloud, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(cloud.level() instanceof PonderLevel)) return;
        var style = cloud.style();
        if (style == null) return;
        var mist = MISTS.computeIfAbsent(cloud, Mist::new);
        float time = cloud.tickCount + partialTick;
        float charge = mist.charge((float) cloud.charge(), time);
        var volume = cloud.volume();
        if (volume.size() == 0 || charge <= 0) return;
        int color = style.particleColor() & 0xffffff;
        var layer = style.ceiling() ? PLUME_LAYER : MIST_LAYER;
        var buffer = buffers.getBuffer(layer);
        var matrix = pose.last();
        var billboard = GasBillboard.facing(matrix, entityRenderDispatcher.cameraOrientation(), true);
        if (style.ceiling()) {
            if (mist.volume != volume) {
                mist.volume = volume;
                mist.plume = new RisingGasMist(volume);
            }
            mist.plume.render(cloud.level(), true, buffer, matrix, billboard, time, charge, 1, color);
        } else {
            var view = new Vector3f(billboard.right()).cross(billboard.up());
            mist.preview(cloud, (PonderLevel) cloud.level()).render(buffer, matrix, null, null, view, time, charge, color,
                (cloud.level().getGameTime() % 24000 + partialTick) / 24000);
        }
        if (buffers instanceof SuperRenderTypeBuffer ponderBuffers) ponderBuffers.draw(layer);
    }

    public interface Motion {
        void kombinat$start(Vec3 flow, int rise, float opacity);
    }

    private static final Long2ByteOpenHashMap OCCLUSION = new Long2ByteOpenHashMap();

    // Stop at full opaque cells only. Windows, partial blocks and the pipe mouth stay visible.
    public static boolean visible(ClientLevel level, Vec3 point) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return visible(level, eye, point, false);
    }

    private static boolean visible(ClientLevel level, Vec3 eye, Vec3 point, boolean batch) {
        return net.minecraft.world.level.BlockGetter.traverseBlocks(eye, point, level, (world, pos) -> {
            if (batch) {
                long key = pos.asLong();
                byte solid = OCCLUSION.get(key);
                if (solid == 0) {
                    solid = (byte) (world.getBlockState(pos).isSolidRender(world, pos) ? 1 : -1);
                    OCCLUSION.put(key, solid);
                }
                return solid > 0 ? Boolean.FALSE : null;
            }
            var state = world.getBlockState(pos);
            return state.isSolidRender(world, pos) ? Boolean.FALSE : null;
        }, world -> Boolean.TRUE);
    }

    private static int jetBudget = 12, visibilityBudget = 32;

    public static void jet(PipeJet jet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || jetBudget == 0) return;
        double distance = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(jet.mouth());
        if (distance > 32 * 32) return;
        var outlet = jet.mouth().relative(jet.face(), .03);
        if (!visible(mc.level, outlet)) return;
        var random = mc.level.random;
        var axis = Vec3.atLowerCornerOf(jet.face().getNormal());
        int count = Math.min(jetBudget, distance > 16 * 16 ? 1 : jet.narrow() ? 3 : 5);
        jetBudget -= count;
        var option = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, jet.color());
        for (int i = 0; i < count; i++) {
            var spread = axis.cross(new Vec3(random.nextDouble() - .5, random.nextDouble() - .5, random.nextDouble() - .5));
            var start = outlet.add(spread.scale(jet.narrow() ? .23 : .4));
            var flow = axis.scale(jet.speed() * (.85 + random.nextDouble() * .3)).add(spread.scale(jet.narrow() ? .035 : .08));
            var particle = mc.particleEngine.createParticle(option, start.x, start.y, start.z, flow.x, flow.y, flow.z);
            if (particle instanceof Motion motion) motion.kombinat$start(flow, jet.buoyancy(), (jet.color() >>> 24) / 255f);
        }
    }

    private static int mixedColor(List<GroundDraw> pooled, GroundDraw source, BlockPos pos, double height, long time) {
        if (pooled.size() == 1 || !source.tinted) return source.color;
        double r = 0, g = 0, b = 0, total = 0;
        for (var draw : pooled) {
            if (!draw.tinted) continue;
            float weight = draw.field.concentration(pos, height, time);
            if (weight <= 0) continue;
            total += weight;
            r += weight * (draw.color >> 16 & 255);
            g += weight * (draw.color >> 8 & 255);
            b += weight * (draw.color & 255);
        }
        return total == 0 ? source.color : (source.color & 0xff000000) | (int) Math.round(r / total) << 16
            | (int) Math.round(g / total) << 8 | (int) Math.round(b / total);
    }

    private static final int MAX_PARTICLES = 12;
    private static final WeakHashMap<CloudVolume, List<BlockPos>> POSITIONS = new WeakHashMap<>();

    public static void tickParticles(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null || minecraft.isPaused()) return;
        var camera = minecraft.gameRenderer.getMainCamera().getPosition();
        var ground = GROUND.computeIfAbsent(level, ignored -> new HashMap<>());
        long time = level.getGameTime();
        jetBudget = MAX_PARTICLES;
        visibilityBudget = 32;
        OCCLUSION.clear();
        int budget = MAX_PARTICLES;
        var rising = new ArrayList<GasCloud>();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof GasCloud cloud) || cloud.charge() <= 0) continue;
            var style = cloud.style();
            if (style == null) continue;
            if (!style.ceiling()) {
                ground.computeIfAbsent(cloud.getUUID(), ignored -> new GroundDraw(cloud, style.particleColor())).field.observeRelease(level, cloud);
                continue;
            }
            if (cloud.volume().bounds().distanceToSqr(camera) <= 32 * 32) rising.add(cloud);
        }
        // Rotate priority so continuous releases cannot starve other visible leaks.
        for (int i = 0; i < rising.size() && budget > MAX_PARTICLES / 2; i++) {
            var cloud = rising.get(Math.floorMod(time + i, rising.size()));
            var style = cloud.style();
            var cells = POSITIONS.computeIfAbsent(cloud.volume(), CloudVolume::positions);
            if (cells.isEmpty()) continue;
            int count = Math.min(budget - MAX_PARTICLES / 2, Math.min(3, 1 + cells.size() / 12));
            for (int sample = 0; sample < count; sample++) {
                var pos = cells.get(level.random.nextInt(cells.size()));
                if (emit(level, camera, pos, .5, .025, style.particleColor(), (float) cloud.charge(), List.of(), null)) budget--;
            }
        }
        var pooled = new ArrayList<GroundDraw>();
        boolean mixed = false;
        int firstColor = -1;
        var iterator = ground.values().iterator();
        while (iterator.hasNext()) {
            var draw = iterator.next();
            int tick = draw.field.time(time);
            draw.field.spread(level, tick, 160);
            if (draw.field.isEmpty()) {
                iterator.remove();
                continue;
            }
            if (draw.tinted) {
                int rgb = draw.color & 0xffffff;
                if (firstColor == -1) firstColor = rgb;
                else if (rgb != firstColor) mixed = true;
            }
            pooled.add(draw);
        }
        for (int i = 0; i < pooled.size() && budget > 0; i++) {
            var draw = pooled.get(Math.floorMod(time + i, pooled.size()));
            int tick = draw.field.time(time);
            int remaining = Math.min(3, budget);
            for (var section : draw.field.sections()) {
                if (section.bounds().distanceToSqr(camera) > 32 * 32) continue;
                var cells = section.particleSamples();
                int stride = Math.max(1, cells.size() / remaining);
                for (int index = level.random.nextInt(stride); index < cells.size(); index += stride) {
                    var cell = cells.get(index);
                    float opacity = cell.opacity(tick);
                    if (opacity <= 0) continue;
                    double height = (cell.floor() + cell.ceiling(opacity)) / 32d;
                    if (emit(level, camera, cell.pos(), height, cell.inFreeFall() ? -.08 : -.01, draw.color, opacity, pooled, mixed ? draw : null)) {
                        budget--;
                        if (--remaining == 0) break;
                    }
                }
                if (remaining == 0) break;
            }
        }
    }

    private static boolean emit(ClientLevel level, Vec3 camera, BlockPos pos, double height, double speed, int color, float opacity,
                                List<GroundDraw> pooled, GroundDraw draw) {
        double distance = pos.distToCenterSqr(camera);
        if (distance > 32 * 32 || level.random.nextFloat() > Math.max(.15f, opacity) * (distance > 16 * 16 ? .25 : 1)) return false;
        var point = new Vec3(pos.getX() + level.random.nextDouble(), pos.getY() + height, pos.getZ() + level.random.nextDouble());
        if (visibilityBudget == 0) return false;
        visibilityBudget--;
        if (!visible(level, camera, point, true)) return false;
        if (draw != null) color = mixedColor(pooled, draw, pos, height, level.getGameTime());
        var option = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, color);
        var particle = Minecraft.getInstance().particleEngine.createParticle(option,
            point.x, point.y, point.z, 0, 0, 0);
        if (particle == null) return false;
        particle.setParticleSpeed(0, speed, 0);
        particle.setLifetime(18);
        if (speed > 0 && particle instanceof Motion motion)
            motion.kombinat$start(new Vec3(0, speed, 0), 1, (color >>> 24) / 255f * opacity);
        return true;
    }

    static void vertex(VertexConsumer buffer, PoseStack.Pose matrix, float x, float y, float z, float u, float v, int color, int alpha) {
        buffer.addVertex(matrix, x, y, z).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0, 1, 0);
    }

    private static GasCloud strongest(Vec3 position) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        var box = AABB.ofSize(position, .002, .002, .002);
        GasCloud strongest = null;
        for (var cloud : GasClouds.in(level, box)) {
            var style = cloud.style();
            if (style != null && style.ceiling() && style.color() != null && cloud.contains(position)
                && (strongest == null || strongest.charge() < cloud.charge())) strongest = cloud;
        }
        return strongest;
    }

    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        var cloud = strongest(event.getCamera().getPosition());
        if (cloud == null || cloud.charge() <= 0) return;
        float depth = (float) cloud.charge();
        int color = cloud.style().color();
        event.setRed(Mth.lerp(depth, event.getRed(), (color >> 16 & 255) / 255f));
        event.setGreen(Mth.lerp(depth, event.getGreen(), (color >> 8 & 255) / 255f));
        event.setBlue(Mth.lerp(depth, event.getBlue(), (color & 255) / 255f));
    }

    public static void fogDistance(ViewportEvent.RenderFog event) {
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        var cloud = strongest(event.getCamera().getPosition());
        if (cloud == null || cloud.charge() <= 0) return;
        float depth = (float) cloud.charge();
        event.setNearPlaneDistance(0);
        event.setFarPlaneDistance(Mth.lerp(depth, 4, 3));
        event.setCanceled(true);
    }
}
