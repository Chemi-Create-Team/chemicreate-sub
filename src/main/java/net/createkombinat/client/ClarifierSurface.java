package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.createkombinat.block.WetProcessStructure;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

final class ClarifierSurface {
    private static final float[] R = {0, .25f, .45f, .65f, 1};
    private static final float[] CLOUD = {1, 1, .72f, .35f, 0};
    private static final int[] ALPHA = {255, 255, 230, 204, 153};
    private static final float[] BED_WAVE = {0, .7f, 1, .6f, 0};
    private static final Map<Integer, ClarifierSurface> SHAPES = new HashMap<>();
    private record Point(float x, float z, float cos, float sin) {
        Point(float x, float z) {
            this(x, z, (float) Math.cos(3 * Math.atan2(z, x)), (float) Math.sin(3 * Math.atan2(z, x)));
        }

        float wave(float phaseCos, float phaseSin) {
            return cos * phaseCos + sin * phaseSin;
        }
    }
    private record Edge(Point a, Point b) { }

    private final Edge[] edges;
    private final float uvScale;

    static ClarifierSurface of(int width) {
        return SHAPES.computeIfAbsent(width, ClarifierSurface::new);
    }

    private ClarifierSurface(int width) {
        uvScale = .98f / width;
        List<Edge> outline = new ArrayList<>();
        int radius = width / 2;
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (!WetProcessStructure.interior(x, z, width)) continue;
            float l = x - .5f, r = x + .5f, n = z - .5f, s = z + .5f;
            if (!WetProcessStructure.interior(x - 1, z, width)) edge(outline, l, n, l, s);
            if (!WetProcessStructure.interior(x + 1, z, width)) edge(outline, r, s, r, n);
            if (!WetProcessStructure.interior(x, z - 1, width)) edge(outline, r, n, l, n);
            if (!WetProcessStructure.interior(x, z + 1, width)) edge(outline, l, s, r, s);
        }
        edges = outline.toArray(Edge[]::new);
    }

    private void edge(List<Edge> outline, float ax, float az, float bx, float bz) {
        // Split exposed edges for at least 32 angular samples, retaining every wall corner.
        Point mid = new Point((ax + bx) / 2, (az + bz) / 2);
        outline.add(new Edge(new Point(ax, az), mid));
        outline.add(new Edge(mid, new Point(bx, bz)));
    }

    void drawBed(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, float y,
                 float amplitude, float phase, int color, int light, int overlay) {
        float cos = (float) Math.cos(phase), sin = (float) Math.sin(phase);
        for (int ring = 0; ring < R.length - 1; ring++) {
            for (Edge edge : edges) {
                bedVertex(vc, pose, sprite, edge.a, ring, y, amplitude, cos, sin, color, light, overlay);
                bedVertex(vc, pose, sprite, edge.a, ring + 1, y, amplitude, cos, sin, color, light, overlay);
                bedVertex(vc, pose, sprite, edge.b, ring + 1, y, amplitude, cos, sin, color, light, overlay);
                bedVertex(vc, pose, sprite, edge.b, ring, y, amplitude, cos, sin, color, light, overlay);
            }
        }
    }

    private void bedVertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point,
                           int ring, float y, float amplitude, float cos, float sin, int color, int light, int overlay) {
        float wave = BED_WAVE[ring] * (.5f + .5f * point.wave(cos, sin));
        float h = y - amplitude * wave;
        int shade = blend(color, 0, .16f * wave, 255);
        vertex(vc, pose, sprite, point, R[ring], h, 1, 0, shade, light, overlay);
    }

    void drawTop(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, float y,
                 float phase, float angle, int water, int slurry, float density, int light, int overlay) {
        float cos = (float) Math.cos(phase), sin = (float) Math.sin(phase);
        float u = (float) Math.cos(Math.toRadians(angle)), v = (float) Math.sin(Math.toRadians(angle));
        int inner = color(water, slurry, 0, density);
        for (int ring = 0; ring < R.length - 1; ring++) {
            int outer = color(water, slurry, ring + 1, density);
            for (Edge edge : edges) {
                topVertex(vc, pose, sprite, edge.a, ring, y, cos, sin, u, v, density, inner, light, overlay);
                topVertex(vc, pose, sprite, edge.a, ring + 1, y, cos, sin, u, v, density, outer, light, overlay);
                topVertex(vc, pose, sprite, edge.b, ring + 1, y, cos, sin, u, v, density, outer, light, overlay);
                topVertex(vc, pose, sprite, edge.b, ring, y, cos, sin, u, v, density, inner, light, overlay);
            }
            inner = outer;
        }
    }

    private void topVertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point,
                           int ring, float y, float cos, float sin, float u, float v, float density, int color, int light, int overlay) {
        // Move the cloudy transition between the fixed opaque core and the fixed outer rings.
        float radius = R[ring] + (ring == 2 ? .045f * density * point.wave(cos, sin) : 0);
        vertex(vc, pose, sprite, point, radius, y, u, v, color, light, overlay);
    }

    private static int color(int water, int slurry, int ring, float density) {
        int alpha = Math.round(153 + (ALPHA[ring] - 153) * density);
        return blend(water, slurry, CLOUD[ring] * density, alpha);
    }

    private static int blend(int water, int slurry, float mix, int alpha) {
        int red = channel(water, slurry, 16, mix);
        int green = channel(water, slurry, 8, mix);
        int blue = channel(water, slurry, 0, mix);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int channel(int water, int slurry, int shift, float mix) {
        int base = water >> shift & 255, suspended = slurry >> shift & 255;
        return Math.round(base + (suspended - base) * mix);
    }

    private void vertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point,
                        float radius, float y, float cos, float sin, int color, int light, int overlay) {
        float x = point.x * radius, z = point.z * radius;
        float u = .5f + uvScale * (x * cos - z * sin), v = .5f + uvScale * (z * cos + x * sin);
        vc.addVertex(pose, .5f + x, y, .5f + z).setColor(color).setUv(sprite.getU(u), sprite.getV(v))
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
