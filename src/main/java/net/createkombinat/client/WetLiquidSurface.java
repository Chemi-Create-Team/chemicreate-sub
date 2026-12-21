package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

final class WetLiquidSurface {
    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final WeakHashMap<BlockEntity, Level> LEVELS = new WeakHashMap<>();

    private record Level(float from, float to, long tick) {
        float sample(long now, float partial) {
            float f = Math.clamp((now - tick + partial) / 4f, 0f, 1f);
            return from + (to - from) * f;
        }
    }

    static float level(BlockEntity be, float target, float partial) {
        if (target <= 0) {
            LEVELS.remove(be);
            return 0;
        }
        long now = be.getLevel().getGameTime();
        Level old = LEVELS.get(be);
        if (old == null || old.to != target || old.tick > now) {
            old = new Level(old == null || old.tick > now ? target : old.sample(now, 0), target, now);
            LEVELS.put(be, old);
        }
        return old.sample(now, partial);
    }

    static int tint(FluidStack fluid, int fallback) {
        if (fluid.isEmpty()) return fallback;
        int color = IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid) & 0xffffff;
        return color == 0xffffff ? fallback : color;
    }

    static TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WATER);
    }

    static void quad(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, float x, float z,
                     float y, int color, int light, int overlay) {
        for (int i = 0; i < 4; i++) {
            float u = i >= 2 ? 1 : 0, v = i == 1 || i == 2 ? 1 : 0;
            vertex(vc, pose, sprite, x + u, y, z + v, u, v, color, light, overlay);
        }
    }

    static int composite(int water, int slurry, float alpha) {
        float waterWeight = .4f * (1 - alpha), total = alpha + waterWeight;
        float mix = alpha / total;
        int red = channel(water, slurry, 16, mix);
        int green = channel(water, slurry, 8, mix);
        int blue = channel(water, slurry, 0, mix);
        return Math.round(total * 255) << 24 | red << 16 | green << 8 | blue;
    }

    private static int channel(int water, int slurry, int shift, float mix) {
        int base = water >> shift & 255, suspended = slurry >> shift & 255;
        return Math.round(base + (suspended - base) * mix);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite,
                               float x, float y, float z, float u, float v, int color, int light, int overlay) {
        vc.addVertex(pose, x, y, z).setColor(color).setUv(sprite.getU(u), sprite.getV(v))
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
