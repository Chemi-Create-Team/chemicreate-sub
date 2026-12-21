package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createkombinat.CreateKombinat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;

final class TankShell {
    private static final int SIDES = 16;
    private static final float HALF = (float) Math.tan(Math.PI / SIDES);
    private static final net.minecraft.resources.ResourceLocation CASING = CreateKombinat.location("block/tank_casing");

    static float inside(int diameter) {
        return diameter * .5f - .875f;
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, int diameter, int height, int light, int overlay) {
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CASING);
        var vc = buffers.getBuffer(RenderType.solid());
        float outer = diameter * .5f, inner = inside(diameter);
        for (int i = 0; i < SIDES; i++) {
            var face = new Face(i, pose.last(), vc, sprite, light, overlay);
            face.wall(outer, 0, height, false);
            face.wall(inner, 1, height, true);
            face.band(inner, outer, height, -1, false);
            face.disk(inner, 1, -1, false);
            face.disk(outer, 0, -1, true);
        }
    }

    static void liquid(PoseStack pose, VertexConsumer vc, TextureAtlasSprite sprite, int diameter,
                       float y, int color, int light, int overlay) {
        for (int i = 0; i < SIDES; i++)
            new Face(i, pose.last(), vc, sprite, light, overlay).disk(inside(diameter), y, color, false);
    }

    private static final class Face {
        private final float x, z;
        private final PoseStack.Pose pose;
        private final VertexConsumer vc;
        private final TextureAtlasSprite sprite;
        private final int light, overlay;

        Face(int side, PoseStack.Pose pose, VertexConsumer vc, TextureAtlasSprite sprite, int light, int overlay) {
            double angle = side * Math.PI * 2 / SIDES;
            x = (float) Math.cos(angle);
            z = (float) Math.sin(angle);
            this.pose = pose;
            this.vc = vc;
            this.sprite = sprite;
            this.light = light;
            this.overlay = overlay;
        }

        void wall(float r, int start, int end, boolean inward) {
            int tiles = Math.max(1, Math.round(2 * HALF * r));
            int normal = inward ? -1 : 1;
            int shade = Math.round((.76f + .14f * normal * (z - x)) * 255);
            int color = 0xff000000 | shade * 0x010101;
            for (int j = 0; j < tiles; j++) {
                float a = normal * (2f * j / tiles - 1), b = normal * (2f * (j + 1) / tiles - 1);
                for (int y = start; y < end; y++) {
                    vertex(r, a, y, 0, 1, color, normal, 0);
                    vertex(r, a, y + 1, 0, 0, color, normal, 0);
                    vertex(r, b, y + 1, 1, 0, color, normal, 0);
                    vertex(r, b, y, 1, 1, color, normal, 0);
                }
            }
        }

        void disk(float r, float y, int color, boolean down) {
            int bands = Math.max(1, Math.round(r));
            for (int j = 0; j < bands; j++)
                band(r * j / bands, r * (j + 1) / bands, y, color, down);
        }

        void band(float inner, float outer, float y, int color, boolean down) {
            int tiles = Math.max(1, Math.round(2 * HALF * outer));
            int normal = down ? -1 : 1;
            for (int j = 0; j < tiles; j++) {
                float a = normal * (2f * j / tiles - 1), b = normal * (2f * (j + 1) / tiles - 1);
                vertex(inner, a, y, 0, 0, color, 0, normal);
                vertex(inner, b, y, 1, 0, color, 0, normal);
                vertex(outer, b, y, 1, 1, color, 0, normal);
                vertex(outer, a, y, 0, 1, color, 0, normal);
            }
        }

        void vertex(float r, float t, float y, float u, float v, int color, int radial, int vertical) {
            vc.addVertex(pose, r * (x - z * t * HALF), y, r * (z + x * t * HALF)).setColor(color)
                .setUv(sprite.getU(u), sprite.getV(v)).setOverlay(overlay).setLight(light)
                .setNormal(pose, radial * x, vertical, radial * z);
        }
    }
}
