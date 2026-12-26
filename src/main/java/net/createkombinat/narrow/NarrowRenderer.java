package net.createkombinat.narrow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.content.fluids.FluidFX;
import net.minecraft.world.phys.Vec3;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

public final class NarrowRenderer extends SafeBlockEntityRenderer<NarrowBE> {
    private static PartialModel part(String id) {
        return PartialModel.of(CreateKombinat.location("block/narrow/" + id));
    }
    private record Parts(PartialModel core, PartialModel collar, PartialModel arm, PartialModel flange, PartialModel link) {
        Parts(String prefix) {
            this(part(prefix+"core"),part(prefix+"collar"),part(prefix+"arm"),part(prefix+"flange"),part(prefix+"link"));
        }
    }
    private static final Parts STEEL = new Parts("");
    private static final PartialModel PUMP = part("pump"), WINDOW = part("window");
    static final PartialModel PUMP_DRUM = part("pump_drum");

    private static Parts parts(NarrowBE be, int i) {
        return switch (be.material(i)) {
            case STEEL -> STEEL;
        };
    }

    static int selected(NarrowBE be) {
        var hit=net.minecraft.client.Minecraft.getInstance().hitResult;
        return hit instanceof net.minecraft.world.phys.BlockHitResult block && block.getBlockPos().equals(be.getBlockPos())
            ? NarrowBlock.targeted(be,block.getLocation()) : -1;
    }

    private static org.joml.Vector3f junction(NarrowBE be,int i) {
        int c=be.corner(i);
        return new org.joml.Vector3f((c&1)==0?4:12,(c&2)==0?4:12,(c&4)==0?4:12);
    }

    static void particles(NarrowBE be) {
        var level = be.getLevel();
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        if (camera.getPosition().distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > 32 * 32) return;
        var random = level.random;
        for (int i = 0; i < NarrowBE.CELLS; i++) {
            if (!be.occupied(i)) continue;
            var flow = be.flowing(i);
            int ends = be.outlets(i);
            boolean rim = !flow.isEmpty() && random.nextInt(12) == 0;
            if (!rim && ends == 0) continue;
            var center = Vec3.atLowerCornerOf(be.getBlockPos()).add(new Vec3(junction(be,i)).scale(1d/16));
            for (var face : Direction.values()) {
                if (!NarrowFlow.open(be,i,face)) continue;
                var normal = Vec3.atLowerCornerOf(face.getNormal());
                var end = center.add(normal.scale(be.length(i,face)/16d));
                if ((ends & NarrowBE.bit(face)) != 0 && !be.tanks[i].isEmpty()
                    && random.nextInt(3) == 0 && NarrowFlow.exposed(be,i,face)) {
                    var tip = end.add(normal.scale(.04));
                    level.addParticle(FluidFX.getDrippingParticle(be.tanks[i].getFluid().copyWithAmount(1)),
                        tip.x,tip.y,tip.z,0,0,0);
                }
                if (!rim) continue;
                // Offset just outside the 6px square tube, along one of its four sides.
                var side = face.getAxis().isVertical() ? Direction.EAST : Direction.UP;
                var across = Vec3.atLowerCornerOf(side.getNormal());
                if (random.nextBoolean()) across = normal.cross(across);
                var pos = end.subtract(normal.scale(.1)).add(across.scale(random.nextBoolean() ? .21 : -.21));
                level.addParticle(FluidFX.getFluidParticle(flow),pos.x,pos.y,pos.z,0,.015,0);
                rim = false;
            }
        }
    }

    private static void bridge(NarrowBE be,int i,PoseStack ms,VertexConsumer vc,int light) {
        var start=junction(be,i);
        var delta=junction(be,be.group(i)).sub(start);
        if (delta.lengthSquared()<.01f) return;
        ms.pushPose();
        ms.translate(start.x/16,start.y/16,start.z/16);
        ms.mulPose(new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0,0,1),delta));
        draw(be,ms,vc,light,parts(be,i).link,Direction.SOUTH,0,delta.length()/4);
        ms.popPose();
    }

    public static void init() {}
    public NarrowRenderer(BlockEntityRendererProvider.Context ctx) { }

    private static void draw(NarrowBE be, PoseStack ms, VertexConsumer vc, int light, PartialModel model,
                             Direction d, float start, float scale) {
        ms.pushPose();
        if (d.getAxis() == Direction.Axis.Y) ms.mulPose(Axis.XP.rotationDegrees(-90 * d.getStepY()));
        else ms.mulPose(Axis.YP.rotationDegrees(-d.toYRot()));
        ms.translate(0,0,start/16);
        ms.scale(1,1,scale);
        ms.translate(-.5,-.5,-.5);
        CachedBuffers.partial(model,be.getBlockState()).light(light).renderInto(ms,vc);
        ms.popPose();
    }

    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(NarrowBE be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1);
    }

    @Override protected void renderSafe(NarrowBE be, float partial, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
        NarrowBeltRenderer.render(be, ms, buffers, light, overlay);
        for (int i=0;i < NarrowBE.CELLS;i++) {
            if (!be.occupied(i)) continue;
            var vc = buffers.getBuffer(RenderType.solid());
            if (be.group(i)!=i) bridge(be,i,ms,vc,light);
            int c = be.corner(i);
            if (be.pump(i)) {
                var outlet = NarrowFlow.output(be,i);
                if (outlet == null) continue;
                ms.pushPose();
                var axis = outlet.getAxis();
                ms.translate(axis==Direction.Axis.X?.5:(c&1)==0?.25:.75,
                    axis==Direction.Axis.Y?.5:(c&2)==0?.25:.75,
                    axis==Direction.Axis.Z?.5:(c&4)==0?.25:.75);
                ms.mulPose(outlet.getRotation());
                ms.translate(-.5,-.5,-.5);
                CachedBuffers.partial(PUMP,be.getBlockState()).light(light).renderInto(ms,vc);
                ms.popPose();
                continue;
            }
            ms.pushPose();
            ms.translate((c&1)==0?.25:.75,(c&2)==0?.25:.75,(c&4)==0?.25:.75);
            int mask = be.mask(i);
            boolean joint = mask != NarrowBE.straight(Direction.Axis.X)
                && mask != NarrowBE.straight(Direction.Axis.Y) && mask != NarrowBE.straight(Direction.Axis.Z);
            Direction front = Direction.SOUTH;
            for (var d : Direction.values()) {
                if (!NarrowFlow.open(be,i,d)) continue;
                if ((d.getAxisDirection()==Direction.AxisDirection.POSITIVE) != be.reversed(i)) front=d;
                int length=be.length(i,d);
                float start=3;
                boolean exposed = NarrowFlow.exposed(be,i,d);
                float span = length - start - (exposed ? 1 : 0);
                if (span > 0) draw(be,ms,vc,light,joint ? parts(be,i).collar : parts(be,i).arm,d,start,span/4);
                if (exposed) draw(be,ms,vc,light,parts(be,i).flange,d,length,1);
            }
            if (be.window(i)) {
                draw(be,ms,buffers.getBuffer(RenderType.cutout()),light,WINDOW,front,0,1);
                var fluid = be.tanks[i].isEmpty() ? be.flowing(i) : be.tanks[i].getFluid();
                if (!fluid.isEmpty()) {
                    ms.pushPose();
                    ms.scale(.375f,.375f,.375f);
                    ms.translate(-.5,-.5,-.5);
                    for (var face : new Direction[]{front, front.getOpposite()})
                        com.simibubi.create.foundation.fluid.FluidRenderer.renderFluidStream(fluid, face, .33f, 1, false, buffers, ms, light);
                    ms.popPose();
                }
            } else draw(be,ms,vc,light,parts(be,i).core,front,0,1);
            ms.popPose();
        }
    }
}
