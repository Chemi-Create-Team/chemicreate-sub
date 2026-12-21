package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createkombinat.CreateKombinat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

final class ClarifierFeedwell {
    private static final ResourceLocation STEEL = CreateKombinat.location("block/chemical/stainless");
    private static final ResourceLocation BRASS = ResourceLocation.fromNamespaceAndPath("create", "block/brass_block");
    private static final int SIDES = 16;
    private static final float NORMAL_SCALE = .5f / (float) Math.cos(Math.PI / SIDES);
    private static final float[] X = new float[SIDES], Z = new float[SIDES];

    static {
        for (int i = 0; i < SIDES; i++) {
            double angle = (i + .5) * Math.PI * 2 / SIDES;
            X[i] = (float) Math.cos(angle);
            Z[i] = (float) Math.sin(angle);
        }
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, float bottom, float top, int light, int overlay) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var steel = atlas.apply(STEEL);
        var brass = atlas.apply(BRASS);
        var vc = buffers.getBuffer(RenderType.solid());
        var matrix = pose.last();
        float rim = top - 1f / 16, band = rim - 1f / 16;
        // Follow the profile from the underside up the shell, across the lip and down the inner wall.
        strip(vc, matrix, steel, 4, bottom, 14, bottom, 125, light, overlay);
        strip(vc, matrix, steel, 14, bottom, 14, band, 220, light, overlay);
        strip(vc, matrix, brass, 14, band, 14, rim, 255, light, overlay);
        strip(vc, matrix, steel, 14, rim, 15, rim, 135, light, overlay);
        strip(vc, matrix, steel, 15, rim, 15, top, 236, light, overlay);
        strip(vc, matrix, steel, 15, top, 12, top, 255, light, overlay);
        strip(vc, matrix, steel, 12, top, 12, bottom + 1f / 16, 132, light, overlay);
        strip(vc, matrix, steel, 12, bottom + 1f / 16, 4, bottom + 1f / 16, 159, light, overlay);
        strip(vc, matrix, steel, 4, bottom + 1f / 16, 4, bottom, 110, light, overlay);
    }

    private static void strip(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite,
                              int r0, float y0, int r1, float y1, int shade, int light, int overlay) {
        float ny = Integer.signum(r0 - r1), side = Math.signum(y1 - y0);
        float u0 = sprite.getU(.25f), u1 = sprite.getU(.625f);
        float v0 = sprite.getV(.125f), v1 = sprite.getV(.125f + Math.abs(y1 - y0) + Math.abs(r1 - r0) / 16f);
        for (int i = 0; i < SIDES; i++) {
            int j = (i + 1) % SIDES;
            float nx = side * (X[i] + X[j]) * NORMAL_SCALE, nz = side * (Z[i] + Z[j]) * NORMAL_SCALE;
            int value = Math.round(shade * (1 - .14f * Math.abs(side) - .1f * nx + .04f * nz));
            int color = 0xff000000 | value * 0x010101;
            point(vc, pose, i, r0, y0, u0, v1, color, light, overlay, nx, ny, nz);
            point(vc, pose, i, r1, y1, u0, v0, color, light, overlay, nx, ny, nz);
            point(vc, pose, j, r1, y1, u1, v0, color, light, overlay, nx, ny, nz);
            point(vc, pose, j, r0, y0, u1, v1, color, light, overlay, nx, ny, nz);
        }
    }

    private static void point(VertexConsumer vc, PoseStack.Pose pose, int i, int radius, float y, float u, float v,
                              int color, int light, int overlay, float nx, float ny, float nz) {
        vc.addVertex(pose, .5f + X[i] * radius / 16, y, .5f + Z[i] * radius / 16).setColor(color)
            .setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
