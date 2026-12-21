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
    private static final float[] R = {0, .25f, .65f, 1}, DENSITY = {1, .85f, .35f, 0};
    private static final Map<Integer, ClarifierSurface> SHAPES = new HashMap<>();
    private record Cell(int x, int z) { }
    private record Point(float x, float z) { }
    private record Edge(Point a, Point b) { }

    private final List<Cell> cells = new ArrayList<>();
    private final List<Edge> edges = new ArrayList<>();
    private final float uvScale;

    static ClarifierSurface of(int width) {
        return SHAPES.computeIfAbsent(width, ClarifierSurface::new);
    }

    private ClarifierSurface(int width) {
        uvScale = .98f / width;
        int radius = width / 2;
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (!WetProcessStructure.interior(x, z, width)) continue;
            cells.add(new Cell(x, z));
            float l = x - .5f, r = x + .5f, n = z - .5f, s = z + .5f;
            if (!WetProcessStructure.interior(x - 1, z, width)) edge(l, n, l, s);
            if (!WetProcessStructure.interior(x + 1, z, width)) edge(r, s, r, n);
            if (!WetProcessStructure.interior(x, z - 1, width)) edge(r, n, l, n);
            if (!WetProcessStructure.interior(x, z + 1, width)) edge(l, s, r, s);
        }
    }

    private void edge(float ax, float az, float bx, float bz) {
        // Split exposed edges for at least 32 angular samples, retaining every wall corner.
        Point mid = new Point((ax + bx) / 2, (az + bz) / 2);
        edges.add(new Edge(new Point(ax, az), mid));
        edges.add(new Edge(mid, new Point(bx, bz)));
    }

    void drawBed(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, float y, int color, int light, int overlay) {
        for (Cell cell : cells) WetLiquidSurface.quad(vc, pose, sprite, cell.x, cell.z, y, color, light, overlay);
    }

    void drawTop(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, float y,
                 float degrees, int water, int slurry, float density, int light, int overlay) {
        float cos = (float) Math.cos(Math.toRadians(degrees)), sin = (float) Math.sin(Math.toRadians(degrees));
        int inner = WetLiquidSurface.composite(water, slurry, density * DENSITY[0]);
        for (int ring = 0; ring < R.length - 1; ring++) {
            int outer = WetLiquidSurface.composite(water, slurry, density * DENSITY[ring + 1]);
            for (Edge edge : edges) {
                vertex(vc, pose, sprite, edge.a, R[ring], y, cos, sin, inner, light, overlay);
                vertex(vc, pose, sprite, edge.a, R[ring + 1], y, cos, sin, outer, light, overlay);
                vertex(vc, pose, sprite, edge.b, R[ring + 1], y, cos, sin, outer, light, overlay);
                vertex(vc, pose, sprite, edge.b, R[ring], y, cos, sin, inner, light, overlay);
            }
            inner = outer;
        }
    }

    private void vertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point,
                        float radius, float y, float cos, float sin, int color, int light, int overlay) {
        float x = point.x * radius, z = point.z * radius;
        float u = .5f + uvScale * (x * cos - z * sin), v = .5f + uvScale * (z * cos + x * sin);
        vc.addVertex(pose, .5f + x, y, .5f + z).setColor(color).setUv(sprite.getU(u), sprite.getV(v))
            .setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
