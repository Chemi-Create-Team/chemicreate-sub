package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createkombinat.block.StirredTankBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** Shared cross-sections for the stainless lining, sight tunnels and fluid inside a three-wide tank. */
final class StirredTankInterior {
    static final float FLOOR = StirredTankBlock.DISH_FLOOR_HEIGHT, SHOULDER = StirredTankBlock.DISH_RIM_HEIGHT, CENTRE = 24;
    static final Direction[] WINDOW_FACES = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};
    private static final int SIDES = 32, PER_QUADRANT = SIDES / 4;
    private static final float WINDOW_HALF = 4, SHELL_RADIUS = 22, SHELL_APOTHEM = 24, FLUID_INSET = .06f;
    private static final Ring[] DISH = new Ring[(int) (SHOULDER - FLOOR) + 1];
    private static final float[] ARC = arc();

    static {
        for (int i = 0; i < DISH.length; i++) {
            int y = (int) FLOOR + i;
            float radius = StirredTankBlock.boreRadius(y);
            float slope = i == 0 ? 5 : (StirredTankBlock.boreRadius(y + 1) - StirredTankBlock.boreRadius(y - 1)) / 2;
            if (i == DISH.length - 1) slope = 0;
            var points = new Point[SIDES];
            for (int segment = 0; segment < SIDES; segment++) points[segment] = onBore(radius, segment);
            DISH[i] = new Ring(FLOOR + i, points, slope);
        }
    }

    private StirredTankInterior() { }

    // The bore is a regular octagon with its flat faces towards the tank's sides, measured by its apothem. Each quadrant has eight points:
    // the face's middle, the window notch's half and edge (+/-4 px on the upright wall), the corner at 22.5 degrees, and the next diagonal's middle.
    private static Point onBore(float radius, int segment) {
        int cardinal = ((segment + 4) / PER_QUADRANT) % 4, offset = (segment + 4) % PER_QUADRANT - 4, distance = Math.abs(offset);
        // On the small dish rings the face is narrower than the notch, so the notch points stay on the face.
        double edge = Math.min(Math.atan(WINDOW_HALF / radius), Math.PI / 12);
        double angle = cardinal * Math.PI / 2 + Math.copySign(distance == 0 ? 0 : distance == 1 ? edge / 2 : distance == 2 ? edge : distance == 3 ? Math.PI / 8 : Math.PI / 4, offset);
        double face = Math.round(angle / (Math.PI / 4)) * (Math.PI / 4), reach = radius / Math.cos(angle - face);
        return new Point((float) (reach * Math.cos(angle)), (float) (reach * Math.sin(angle)), (float) Math.cos(face), (float) Math.sin(face));
    }

    private static Ring ring(float y) {
        if (y >= SHOULDER) return DISH[DISH.length - 1];
        int low = Math.max(0, (int) (y - FLOOR));
        float t = y - DISH[low].y();
        if (t <= 0) return DISH[low];
        Ring a = DISH[low], b = DISH[low + 1];
        var points = new Point[SIDES];
        for (int i = 0; i < SIDES; i++) points[i] = a.points()[i].lerp(b.points()[i], t);
        return new Ring(y, points, mix(a.slope(), b.slope(), t));
    }

    static float itemOrbit(float y) {
        float localY = y * 16;
        int low = (int) localY;
        float radius = mix(StirredTankBlock.boreRadius(low), StirredTankBlock.boreRadius(low + 1), localY - low);
        return Math.max(0, radius / 16 - .39f);
    }

    static void lining(PoseStack ms, VertexConsumer vc, int height, int windows, boolean stirred, TextureAtlasSprite steel, TextureAtlasSprite dish, int light, int overlay) {
        float roof = height * 16 - 2;
        for (int layer = 0; layer < height; layer++) {
            int start = layer * 16, end = Math.min(start + 16, (int) roof);
            int sill = start + (layer == 0 ? (int) SHOULDER : 0), lintel = layer == height - 1 ? start + 12 : end;
            int openings = windows >>> (layer * 4) & 15;
            for (int bottom = Math.max(start, (int) FLOOR); bottom < end; ) {
                int top = bottom < SHOULDER ? bottom + 1 : bottom < lintel ? lintel : end;
                int active = bottom >= sill && top <= lintel ? openings : 0;
                Ring lower = ring(bottom), upper = ring(top);
                sleeve(vc, ms, lower, bottom, upper, top, top <= SHOULDER ? dish : steel, -1, active, 0, -1, light, overlay);
                if (active != 0) {
                    for (int side = 0; side < 4; side++) {
                        if ((active & 1 << side) == 0) continue;
                        int first = side * PER_QUADRANT - 2, last = first + 4;
                        Direction face = WINDOW_FACES[side];
                        jamb(vc, ms, lower, upper, bottom, top, first, face, 1, steel, light, overlay);
                        jamb(vc, ms, lower, upper, bottom, top, last, face, -1, steel, light, overlay);
                        if (bottom == sill && (layer == 0 || (windows & 1 << ((layer - 1) * 4 + side)) == 0))
                            ledge(vc, ms, lower, bottom, first, face, 1, steel, light, overlay);
                        if (top == lintel && (layer == height - 1 || (windows & 1 << ((layer + 1) * 4 + side)) == 0))
                            ledge(vc, ms, upper, top, first, face, -1, steel, light, overlay);
                    }
                }
                bottom = top;
            }
        }

        // Close the tiny gaps between the ordinary square hatch's corners and the round bore.
        if (!stirred) {
            Ring lip = ring(roof);
            for (int i = 0; i < SIDES; i++) {
                Point a = lip.at(i), b = lip.at(i + 1);
                horizontal(vc, ms.last(), steel, a, b, b.toSquare(SHELL_RADIUS), a.toSquare(SHELL_RADIUS), roof, 1, light, overlay);
            }
        }
    }

    /** The roof from the bore out to the octagonal shell; its top continues the 3x3 cap sheet, so the roof reads as that top with the bore cut in it. */
    static void boreRoof(PoseStack ms, VertexConsumer vc, int height, TextureAtlasSprite steel, TextureAtlasSprite cap, boolean lid, int light, int overlay) {
        Ring rim = DISH[DISH.length - 1];
        float top = height * 16;
        var pose = ms.last();
        // Corners are the exact intersections of the eight faces, shared by the ring and lid.
        for (int side = 0; side < 8; side++) {
            int i = (side / 2) * PER_QUADRANT + (side % 2 == 0 ? 3 : 5);
            Point a = rim.at(i), b = rim.at(i + (side % 2 == 0 ? 2 : 6));
            Point A = a.scaled(SHELL_APOTHEM / StirredTankBlock.BORE_RADIUS), B = b.scaled(SHELL_APOTHEM / StirredTankBlock.BORE_RADIUS);
            roofFace(vc, pose, cap, a, b, B, A, top, 1, light, overlay);
            roofFace(vc, pose, cap, b, a, A, B, top - 2, -1, light, overlay);
            if (lid) {
                Point hubA = a.scaled(3f / StirredTankBlock.BORE_RADIUS), hubB = b.scaled(3f / StirredTankBlock.BORE_RADIUS);
                roofFace(vc, pose, cap, hubA, hubB, b, a, top, 1, light, overlay);
                roofFace(vc, pose, cap, hubB, hubA, a, b, top - 2, -1, light, overlay);
            } else {
                float dx = b.x() - a.x(), dz = b.z() - a.z();
                float length = (float) Math.hypot(dx, dz);
                // Each lip has a single flat normal, with a pixel-density UV along its true length.
                for (float start = 0; start < length; start += 16) {
                    float end = Math.min(start + 16, length);
                    Point p = a.lerp(b, start / length), q = a.lerp(b, end / length);
                    p = new Point(p.x(), p.z(), dz / length, -dx / length);
                    q = new Point(q.x(), q.z(), dz / length, -dx / length);
                    strip(vc, pose, steel, p, q, p, q, top - 2, top, 0, (end - start) / 16, 0, .125f,
                        0, 0, -1, -1, 0, -1, light, overlay);
                }
            }
        }
    }

    // World-coordinate UVs keep the diagonals in the same 48 px patch as the straight faces.
    private static void roofFace(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite cap,
            Point a, Point b, Point c, Point d, float y, int normal, int light, int overlay) {
        // Sample a straight edge of the sheet along each diagonal facet.
        boolean diagonal = Math.abs(a.x() - b.x()) > .01f && Math.abs(a.z() - b.z()) > .01f;
        for (Point point : new Point[] {a, b, c, d}) {
            float u = diagonal ? (point.x() - point.z()) * .70710678f : point.x();
            float v = diagonal ? (point.x() + point.z()) * .70710678f : point.z();
            vertex(vc, pose, cap, point, y, (16 + CENTRE + u) / 64, (CENTRE + v) / 64,
                0, normal, 0, 0, -1, light, overlay);
        }
    }

    private static void horizontal(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point a, Point b, Point c, Point d,
            float y, int normal, int light, int overlay) {
        flat(vc, pose, sprite, a, y, normal, -1, light, overlay);
        flat(vc, pose, sprite, b, y, normal, -1, light, overlay);
        flat(vc, pose, sprite, c, y, normal, -1, light, overlay);
        flat(vc, pose, sprite, d, y, normal, -1, light, overlay);
    }

    record Leaching(VertexConsumer buffer, float progress, float angle, float dip, SuspensionView field) { }
    private static final float[] SURFACE_RINGS = {0, .25f, .65f, 1};

    static void fluid(FluidStack stack, float bottom, float top, VertexConsumer vc, PoseStack ms, int light, int overlay, Leaching leaching) {
        if (top <= bottom) return;
        bottom *= 16;
        top *= 16;
        var properties = IClientFluidTypeExtensions.of(stack.getFluid());
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var still = atlas.apply(FluidStateVisuals.texture(stack, properties.getStillTexture(stack)));
        var sideTexture = FluidStateVisuals.texture(stack, properties.getFlowingTexture(stack));
        var flowing = sideTexture == null ? still : atlas.apply(sideTexture);
        int color = properties.getTintColor(stack);
        if (!FluidStateVisuals.hasRenderingExtension(stack)) color = FluidStateVisuals.tint(stack, color);
        int luminosity = FluidStateVisuals.luminosity(stack, stack.getFluidType().getLightLevel(stack));
        light = LightTexture.pack(Math.max(LightTexture.block(light), luminosity), LightTexture.sky(light));
        Ring lower = ring(bottom);
        cap(vc, ms, lower, bottom, still, -1, color, light, overlay);
        for (float y = bottom; y < top; ) {
            float next = Math.min(top, y < SHOULDER ? (float) Math.floor(y) + 1 : (float) Math.floor(y / 16 + 1) * 16);
            Ring upper = ring(next);
            sleeve(vc, ms, lower, y, upper, next, flowing, 1, 0, FLUID_INSET, color, light, overlay);
            y = next;
            lower = upper;
        }
        if (leaching == null) cap(vc, ms, lower, top, still, 1, color, light, overlay);
        else leachingCap(leaching, ms.last(), lower, top / 16, color, light, overlay);
    }

    private static void leachingCap(Leaching batch, PoseStack.Pose pose, Ring rim, float y, int color, int light, int overlay) {
        float cos = (float) Math.cos(Math.toRadians(batch.angle)), sin = (float) Math.sin(Math.toRadians(batch.angle));
        var sprite = WetLiquidSurface.sprite();
        for (int band = 1; band < SURFACE_RINGS.length; band++) {
            float inner = SURFACE_RINGS[band - 1], outer = SURFACE_RINGS[band];
            int a = leachColor(color, inner, batch.progress), b = leachColor(color, outer, batch.progress);
            for (int i = 0; i < SIDES; i++) {
                Point left = rim.at(i + 1), right = rim.at(i);
                surfaceVertex(batch, pose, sprite, left, inner, y, cos, sin, a, light, overlay);
                surfaceVertex(batch, pose, sprite, left, outer, y, cos, sin, b, light, overlay);
                surfaceVertex(batch, pose, sprite, right, outer, y, cos, sin, b, light, overlay);
                surfaceVertex(batch, pose, sprite, right, inner, y, cos, sin, a, light, overlay);
            }
        }
    }

    private static int leachColor(int color, float radius, float progress) {
        float alpha = .95f * (1 - progress) * (1 - .4f * radius * progress);
        return WetLiquidSurface.composite(color, 0x876748, alpha);
    }

    private static void surfaceVertex(Leaching batch, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point,
                                      float r, float y, float cos, float sin, int color, int light, int overlay) {
        float x = (point.x - point.nx * FLUID_INSET) * r, z = (point.z - point.nz * FLUID_INSET) * r;
        float u = .5f + (x * cos - z * sin) / 52, v = .5f + (z * cos + x * sin) / 52;
        if (batch.field != null) {
            float density = batch.field.density(x / 24, z / 24);
            color = WetLiquidSurface.composite(color, 0xb5aba0, density * .55f * (1 - batch.progress));
        }
        batch.buffer.addVertex(pose, (CENTRE + x) / 16, y - batch.dip * (1 - r * r), (CENTRE + z) / 16)
            .setColor(color).setUv(sprite.getU(u), sprite.getV(v)).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private static void sleeve(VertexConsumer vc, PoseStack ms, Ring lower, float bottom, Ring upper, float top, TextureAtlasSprite sprite,
            int normal, int windows, float inset, int color, int light, int overlay) {
        var pose = ms.last();
        float v0 = ((float) Math.floor(bottom / 16) * 16 + 16 - top) / 16, v1 = v0 + (top - bottom) / 16;
        float bottomNormal = normal / (float) Math.sqrt(1 + lower.slope() * lower.slope());
        float topNormal = normal / (float) Math.sqrt(1 + upper.slope() * upper.slope());
        for (int i = 0; i < SIDES; i++) {
            int quadrant = (i + 4) / PER_QUADRANT % 4;
            int across = (i + 4) % PER_QUADRANT;
            if (across >= 2 && across < 6 && (windows & 1 << quadrant) != 0) continue;
            float u0 = ARC[i] / 16, u1 = ARC[i + 1] / 16;
            float tile = (float) Math.floor(u0);
            Point a = lower.at(i), b = lower.at(i + 1), A = upper.at(i), B = upper.at(i + 1);
            // Project one sheet across the dished floor so the grain does not converge at the shaft.
            if (normal < 0 && top <= SHOULDER) {
                dishVertex(vc, pose, sprite, A, top, upper.slope(), topNormal, light, overlay);
                dishVertex(vc, pose, sprite, a, bottom, lower.slope(), bottomNormal, light, overlay);
                dishVertex(vc, pose, sprite, b, bottom, lower.slope(), bottomNormal, light, overlay);
                dishVertex(vc, pose, sprite, B, top, upper.slope(), topNormal, light, overlay);
                continue;
            }
            if (u1 > tile + 1) {
                float t = (tile + 1 - u0) / (u1 - u0);
                Point seam = a.lerp(b, t), upperSeam = A.lerp(B, t);
                strip(vc, pose, sprite, a, seam, A, upperSeam, bottom, top, u0 - tile, 1, v0, v1,
                    lower.slope(), upper.slope(), bottomNormal, topNormal, inset, color, light, overlay);
                a = seam;
                A = upperSeam;
                u0 = ++tile;
            }
            strip(vc, pose, sprite, a, b, A, B, bottom, top, u0 - tile, u1 - tile, v0, v1,
                lower.slope(), upper.slope(), bottomNormal, topNormal, inset, color, light, overlay);
        }
    }

    private static void dishVertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite,
            Point p, float y, float slope, float normal, int light, int overlay) {
        float diameter = 2 * StirredTankBlock.BORE_RADIUS;
        vertex(vc, pose, sprite, p, y, .5f + p.x() / diameter, .5f + p.z() / diameter,
            p.nx() * normal, -slope * normal, p.nz() * normal, 0, -1, light, overlay);
    }

    // Texture seams follow the upright wall.
    private static float[] arc() {
        var distances = new float[SIDES + 1];
        for (int i = 1; i <= SIDES; i++) {
            Point a = onBore(StirredTankBlock.BORE_RADIUS, i - 1), b = onBore(StirredTankBlock.BORE_RADIUS, i);
            distances[i] = distances[i - 1] + (float) Math.hypot(b.x() - a.x(), b.z() - a.z());
        }
        return distances;
    }

    private static void strip(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point a, Point b, Point A, Point B,
            float bottom, float top, float u0, float u1, float v0, float v1, float lowerSlope, float upperSlope,
            float lowerNormal, float upperNormal, float inset, int color, int light, int overlay) {
        if (lowerNormal > 0) {
            Point swap = a; a = b; b = swap;
            swap = A; A = B; B = swap;
            float u = u0; u0 = u1; u1 = u;
        }
        vertex(vc, pose, sprite, A, top, u0, v0, A.nx() * upperNormal, -upperSlope * upperNormal, A.nz() * upperNormal, inset, color, light, overlay);
        vertex(vc, pose, sprite, a, bottom, u0, v1, a.nx() * lowerNormal, -lowerSlope * lowerNormal, a.nz() * lowerNormal, inset, color, light, overlay);
        vertex(vc, pose, sprite, b, bottom, u1, v1, b.nx() * lowerNormal, -lowerSlope * lowerNormal, b.nz() * lowerNormal, inset, color, light, overlay);
        vertex(vc, pose, sprite, B, top, u1, v0, B.nx() * upperNormal, -upperSlope * upperNormal, B.nz() * upperNormal, inset, color, light, overlay);
    }

    private static void cap(VertexConsumer vc, PoseStack ms, Ring ring, float y, TextureAtlasSprite sprite, int normal, int color, int light, int overlay) {
        var pose = ms.last();
        Point centre = Point.CENTRE;
        for (int i = 0; i < SIDES; i++) {
            flat(vc, pose, sprite, centre, y, normal, color, light, overlay);
            flat(vc, pose, sprite, ring.at(normal > 0 ? i + 1 : i).inset(FLUID_INSET), y, normal, color, light, overlay);
            flat(vc, pose, sprite, ring.at(normal > 0 ? i : i + 1).inset(FLUID_INSET), y, normal, color, light, overlay);
            flat(vc, pose, sprite, centre, y, normal, color, light, overlay);
        }
    }

    private static void ledge(VertexConsumer vc, PoseStack ms, Ring ring, float y, int first, Direction face, int normal, TextureAtlasSprite sprite, int light, int overlay) {
        var pose = ms.last();
        for (int i = first; i < first + 4; i++) {
            Point a = ring.at(normal > 0 ? i : i + 1), b = ring.at(normal > 0 ? i + 1 : i);
            flat(vc, pose, sprite, a, y, normal, -1, light, overlay);
            flat(vc, pose, sprite, b, y, normal, -1, light, overlay);
            flat(vc, pose, sprite, b.toShell(face), y, normal, -1, light, overlay);
            flat(vc, pose, sprite, a.toShell(face), y, normal, -1, light, overlay);
        }
    }

    private static void jamb(VertexConsumer vc, PoseStack ms, Ring lower, Ring upper, float bottom, float top, int edge,
            Direction face, int inward, TextureAtlasSprite sprite, int light, int overlay) {
        var pose = ms.last();
        Point a = lower.at(edge), A = upper.at(edge), b = a.toShell(face), B = A.toShell(face);
        int nx = -face.getStepZ() * inward, nz = face.getStepX() * inward;
        if (inward < 0) {
            Point swap = a; a = b; b = swap;
            swap = A; A = B; B = swap;
        }
        float v0 = ((float) Math.floor(bottom / 16) * 16 + 16 - top) / 16, v1 = v0 + (top - bottom) / 16;
        vertex(vc, pose, sprite, A, top, tunnelU(A, face), v0, nx, 0, nz, 0, -1, light, overlay);
        vertex(vc, pose, sprite, a, bottom, tunnelU(a, face), v1, nx, 0, nz, 0, -1, light, overlay);
        vertex(vc, pose, sprite, b, bottom, tunnelU(b, face), v1, nx, 0, nz, 0, -1, light, overlay);
        vertex(vc, pose, sprite, B, top, tunnelU(B, face), v0, nx, 0, nz, 0, -1, light, overlay);
    }

    private static float tunnelU(Point point, Direction face) {
        return (SHELL_RADIUS - point.x() * face.getStepX() - point.z() * face.getStepZ()) / 20;
    }

    private static void flat(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point, float y,
            int normal, int color, int light, int overlay) {
        vertex(vc, pose, sprite, point, y, .5f + point.x() / 48, .5f + point.z() / 48, 0, normal, 0, 0, color, light, overlay);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, Point point, float y, float u, float v,
            float nx, float ny, float nz, float inset, int color, int light, int overlay) {
        vc.addVertex(pose, (CENTRE + point.x() - point.nx() * inset) / 16, y / 16, (CENTRE + point.z() - point.nz() * inset) / 16)
            .setColor(color >>> 16 & 255, color >>> 8 & 255, color & 255, color >>> 24)
            .setUv(sprite.getU(u), sprite.getV(v)).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    private record Ring(float y, Point[] points, float slope) {
        Point at(int index) { return points[Math.floorMod(index, SIDES)]; }
    }

    private record Point(float x, float z, float nx, float nz) {
        static final Point CENTRE = new Point(0, 0, 0, 0);
        Point lerp(Point other, float t) { return new Point(mix(x, other.x, t), mix(z, other.z, t), mix(nx, other.nx, t), mix(nz, other.nz, t)); }
        Point toShell(Direction face) { return face.getAxis() == Direction.Axis.X ? new Point(SHELL_RADIUS * face.getStepX(), z, 0, 0) : new Point(x, SHELL_RADIUS * face.getStepZ(), 0, 0); }
        Point toSquare(float radius) { float scale = radius / Math.max(Math.abs(x), Math.abs(z)); return new Point(x * scale, z * scale, 0, 0); }
        Point scaled(float factor) { return new Point(x * factor, z * factor, 0, 0); }
        Point inset(float amount) { return new Point(x - nx * amount, z - nz * amount, nx, nz); }
    }
}
