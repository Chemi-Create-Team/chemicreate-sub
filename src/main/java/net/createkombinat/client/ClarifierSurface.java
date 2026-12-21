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
    private static final int TOP_RINGS = 12;
    private static final int MILK = 0xc8beb2;
    private static final int TAN = 0xb5aba0;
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
    private record TopPoint(float x, float z, float radius, float cos, float sin, int suspended) {
        static TopPoint of(Point point, float scale, float gradientRadius) {
            float x = point.x * scale, z = point.z * scale;
            double r = Math.hypot(x, z) / gradientRadius;
            double theta = 3 * Math.atan2(point.z, point.x) - 3.25 * Math.PI * r;
            float radius = (float) Math.min(1, r);
            return new TopPoint(x, z, radius, (float) Math.cos(theta), (float) Math.sin(theta),
                blend(MILK, TAN, radius, 255));
        }
    }

    private final Edge[] edges;
    private final TopPoint[] top;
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
        // A common circular radius keeps the gradient independent of the stepped wall.
        float gradientRadius = width / 2f - 1.5625f;
        top = new TopPoint[edges.length * (TOP_RINGS + 1) * 2];
        int index = 0;
        for (Edge edge : edges) {
            for (int ring = 0; ring <= TOP_RINGS; ring++) {
                float scale = (float) ring / TOP_RINGS;
                top[index++] = TopPoint.of(edge.a, scale, gradientRadius);
                top[index++] = TopPoint.of(edge.b, scale, gradientRadius);
            }
        }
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
                 float phase, float angle, int water, float density, int light, int overlay) {
        float rotation = (float) Math.toRadians(angle);
        float u = (float) Math.cos(rotation), v = (float) Math.sin(rotation);
        // The phase advances independently of the scraper and sends the wisps outward.
        float wavePhase = phase;
        float cos = (float) Math.cos(wavePhase), sin = (float) Math.sin(wavePhase);
        for (int edge = 0; edge < top.length; edge += (TOP_RINGS + 1) * 2) {
            for (int ring = 0; ring < TOP_RINGS; ring++) {
                int i = edge + ring * 2;
                topVertex(vc, pose, sprite, top[i], y, cos, sin, u, v, water, density, light, overlay);
                topVertex(vc, pose, sprite, top[i + 2], y, cos, sin, u, v, water, density, light, overlay);
                topVertex(vc, pose, sprite, top[i + 3], y, cos, sin, u, v, water, density, light, overlay);
                topVertex(vc, pose, sprite, top[i + 1], y, cos, sin, u, v, water, density, light, overlay);
            }
        }
    }

    private void topVertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, TopPoint point,
                           float y, float cos, float sin, float u, float v, int water, float density, int light, int overlay) {
        float r = point.radius;
        float wave = point.cos * cos - point.sin * sin;
        float t = Math.clamp((r - .22f) / .78f, 0f, 1f);
        float cloud = 1 - t + 1.55f * t * (1 - t) * wave;
        float opacity = Math.min(1, (1 - r) / .75f);
        int alpha = Math.round(153 + 102 * opacity * density);
        int color = blend(water, point.suspended, Math.clamp(cloud, 0f, 1f) * density, alpha);
        float x = point.x, z = point.z;
        float flowScale = uvScale * (1 - .36f * density * r * (1 - r) * wave);
        float texU = .5f + flowScale * (x * u - z * v), texV = .5f + flowScale * (z * u + x * v);
        vc.addVertex(pose, .5f + x, y, .5f + z).setColor(color).setUv(sprite.getU(texU), sprite.getV(texV))
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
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
