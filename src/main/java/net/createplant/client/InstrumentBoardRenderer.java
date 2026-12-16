package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.createmod.catnip.math.AngleHelper;
import net.createmod.catnip.render.CachedBuffers;
import net.createplant.block.InstrumentBoardBlock;
import net.createplant.block.entity.InstrumentBoardBlockEntity;
import net.createplant.block.entity.InstrumentBoardBlockEntity.GraphNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Draws a whole joined board from its controller with Create's factory gauge parts: one gauge frame per device with its block as the icon, and the gauges' grey
 * connection lines (arrow at the receiving end) between them. The gauges are drawn as if hung on the board's front face, 3 px inside the block.
 */
public class InstrumentBoardRenderer extends SafeBlockEntityRenderer<InstrumentBoardBlockEntity> {
    /** A paler grey than Create's 0x888898: on the board's dark front that one reads as black. */
    private static final int LINE=0xc8c8d4,TEXT=0x7c8aa0,WARN=0xff6a60;
    /** The front face of the board model, measured from the block's centre toward its front. */
    private static final float FRONT=.5f-3/16f;

    public InstrumentBoardRenderer(BlockEntityRendererProvider.Context context) { }

    @Override public boolean shouldRenderOffScreen(InstrumentBoardBlockEntity be) { return false; }

    @Override public AABB getRenderBoundingBox(InstrumentBoardBlockEntity be) { return be.screenBounds(); }

    @Override protected void renderSafe(InstrumentBoardBlockEntity be,float partialTicks,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (!be.isController()) return;
        var state=be.getBlockState();
        var facing=state.getValue(InstrumentBoardBlock.FACING);
        float xRot=(float)(Math.PI/2),yRot=AngleHelper.rad(AngleHelper.horizontalAngle(facing));
        var occupied=new HashSet<Long>();
        for (var node:be.nodes) occupied.add(key(node.slotX,node.slotY));
        pose.pushPose();
        // A wall gauge in the block in front would hang on that block's back face; moved back by 3 px it hangs on the board's front.
        pose.translate(facing.getStepX()*(1-3/16f),0,facing.getStepZ()*(1-3/16f));
        // Plain cutout: with mipmaps the 4 px line sprite fades into its transparent border a few blocks away.
        var cutout=buffers.getBuffer(RenderType.cutout());
        for (var node:be.nodes) {
            CachedBuffers.partial(AllPartialModels.FACTORY_PANEL,state).rotateCentered(yRot,Direction.UP).rotateCentered(xRot,Direction.EAST).rotateCentered((float)Math.PI,Direction.UP)
                .translate(lx(node.slotX),0,lz(node.slotY)).light(light).overlay(overlay).renderInto(pose,cutout);
        }
        for (var edge:be.edges) {
            var from=be.nodes.get(edge.from());var to=be.nodes.get(edge.to());
            var path=path(to,from,occupied);
            float x=0,z=0;
            for (int i=0;i<path.size();i++) {
                var d=path.get(i);
                x+=d.getStepX()*.5f;z+=d.getStepZ()*.5f;
                // Alternate heights keep crossing lines from z-fighting, as Create's own paths do.
                PartialModel part=(i==0 && edge.directed() ? AllPartialModels.FACTORY_PANEL_ARROWS : AllPartialModels.FACTORY_PANEL_LINES).get(d.getOpposite());
                CachedBuffers.partial(part,state).rotateCentered(yRot,Direction.UP).rotateCentered(xRot,Direction.EAST).rotateCentered((float)Math.PI,Direction.UP)
                    .translate(lx(to.slotX)+.25f,0,lz(to.slotY)+.25f).translate(x,(1+d.get2DDataValue()%2*.125f)/512f,z)
                    .color(LINE).light(light).overlay(overlay).renderInto(pose,cutout);
            }
        }
        pose.popPose();
        // The icons and messages in the board's own frame: x to the viewer's right, y up, z out of the front, origin at the controller block's centre.
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        for (var node:be.nodes) {
            if (node.info.item()==net.minecraft.world.item.Items.AIR) continue;
            pose.pushPose();
            pose.translate(-.5f+(node.slotX+.5f)*.5f,-.5f+(node.slotY+.5f)*.5f,FRONT+1.6f/16);
            // FIXED shows a block model from the front, flat as a picture, where GUI would tilt it into the isometric cube.
            pose.scale(.3f,.3f,.01f);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(node.info.item()),ItemDisplayContext.FIXED,light,OverlayTexture.NO_OVERLAY,pose,buffers,be.getLevel(),0);
            pose.popPose();
        }
        if (be.nodes.isEmpty()) message(pose,buffers,be.required>0 ? Component.translatable("gp.create_refinery_n_reactors.too_small",be.required) : Component.translatable("gp.create_refinery_n_reactors.empty"),(be.w-1)/2f,(be.h-1)/2f,be.w-.3f,.085f,be.required>0 ? WARN : TEXT);
        pose.popPose();
    }

    /**
     * The gauge frame's local axes: x grows to the viewer's left by half a block per slot, z grows upward. Slot (0, 0) is the controller's bottom-left slot.
     */
    private static float lx(int slotX) { return (1-slotX)*.5f; }
    private static float lz(int slotY) { return slotY*.5f; }

    private static long key(int x,int y) { return (long)x<<32|(y&0xffffffffL); }

    /**
     * The cells from the receiving gauge {@code to} to the sending gauge {@code from}, as steps in the gauge frame (EAST = left, SOUTH = up). Of the two L-shaped routes the one crossing
     * fewer other gauges is taken; ties go horizontal first.
     */
    static List<Direction> path(GraphNode to,GraphNode from,Set<Long> occupied) {
        List<Direction> best=null;int bestHits=Integer.MAX_VALUE;
        for (boolean horizontalFirst:new boolean[]{true,false}) {
            var steps=new ArrayList<Direction>();
            int dx=from.slotX-to.slotX,dy=from.slotY-to.slotY;
            Direction h=dx>0 ? Direction.WEST : Direction.EAST,v=dy>0 ? Direction.SOUTH : Direction.NORTH;
            for (int leg=0;leg<2;leg++) {
                boolean horizontal=leg==0==horizontalFirst;
                for (int i=0;i<Math.abs(horizontal ? dx : dy);i++) steps.add(horizontal ? h : v);
            }
            int hits=0,x=to.slotX,y=to.slotY;
            for (int i=0;i<steps.size()-1;i++) {
                var d=steps.get(i);
                x-=d.getStepX();y+=d.getStepZ();
                if (occupied.contains(key(x,y))) hits++;
            }
            if (hits<bestHits) { best=steps;bestHits=hits; }
        }
        return best;
    }

    /** Text centred at (x, y) on the front, shrunk to fit {@code maxWidth} and a line height of {@code lineHeight}. */
    private static void message(PoseStack pose,MultiBufferSource buffers,Component text,float x,float y,float maxWidth,float lineHeight,int rgb) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(maxWidth/font.width(text),lineHeight/font.lineHeight);
        pose.pushPose();
        pose.translate(x,y,FRONT+.003f);
        pose.scale(scale,-scale,scale);
        font.drawInBatch(text,-font.width(text)/2f,-font.lineHeight/2f,rgb,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
