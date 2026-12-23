package net.createkombinat.narrow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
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
    private static final PartialModel CORE = part("core"), ARM = part("arm"), FLANGE = part("flange"), PUMP = part("pump"), LINK = part("link");
    static int selected(NarrowBE be) {
        var hit=net.minecraft.client.Minecraft.getInstance().hitResult;
        return hit instanceof net.minecraft.world.phys.BlockHitResult block && block.getBlockPos().equals(be.getBlockPos())
            ? NarrowBlock.targeted(be,block.getLocation()) : -1;
    }

    private static org.joml.Vector3f junction(NarrowBE be,int i) {
        int c=be.corner(i);
        var point=new org.joml.Vector3f((c&1)==0?4:12,(c&2)==0?4:12,(c&4)==0?4:12);
        for (var axis:Direction.Axis.values()) if (be.mask(i)==NarrowBE.straight(axis))
            point.setComponent(axis.ordinal(),6+be.group(i)*1.5f);
        return point;
    }

    private static void bridge(NarrowBE be,int i,PoseStack ms,VertexConsumer vc,int light) {
        var start=junction(be,i);
        var delta=junction(be,be.group(i)).sub(start);
        if (delta.lengthSquared()<.01f) return;
        ms.pushPose();
        ms.translate(start.x/16,start.y/16,start.z/16);
        ms.mulPose(new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0,0,1),delta));
        draw(be,ms,vc,light,LINK,Direction.SOUTH,0,delta.length()/4);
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

    @Override protected void renderSafe(NarrowBE be, float partial, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
        var vc = buffers.getBuffer(RenderType.solid());
        var axis = NarrowRegistry.BLOCK.get().getRotationAxis(be.getBlockState());
        boolean driven = false;
        for (int i=0;i<4;i++) {
            if (!be.occupied(i)) continue;
            if (be.group(i)!=i) bridge(be,i,ms,vc,light);
            int c = be.corner(i);
            boolean pump = be.pump(i);
            ms.pushPose();
            ms.translate((c&1)==0?.25:.75,(c&2)==0?.25:.75,(c&4)==0?.25:.75);
            Direction front = Direction.SOUTH;
            for (var d : Direction.values()) {
                if (!NarrowFlow.open(be,i,d)) continue;
                if ((d.getAxisDirection()==Direction.AxisDirection.POSITIVE) != be.reversed(i)) front=d;
                boolean high=(c & 1<<d.getAxis().ordinal())!=0;
                int length=high==(d.getAxisDirection()==Direction.AxisDirection.POSITIVE)?4:12;
                float start=pump?3:2;
                var adjacent = be.getBlockPos().relative(d);
                boolean exposed = be.getLevel().isEmptyBlock(adjacent);
                float span = length - start - (exposed ? 1 : 0);
                if (span > 0) draw(be,ms,vc,light,ARM,d,start,span/4);
                if (exposed) draw(be,ms,vc,light,FLANGE,d,length,1);
            }
            draw(be,ms,vc,light,pump?PUMP:CORE,front,0,1);
            if (pump) {
                driven=true;
                for (var a : Direction.Axis.values()) if (a!=axis) {
                    var d=Direction.fromAxisAndDirection(a,(c & 1<<a.ordinal())==0?Direction.AxisDirection.POSITIVE:Direction.AxisDirection.NEGATIVE);
                    draw(be,ms,vc,light,LINK,d,0,1);
                    ms.translate(d.getStepX()*.25,d.getStepY()*.25,d.getStepZ()*.25);
                }
            }
            ms.popPose();
        }
        if (driven) {
            ms.pushPose();
            ms.translate(.5,.5,.5);
            ms.mulPose(Direction.fromAxisAndDirection(axis,Direction.AxisDirection.POSITIVE).getRotation());
            ms.mulPose(Axis.YP.rotation(KineticBlockEntityRenderer.getAngleForBe(be,be.getBlockPos(),axis)));
            ms.translate(-.5,-.5,-.5);
            CachedBuffers.partial(AllPartialModels.SHAFT,be.getBlockState()).light(light).renderInto(ms,vc);
            ms.popPose();
        }
    }
}
