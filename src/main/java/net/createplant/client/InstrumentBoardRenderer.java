package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.createplant.CreatePlant;
import net.createplant.block.InstrumentBoardBlock;
import net.createplant.block.entity.InstrumentBoardBlockEntity;
import net.createplant.block.entity.InstrumentBoardBlockEntity.GraphNode;
import net.createplant.dcs.GraphicLayout;
import net.createplant.dcs.NixieText;
import net.createplant.thermal.FluidMaterials;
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
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import org.joml.Matrix4f;

/**
 * Draws a whole joined board from its controller: one mini nixie tube per device spelling its DCS tag (with goggles its measured value), lit and blinking by
 * its state with a status lamp, and glowing lines between them coloured by fluid, with flow pulses running toward the receiving tube, an arrow at that end
 * and a hop where a line runs over another.
 */
public class InstrumentBoardRenderer extends SafeBlockEntityRenderer<InstrumentBoardBlockEntity> {
    private static final int TEXT=0x7c8aa0,WARN=0xff6a60,STOPPED=0x6a6a72,LIQUID=0x3ee0ff,GAS=0xf5f0b0,BRASS=0x7a5a24;
    /** The front face of the board model, measured from the block's centre toward its front. */
    private static final float FRONT=.5f-3/16f;
    /** The tube's half size and how far its glass stands out of the board; the line width. */
    private static final float TW=.235f,TH=.19f,TD=1.5f/16,LW=1/16f;
    private static final ResourceLocation FACE=ResourceLocation.fromNamespaceAndPath(CreatePlant.MOD_ID,"textures/block/dcs/nixie_gauge.png"),
        NIXIE=ResourceLocation.fromNamespaceAndPath(CreatePlant.MOD_ID,"nixie");

    public InstrumentBoardRenderer(BlockEntityRendererProvider.Context context) { }

    @Override public boolean shouldRenderOffScreen(InstrumentBoardBlockEntity be) { return false; }

    @Override public AABB getRenderBoundingBox(InstrumentBoardBlockEntity be) { return be.screenBounds(); }

    @Override protected void renderSafe(InstrumentBoardBlockEntity be,float partialTicks,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (!be.isController()) return;
        var facing=be.getBlockState().getValue(InstrumentBoardBlock.FACING);
        var mc=Minecraft.getInstance();
        long tick=be.getLevel()==null ? 0 : be.getLevel().getGameTime();
        float time=(tick+partialTicks)/20f;
        boolean goggles=mc.player!=null && GogglesItem.isWearingGoggles(mc.player);
        // The board's own frame: x to the viewer's right, y up, z out of the front, origin at the controller block's centre.
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        var m=pose.last().pose();
        var glow=buffers.getBuffer(RenderType.debugQuads());
        var routes=routes(be);
        var hops=GraphicLayout.crossings(routes);
        for (int e=0;e<be.edges.size();e++) {
            var edge=be.edges.get(e);
            int rgb=edge.flowing() ? fluidColor(edge.fluid()) : STOPPED;
            // From the sending tube to the receiving one, with a half-circle hop over each crossing.
            var pts=points(routes.get(e),hops.get(e));
            float z=FRONT+.002f+e%4*.0004f;
            for (int i=0;i+3<pts.size();i+=2) segment(glow,m,pts.get(i),pts.get(i+1),pts.get(i+2),pts.get(i+3),LW/2,z,rgb,255);
            if (edge.directed() && pts.size()>=4) {
                int n=pts.size();
                float tx=pts.get(n-2),ty=pts.get(n-1),dx=Math.signum(tx-pts.get(n-4)),dy=Math.signum(ty-pts.get(n-3));
                // The tip touches the tube's rim.
                float px=tx-dx*(TW+.005f),py=ty-dy*(TH+.005f);
                if (dx!=0) py=ty; else px=tx;
                arrow(glow,m,px,py,dx,dy,z+.001f,rgb);
            }
            if (edge.flowing()) pulses(glow,m,pts,time*(.6f+Math.min(edge.flow(),200)/200f*1.4f),z+.0015f,rgb);
        }
        for (var node:be.nodes) tube(node,pose,buffers,light,goggles,tick,time);
        if (be.nodes.isEmpty()) message(pose,buffers,be.required>0 ? Component.translatable("gp.create_refinery_n_reactors.too_small",be.required) : Component.translatable("gp.create_refinery_n_reactors.empty"),(be.w-1)/2f,(be.h-1)/2f,be.w-.3f,.085f,be.required>0 ? WARN : TEXT);
        pose.popPose();
    }

    private static float cx(int slotX) { return -.5f+(slotX+.5f)*.5f; }
    private static float cy(int slotY) { return -.5f+(slotY+.5f)*.5f; }

    /** One mini nixie tube: brass-rimmed glass standing out of the board, the glowing text, the glow behind it and the status lamp. */
    private static void tube(GraphNode node,PoseStack pose,MultiBufferSource buffers,int light,boolean goggles,long tick,float time) {
        var m=pose.last().pose();
        float x=cx(node.slotX),y=cy(node.slotY),z=FRONT+TD;
        var face=buffers.getBuffer(RenderType.entityCutoutNoCull(FACE));
        var normal=pose.last();
        face.addVertex(m,x-TW,y-TH,z).setColor(-1).setUv(0,1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal,0,0,1);
        face.addVertex(m,x+TW,y-TH,z).setColor(-1).setUv(1,1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal,0,0,1);
        face.addVertex(m,x+TW,y+TH,z).setColor(-1).setUv(1,0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal,0,0,1);
        face.addVertex(m,x-TW,y+TH,z).setColor(-1).setUv(0,0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal,0,0,1);
        // Brass sides down to the board. Taken after the face: a buffer source ends the previous shared buffer when another render type is asked for.
        var glow=buffers.getBuffer(RenderType.debugQuads());
        quad(glow,m,x-TW,y-TH,FRONT,x+TW,y-TH,FRONT,x+TW,y-TH,z,x-TW,y-TH,z,BRASS,255);
        quad(glow,m,x-TW,y+TH,FRONT,x+TW,y+TH,FRONT,x+TW,y+TH,z,x-TW,y+TH,z,BRASS,255);
        quad(glow,m,x-TW,y-TH,FRONT,x-TW,y+TH,FRONT,x-TW,y+TH,z,x-TW,y-TH,z,BRASS,255);
        quad(glow,m,x+TW,y-TH,FRONT,x+TW,y+TH,FRONT,x+TW,y+TH,z,x+TW,y-TH,z,BRASS,255);
        // Steady orange when running, brighter for a pull request, a slow dim pulse while waiting, a fast red blink on alarm, barely lit when unloaded.
        float wave=(float)Math.sin(time*Math.PI*2/2.5f)*.5f+.5f;
        boolean blink=tick/5%2==0;
        int rgb=switch (node.led) {
            case InstrumentBoardBlockEntity.GREEN -> 0xff9a20;
            case InstrumentBoardBlockEntity.BLUE -> 0xffb040;
            case InstrumentBoardBlockEntity.YELLOW -> scale(0xff7a00,.45f+.35f*wave);
            case InstrumentBoardBlockEntity.RED -> blink ? 0xff2a00 : 0x7a1400;
            default -> 0x4a2a10;
        };
        int lamp=switch (node.led) {
            case InstrumentBoardBlockEntity.GREEN -> 0x40ff60;
            case InstrumentBoardBlockEntity.BLUE -> 0x40a0ff;
            case InstrumentBoardBlockEntity.YELLOW -> scale(0xffd020,.5f+.5f*wave);
            case InstrumentBoardBlockEntity.RED -> blink ? 0xff3020 : 0x401010;
            default -> 0x303030;
        };
        float iw=TW-2.5f/64*2*TW,ih=TH-2.5f/64*2*TH;
        // Dark glass behind the digits, tinted faintly by their glow, so they stand out of the lit face.
        quad(glow,m,x-iw,y-ih,z+.001f,x+iw,y-ih,z+.001f,x+iw,y+ih,z+.001f,x-iw,y+ih,z+.001f,lerp(0x0a0503,rgb,node.led==InstrumentBoardBlockEntity.GREY ? 0 : .12f),235);
        float l=.022f,lx=x+iw-l-.012f,ly=y+ih-l-.012f;
        quad(glow,m,lx-l,ly-l,z+.003f,lx+l,ly-l,z+.003f,lx+l,ly+l,z+.003f,lx-l,ly+l,z+.003f,lamp,255);
        var text=Component.literal(NixieText.text(node,goggles,tick)).withStyle(s->s.withFont(NIXIE));
        var font=Minecraft.getInstance().font;
        float width=Math.max(1,font.width(text)),scale=Math.min(2*(iw-.012f)/width,(2*ih-.06f)/9f);
        pose.pushPose();
        pose.translate(x-.01f,y-.008f,z+.002f);
        pose.scale(scale,-scale,scale);
        font.drawInBatch(text,-width/2f,-4.5f,rgb,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** A route's slot centres from the sending tube to the receiving one, with a half circle bulging right (or up) around each hop cell. */
    private static List<Float> points(int[] cells,int[] hops) {
        var hopSet=new java.util.HashSet<Long>();
        for (int i=0;i+1<hops.length;i+=2) hopSet.add((long)hops[i]<<32|hops[i+1]&0xffffffffL);
        var pts=new ArrayList<Float>();
        for (int i=cells.length-2;i>=0;i-=2) {
            float x=cx(cells[i]),y=cy(cells[i+1]);
            if (i>=2 && i+2<cells.length && hopSet.contains((long)cells[i]<<32|cells[i+1]&0xffffffffL)) {
                float dir=Math.signum(cells[i-1]-cells[i+3]),r=.08f;
                for (int k=0;k<=8;k++) {
                    double a=Math.PI*k/8;
                    pts.add(x+(float)Math.sin(a)*r);pts.add(y-dir*(float)Math.cos(a)*r);
                }
                continue;
            }
            pts.add(x);pts.add(y);
        }
        return pts;
    }

    /** Bright dots half a block apart running along the line at {@code travelled} blocks. */
    private static void pulses(VertexConsumer glow,Matrix4f m,List<Float> pts,float travelled,float z,int rgb) {
        float spacing=.5f,s=travelled%spacing,r=LW*.9f,walked=0;
        int bright=lerp(rgb,0xffffff,.6f);
        for (int i=0;i+3<pts.size();i+=2) {
            float ax=pts.get(i),ay=pts.get(i+1),bx=pts.get(i+2),by=pts.get(i+3),len=(float)Math.hypot(bx-ax,by-ay);
            while (s<=walked+len) {
                float f=len==0 ? 0 : (s-walked)/len,px=ax+(bx-ax)*f,py=ay+(by-ay)*f;
                quad(glow,m,px-r,py-r,z,px+r,py-r,z,px+r,py+r,z,px-r,py+r,z,bright,255);
                s+=spacing;
            }
            walked+=len;
        }
    }

    /** A line from (ax, ay) to (bx, by), lengthened by its half width so the joints close. */
    private static void segment(VertexConsumer glow,Matrix4f m,float ax,float ay,float bx,float by,float hw,float z,int rgb,int alpha) {
        float dx=bx-ax,dy=by-ay,len=(float)Math.hypot(dx,dy);
        if (len==0) return;
        dx/=len;dy/=len;
        float nx=-dy*hw,ny=dx*hw;
        ax-=dx*hw;ay-=dy*hw;bx+=dx*hw;by+=dy*hw;
        quad(glow,m,ax+nx,ay+ny,z,ax-nx,ay-ny,z,bx-nx,by-ny,z,bx+nx,by+ny,z,rgb,alpha);
    }

    /** An arrowhead with its tip at (x, y) pointing along (dx, dy). */
    private static void arrow(VertexConsumer glow,Matrix4f m,float x,float y,float dx,float dy,float z,int rgb) {
        float len=.11f,half=.07f,bx=x-dx*len,by=y-dy*len,nx=-dy*half,ny=dx*half;
        quad(glow,m,x,y,z,bx+nx,by+ny,z,bx-nx,by-ny,z,x,y,z,rgb,255);
    }

    private static void quad(VertexConsumer c,Matrix4f m,float x1,float y1,float z1,float x2,float y2,float z2,float x3,float y3,float z3,float x4,float y4,float z4,int rgb,int alpha) {
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        c.addVertex(m,x1,y1,z1).setColor(r,g,b,alpha);
        c.addVertex(m,x2,y2,z2).setColor(r,g,b,alpha);
        c.addVertex(m,x3,y3,z3).setColor(r,g,b,alpha);
        c.addVertex(m,x4,y4,z4).setColor(r,g,b,alpha);
    }

    private static int scale(int rgb,float f) { return lerp(0,rgb,f); }
    private static int lerp(int a,int b,float f) {
        int r=Math.round((a>>16&255)+((b>>16&255)-(a>>16&255))*f),g=Math.round((a>>8&255)+((b>>8&255)-(a>>8&255))*f),bl=Math.round((a&255)+((b&255)-(a&255))*f);
        return r<<16|g<<8|bl;
    }

    /** Pale yellow for a gas; for a liquid its own tint lightened to glow, or cyan when it has none. */
    private static int fluidColor(String id) {
        var key=ResourceLocation.tryParse(id==null ? "" : id);
        var fluid=key==null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(key);
        if (fluid==Fluids.EMPTY) return LIQUID;
        if (FluidMaterials.gas(fluid)) return GAS;
        int tint=IClientFluidTypeExtensions.of(fluid).getTintColor()&0xffffff;
        return tint==0xffffff ? LIQUID : lerp(tint,0xffffff,.3f);
    }

    private static final java.util.WeakHashMap<InstrumentBoardBlockEntity,Map.Entry<String,List<int[]>>> ROUTES=new java.util.WeakHashMap<>();

    /** The lines' routes, worked out again only when the gauges or the connections change. */
    private static List<int[]> routes(InstrumentBoardBlockEntity be) {
        int n=be.nodes.size();
        var x=new int[n];var y=new int[n];
        for (int i=0;i<n;i++) { x[i]=be.nodes.get(i).slotX;y[i]=be.nodes.get(i).slotY; }
        var edges=new int[be.edges.size()][];
        for (int e=0;e<edges.length;e++) edges[e]=new int[]{be.edges.get(e).from(),be.edges.get(e).to()};
        var key=be.cols()+"x"+be.rows()+Arrays.toString(x)+Arrays.toString(y)+Arrays.deepToString(edges);
        var cached=ROUTES.get(be);
        if (cached==null || !cached.getKey().equals(key)) ROUTES.put(be,cached=Map.entry(key,GraphicLayout.route(be.cols(),be.rows(),x,y,edges)));
        return cached.getValue();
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
