package net.createkombinat.narrow;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction.Axis;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector2f;

final class NarrowBeltRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("create", "textures/block/belt_scroll.png");
    private record Track(List<Vector2f> outer, List<Vector2f> inner) {}
    private static final Track[] TRACKS = new Track[32];

    private NarrowBeltRenderer() {}

    static void render(NarrowBE be, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
        for (Axis axis : Axis.values()) {
            int mask = NarrowDrive.mask(be, axis);
            if (mask == 0) continue;
            for (int side = 0; side < 2; side++) {
                int driven = NarrowDrive.assigned(be, axis, side);
                if (driven == 0) continue;
                var shaft = NarrowDrive.shaft(be, axis, side);
                if (shaft == null) continue;
                float phase = AnimationTickHolder.getRenderTime(be.getLevel()) * shaft.getSpeed() / 504f;
                if (axis == Axis.Z) phase = -phase;
                if (driven == 6 || driven == 9) {
                    for (int q = 0; q < 4; q++)
                        if ((driven & 1 << q) != 0) {
                            float depth = (q & 2) == 0 ? 4 : 12;
                            pulley(ms,buffers,shaft,axis,side,depth,light);
                            loop(ms, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), axis, side, 1 << q, depth, phase, light, overlay);
                        }
                } else {
                    float depth = 8;
                    if (Integer.bitCount(driven) == 1) {
                        for (int i = 0; i < NarrowBE.CELLS; i++)
                            if (be.occupied(i) && be.pump(i) && be.mask(i)==NarrowBE.straight(axis)
                                && (driven & 1 << NarrowDrive.quadrant(be.corner(i),axis)) != 0)
                                depth = (be.corner(i) & NarrowBE.axisBit(axis)) == 0 ? 4 : 12;
                    }
                    pulley(ms,buffers,shaft,axis,side,depth,light);
                    loop(ms, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), axis, side, driven, depth, phase, light, overlay);
                }
            }
        }
    }

    private static void pulley(PoseStack ms, MultiBufferSource buffers, KineticBlockEntity shaft,
                               Axis axis, int side, float depth, int light) {
        float[] center = {.5f,.5f,.5f};
        center[axis.ordinal()] = depth/16;
        center[NarrowDrive.column(axis).ordinal()] = side == 0 ? -.5f : 1.5f;
        ms.pushPose();
        ms.translate(center[0],center[1],center[2]);
        if (axis == Axis.X) ms.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
        if (axis == Axis.Z) ms.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
        ms.mulPose(com.mojang.math.Axis.YP.rotation(KineticBlockEntityRenderer.getAngleForBe(shaft,shaft.getBlockPos(),axis)));
        ms.scale(.8f,.5f,.8f);
        ms.translate(-.5,-.5,-.5);
        CachedBuffers.partial(AllPartialModels.BELT_PULLEY,shaft.getBlockState()).light(light)
            .renderInto(ms,buffers.getBuffer(RenderType.solid()));
        ms.popPose();
    }

    private static void loop(PoseStack ms, VertexConsumer vc, Axis axis, int side, int mask,
                             float depth, float phase, int light, int overlay) {
        int key = side * 16 + mask;
        Track track = TRACKS[key];
        if (track == null) TRACKS[key] = track = track(side, mask);
        strip(ms, vc, axis, track.outer(), track.inner(), depth, phase, light, overlay);
    }

    // Wrap the square pump housings and round driver together, with clearance at the corners.
    private static Track track(int side, int mask) {
        var points = new ArrayList<Vector2f>();
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * i / 8;
            points.add(new Vector2f((side == 0 ? -8 : 24) + 3.3f*(float)Math.cos(angle), 8 + 3.3f*(float)Math.sin(angle)));
        }
        for (int q = 0; q < 4; q++) {
            if ((mask & 1 << q) == 0) continue;
            for (int i = 0; i < 4; i++)
                points.add(new Vector2f(((q & 1) == 0 ? 4 : 12) + ((i & 1) == 0 ? -3.1f : 3.1f),
                    ((q & 2) == 0 ? 4 : 12) + ((i & 2) == 0 ? -3.1f : 3.1f)));
        }
        var centers = new ArrayList<Vector2f>();
        var first = points.stream().min(java.util.Comparator.comparingDouble(v -> v.x)).orElseThrow();
        var pivot = first;
        do {
            centers.add(pivot);
            var next = points.get(0);
            for (var candidate : points) {
                float cross = (next.x-pivot.x)*(candidate.y-pivot.y) - (next.y-pivot.y)*(candidate.x-pivot.x);
                if (cross < 0 || cross == 0 && pivot.distanceSquared(candidate) > pivot.distanceSquared(next))
                    next = candidate;
            }
            pivot = next;
        } while (pivot != first);
        var path = new ArrayList<Vector2f>();
        var inner = new ArrayList<Vector2f>();
        for (int i = 0; i < centers.size(); i++) {
            var prev = centers.get((i + centers.size()-1) % centers.size());
            var p = centers.get(i);
            var next = centers.get((i+1) % centers.size());
            double start = Math.atan2(p.y-prev.y,p.x-prev.x)-Math.PI/2;
            double end = Math.atan2(next.y-p.y,next.x-p.x)-Math.PI/2;
            while (end <= start) end += Math.PI*2;
            for (int j = 0; j <= 3; j++) {
                double angle = start + (end-start)*j/3;
                inner.add(new Vector2f(p.x+.22f*(float)Math.cos(angle),p.y+.22f*(float)Math.sin(angle)));
                path.add(new Vector2f(p.x+.86f*(float)Math.cos(angle),p.y+.86f*(float)Math.sin(angle)));
            }
        }
        return new Track(path, inner);
    }

    private static void strip(PoseStack ms, VertexConsumer vc, Axis axis, List<Vector2f> path, List<Vector2f> inner,
                              float depth, float phase, int light, int overlay) {
        float distance = phase - (float)Math.floor(phase);
        for (int i = 0; i < path.size(); i++) {
            var a = path.get(i);
            var b = path.get((i+1)%path.size());
            float length = a.distance(b);
            if (length < .001f) continue;
            float normalX = (b.y-a.y)/length;
            float normalY = (a.x-b.x)/length;
            float travelled = 0;
            while (travelled < length-.0001f) {
                float u = distance - (float)Math.floor(distance);
                float step = Math.min(length-travelled, (1-u)*16);
                if (step < .0001f) { distance = (float)Math.ceil(distance); continue; }
                var from = new Vector2f(a).lerp(b,travelled/length);
                var to = new Vector2f(a).lerp(b,(travelled+step)/length);
                float end = u+step/16;
                vertex(ms,vc,axis,from,depth-3,u,0,normalX,normalY,light,overlay,false);
                vertex(ms,vc,axis,to,depth-3,end,0,normalX,normalY,light,overlay,false);
                vertex(ms,vc,axis,to,depth+3,end,6f/16,normalX,normalY,light,overlay,false);
                vertex(ms,vc,axis,from,depth+3,u,6f/16,normalX,normalY,light,overlay,false);
                var c = inner.get(i);
                var d = inner.get((i+1)%inner.size());
                var startInner = new Vector2f(c).lerp(d,travelled/length);
                var endInner = new Vector2f(c).lerp(d,(travelled+step)/length);
                for (int side = -1; side <= 1; side += 2) {
                    float z = depth+side*3;
                    vertex(ms,vc,axis,from,z,u,0,0,side,light,overlay,true);
                    vertex(ms,vc,axis,to,z,end,0,0,side,light,overlay,true);
                    vertex(ms,vc,axis,endInner,z,end,1f/16,0,side,light,overlay,true);
                    vertex(ms,vc,axis,startInner,z,u,1f/16,0,side,light,overlay,true);
                }
                travelled += step;
                distance += step/16;
            }
        }
    }

    private static void vertex(PoseStack ms, VertexConsumer vc, Axis axis, Vector2f p, float depth,
                               float u, float v, float nx, float ny, int light, int overlay, boolean edge) {
        float[] xyz = new float[3], normal = new float[3];
        xyz[axis.ordinal()] = depth/16;
        xyz[NarrowDrive.column(axis).ordinal()] = p.x/16;
        xyz[NarrowDrive.row(axis).ordinal()] = p.y/16;
        normal[NarrowDrive.column(axis).ordinal()] = nx;
        normal[edge ? axis.ordinal() : NarrowDrive.row(axis).ordinal()] = ny;
        vc.addVertex(ms.last(),xyz[0],xyz[1],xyz[2]).setColor(255,255,255,255).setUv(5f/16+v,u/2)
            .setOverlay(overlay).setLight(light).setNormal(ms.last(),normal[0],normal[1],normal[2]);
    }
}
