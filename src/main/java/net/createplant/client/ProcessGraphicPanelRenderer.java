package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import java.util.HashMap;
import java.util.Map;
import net.createplant.block.entity.ProcessGraphicPanelBlockEntity;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

/**
 * Draws a whole joined screen from its controller. The frame of reference is the screen: x to the viewer's right, y up, z out of the wall, origin at the controller block's centre.
 * Layers, back to front: dark back, grid, pipe lines, flow pulses, slot frames, rings and LEDs; then the device icons and tags.
 */
public class ProcessGraphicPanelRenderer extends SafeBlockEntityRenderer<ProcessGraphicPanelBlockEntity> {
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int BACK=0x0b1424,GRID=0x16233a,SLOT=0x101a2c,TRACK=0x2a3550,RING=0x4fd1ff,TEXT=0xd8ecff,PIPE_GREY=0x8a8f98,BLINK_TICKS=10;
    private static final int[] LED={0x555c68,0x3ddc6a,0x3a8dff,0xffd23a,0xff3a30};
    private static final float PX=1/16f,SLOT_SIZE=.5f,FACE=-.5f+2*PX+.003f,LAYER=.0015f,LINE=.028f,CARD=.47f,RING_IN=.12f,RING_OUT=.15f,RING_Y=.075f,PULSE=.045f;
    private static final int SEGMENTS=32;
    private final Map<String,Integer> colours=new HashMap<>();
    private final float[] point=new float[2];

    public ProcessGraphicPanelRenderer(BlockEntityRendererProvider.Context context) { }

    @Override public boolean shouldRenderOffScreen(ProcessGraphicPanelBlockEntity be) { return false; }

    @Override public AABB getRenderBoundingBox(ProcessGraphicPanelBlockEntity be) { return be.screenBounds(); }

    @Override protected void renderSafe(ProcessGraphicPanelBlockEntity be,float partialTicks,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (!be.isController()) return;
        var facing=be.getBlockState().getValue(net.createplant.block.ProcessGraphicPanelBlock.FACING);
        float time=be.getLevel().getGameTime()+partialTicks;
        boolean blink=(be.getLevel().getGameTime()/BLINK_TICKS)%2==0;
        float width=be.w,height=be.h;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        // Facing south is the identity (right = +x, out = +z); the other facings turn the frame about the block's centre.
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        var quads=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        float x0=-.5f+PX,y0=-.5f+PX,x1=width-.5f-PX,y1=height-.5f-PX;
        quad(quads,pose,x0,y0,x1,y1,FACE,BACK);
        // The slot grid shrinks about the screen's centre so every card clears the brass frame.
        pose.translate((width-1)/2,(height-1)/2,0);
        float fit=ProcessGraphicPanelBlockEntity.fit(be.w,be.h);
        pose.scale(fit,fit,1);
        pose.translate(-(width-1)/2,-(height-1)/2,0);
        x0=-.5f;y0=-.5f;x1=width-.5f;y1=height-.5f;
        for (int i=0;i<=be.cols();i++) { float x=-.5f+i*SLOT_SIZE;quad(quads,pose,x-.003f,y0,x+.003f,y1,FACE+LAYER,GRID); }
        for (int j=0;j<=be.rows();j++) { float y=-.5f+j*SLOT_SIZE;quad(quads,pose,x0,y-.003f,x1,y+.003f,FACE+LAYER,GRID); }
        for (var edge:be.edges) {
            var from=be.nodes.get(edge.from());var to=be.nodes.get(edge.to());
            int colour=colour(edge.fluid());
            route(quads,pose,from,to,edge.flowing() ? colour : dim(colour));
            if (edge.flowing()) pulses(quads,pose,from,to,edge.flow(),colour,time);
        }
        for (var node:be.nodes) card(quads,pose,node,blink);
        for (var node:be.nodes) icon(be,pose,buffers,node);
        if (be.nodes.isEmpty()) message(pose,buffers,be.required>0 ? Component.translatable("gp.create_refinery_n_reactors.too_small",be.required) : Component.translatable("gp.create_refinery_n_reactors.empty"),(x0+x1)/2,(y0+y1)/2,x1-x0-.2f,.085f,be.required>0 ? 0xff6a60 : 0x7c8aa0);
        pose.popPose();
    }

    private static float cx(ProcessGraphicPanelBlockEntity.GraphNode node) { return -.5f+(node.slotX+.5f)*SLOT_SIZE; }

    private static float cy(ProcessGraphicPanelBlockEntity.GraphNode node) { return -.5f+(node.slotY+.5f)*SLOT_SIZE; }

    /** The fluid's tint, or grey for none; an untinted (white) fluid is drawn pale blue so it still reads on the dark back. */
    private int colour(String fluid) {
        return colours.computeIfAbsent(fluid,id->{
            var type=id.isEmpty() ? net.minecraft.world.level.material.Fluids.EMPTY : BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
            if (type==net.minecraft.world.level.material.Fluids.EMPTY) return PIPE_GREY;
            int rgb=IClientFluidTypeExtensions.of(type).getTintColor()&0xffffff;
            return rgb==0xffffff ? 0xbfd8ee : rgb;
        });
    }

    private static int dim(int rgb) { return ((rgb>>16&255)*11/20)<<16 | ((rgb>>8&255)*11/20)<<8 | (rgb&255)*11/20; }

    private static int bright(int rgb) { return (255+(rgb>>16&255))/2<<16 | (255+(rgb>>8&255))/2<<8 | (255+(rgb&255))/2; }

    /** The line's three legs: out of A sideways to the middle column, along it, then into B. */
    private static void route(VertexConsumer v,PoseStack pose,ProcessGraphicPanelBlockEntity.GraphNode a,ProcessGraphicPanelBlockEntity.GraphNode b,int rgb) {
        float ax=cx(a),ay=cy(a),bx=cx(b),by=cy(b),mx=(ax+bx)/2,h=LINE/2,z=FACE+2*LAYER;
        quad(v,pose,Math.min(ax,mx)-h,ay-h,Math.max(ax,mx)+h,ay+h,z,rgb);
        quad(v,pose,mx-h,Math.min(ay,by)-h,mx+h,Math.max(ay,by)+h,z,rgb);
        quad(v,pose,Math.min(mx,bx)-h,by-h,Math.max(mx,bx)+h,by+h,z,rgb);
    }

    /** Bright squares travelling from A to B; faster and denser with the flow estimate. */
    private void pulses(VertexConsumer v,PoseStack pose,ProcessGraphicPanelBlockEntity.GraphNode a,ProcessGraphicPanelBlockEntity.GraphNode b,int flow,int colour,float time) {
        float load=Math.min(1,flow/(float)SmartControlPipeBlockEntity.BASE_FLOW);
        float speed=flow>0 ? .02f+.08f*load : .04f,spacing=flow>0 ? .5f-.25f*load : .4f;
        float dx=Math.abs(cx(b)-cx(a)),dy=Math.abs(cy(b)-cy(a)),length=dx+dy;
        if (length<1e-4f) return;
        int count=(int)Math.ceil(length/spacing);
        float cycle=count*spacing,shift=(time*speed)%cycle;
        for (int k=0;k<count;k++) {
            float s=(shift+k*spacing)%cycle;
            if (s>length) continue;
            at(a,b,dx,dy,s);
            float h=PULSE/2;
            quad(v,pose,point[0]-h,point[1]-h,point[0]+h,point[1]+h,FACE+3*LAYER,bright(colour));
        }
    }

    /** The point {@code s} along the route A to B, into {@link #point}. */
    private void at(ProcessGraphicPanelBlockEntity.GraphNode a,ProcessGraphicPanelBlockEntity.GraphNode b,float dx,float dy,float s) {
        float ax=cx(a),ay=cy(a),bx=cx(b),by=cy(b),first=dx/2;
        float sx=Math.signum(bx-ax),sy=Math.signum(by-ay);
        if (s<=first) { point[0]=ax+sx*s;point[1]=ay; }
        else if (s<=first+dy) { point[0]=ax+sx*first;point[1]=ay+sy*(s-first); }
        else { point[0]=ax+sx*(first+(s-first-dy));point[1]=by; }
    }

    private void card(VertexConsumer v,PoseStack pose,ProcessGraphicPanelBlockEntity.GraphNode node,boolean blink) {
        float x=cx(node),y=cy(node),h=CARD/2;
        int led=node.led==ProcessGraphicPanelBlockEntity.BLUE && !blink ? LED[ProcessGraphicPanelBlockEntity.GREY] : LED[node.led];
        quad(v,pose,x-h-.012f,y-h-.012f,x+h+.012f,y+h+.012f,FACE+4*LAYER,led);
        quad(v,pose,x-h,y-h,x+h,y+h,FACE+5*LAYER,SLOT);
        quad(v,pose,x+h-.075f,y+h-.075f,x+h-.025f,y+h-.025f,FACE+6*LAYER,led);
        float ry=y+RING_Y;
        arc(v,pose,x,ry,1,TRACK);
        if (!Float.isNaN(node.ring) && node.ring>0) arc(v,pose,x,ry,Math.min(1,node.ring),node.loaded ? RING : PIPE_GREY);
    }

    /** A ring around (x, y) filled clockwise from the top. */
    private static void arc(VertexConsumer v,PoseStack pose,float x,float y,float fraction,int rgb) {
        int n=Math.max(1,Math.round(SEGMENTS*fraction));
        for (int i=0;i<n;i++) {
            double a0=Math.PI/2-2*Math.PI*fraction*i/n,a1=Math.PI/2-2*Math.PI*fraction*(i+1)/n;
            float c0=(float)Math.cos(a0),s0=(float)Math.sin(a0),c1=(float)Math.cos(a1),s1=(float)Math.sin(a1);
            var m=pose.last();
            float z=FACE+6*LAYER;
            vertex(v,m,x+RING_IN*c0,y+RING_IN*s0,z,rgb);vertex(v,m,x+RING_OUT*c0,y+RING_OUT*s0,z,rgb);
            vertex(v,m,x+RING_OUT*c1,y+RING_OUT*s1,z,rgb);vertex(v,m,x+RING_IN*c1,y+RING_IN*s1,z,rgb);
        }
    }

    /** The device's block item flattened into the ring, and its tag below it. */
    private void icon(ProcessGraphicPanelBlockEntity be,PoseStack pose,MultiBufferSource buffers,ProcessGraphicPanelBlockEntity.GraphNode node) {
        float x=cx(node),y=cy(node);
        pose.pushPose();
        pose.translate(x,y+RING_Y,FACE+8*LAYER);
        // FIXED shows a block model from the front, flat as a picture, where GUI would tilt it into the isometric cube.
        pose.scale(.4f,.4f,.002f);
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(node.info.item()),ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,buffers,be.getLevel(),0);
        pose.popPose();
        message(pose,buffers,Component.literal(node.info.tag()),x,y-.155f,CARD-.04f,.13f,node.loaded ? TEXT : PIPE_GREY);
    }

    /** Text centred at (x, y), shrunk to fit {@code maxWidth} and a line height of {@code lineHeight}. */
    private static void message(PoseStack pose,MultiBufferSource buffers,Component text,float x,float y,float maxWidth,float lineHeight,int rgb) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(maxWidth/font.width(text),lineHeight/font.lineHeight);
        pose.pushPose();
        pose.translate(x,y,FACE+9*LAYER);
        pose.scale(scale,-scale,scale);
        font.drawInBatch(text,-font.width(text)/2f,-font.lineHeight/2f,rgb,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void quad(VertexConsumer v,PoseStack pose,float x1,float y1,float x2,float y2,float z,int rgb) {
        var m=pose.last();
        vertex(v,m,x1,y1,z,rgb);vertex(v,m,x2,y1,z,rgb);vertex(v,m,x2,y2,z,rgb);vertex(v,m,x1,y2,z,rgb);
    }

    private static void vertex(VertexConsumer v,PoseStack.Pose m,float x,float y,float z,int rgb) {
        v.addVertex(m,x,y,z).setColor(rgb>>16&255,rgb>>8&255,rgb&255,255).setUv(0,0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m,0,0,1);
    }
}
