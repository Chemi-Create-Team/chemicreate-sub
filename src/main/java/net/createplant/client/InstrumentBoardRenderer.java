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
import net.createplant.block.InstrumentBoardBlock;
import net.createplant.block.entity.InstrumentBoardBlockEntity;
import net.createplant.block.entity.InstrumentBoardBlockEntity.GraphNode;
import net.createplant.dcs.GraphicLayout;
import net.createplant.dcs.NixieText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * Draws a whole joined board from its controller: one bank of Create nixie tubes on a brass plate per device, glowing Create's orange with its DCS tag (with
 * goggles its measured value) and blinking by its state, and glowing lines between them, one colour per fluid, with flow pulses running toward the
 * receiving gauge, an arrow at that end and a hop where a line runs over another.
 */
public class InstrumentBoardRenderer extends SafeBlockEntityRenderer<InstrumentBoardBlockEntity> {
    private static final int TEXT=0x7c8aa0,WARN=0xff6a60,STOPPED=0x6a6a72;
    /** Line colours, one per fluid on the board: bright and far apart, red left out for alarms and grey for stopped lines. */
    private static final int[] PALETTE={0x3ee0ff,0xffb347,0x7cfc5a,0xff6ec7,0xb388ff,0xffe14d,0x4d8dff,0x5effc1,0xff8a5c,0xd4f0ff};
    /** The front face of the board model, measured from the block's centre toward its front. */
    private static final float FRONT=.5f-3/16f;
    /** A gauge's tube bank in pixels: width, height and how far it stands out of the board; the line width in blocks. */
    private static final float TW=6.2f,TH=6f,TD=1.2f,PLATE=7.8f,LW=1/16f;
    private static final ResourceLocation CASING=ResourceLocation.fromNamespaceAndPath("create","block/brass_casing");
    private static TextureAtlasSprite casing;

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
        // Each fluid on the board gets its own colour, in the order of the fluids' ids, so no two fluids share one.
        var palette=new java.util.HashMap<String,Integer>();
        be.edges.stream().map(e->e.fluid()).distinct().sorted().forEach(f->palette.put(f,PALETTE[palette.size()%PALETTE.length]));
        for (int e=0;e<be.edges.size();e++) {
            var edge=be.edges.get(e);
            int rgb=edge.flowing() ? palette.getOrDefault(edge.fluid(),PALETTE[0]) : STOPPED;
            // From the sending tube to the receiving one, with a half-circle hop over each crossing.
            var pts=points(routes.get(e),hops.get(e));
            float z=FRONT+.002f+e%4*.0004f;
            strand(glow,m,pts,z,rgb,edge.flowing() ? time : 0);
            if (edge.directed() && pts.size()>=4) {
                int n=pts.size();
                float tx=pts.get(n-2),ty=pts.get(n-1),dx=Math.signum(tx-pts.get(n-4)),dy=Math.signum(ty-pts.get(n-3));
                // The tip touches the tube's rim.
                float px=tx-dx*(PLATE/32+.005f),py=ty-dy*(PLATE/32+.005f);
                if (dx!=0) py=ty; else px=tx;
                arrow(glow,m,px,py,dx,dy,z+.001f,rgb);
            }
            if (edge.flowing()) pulses(glow,m,pts,time*(.6f+Math.min(edge.flow(),200)/200f*1.4f),z+.0015f,rgb);
        }
        for (var node:be.nodes) tube(node,pose,buffers,light,goggles,tick);
        if (be.nodes.isEmpty()) message(pose,buffers,be.required>0 ? Component.translatable("gp.create_refinery_n_reactors.too_small",be.required) : Component.translatable("gp.create_refinery_n_reactors.empty"),(be.w-1)/2f,(be.h-1)/2f,be.w-.3f,.085f,be.required>0 ? WARN : TEXT);
        pose.popPose();
    }

    private static float cx(int slotX) { return -.5f+(slotX+.5f)*.5f; }
    private static float cy(int slotY) { return -.5f+(slotY+.5f)*.5f; }

    /**
     * One gauge: a bank of Create nixie tubes (Create's tube texture and two-tone digits in the default font) standing out of the board, its text on one or
     * two rows, inside the brass plate under it.
     */
    private static void tube(GraphNode node,PoseStack pose,MultiBufferSource buffers,int light,boolean goggles,long tick) {
        // Always Create's orange nixie glow; the state shows as blinking: slowly while waiting or requesting a pull, fast on an alarm (alternating with
        // LOW, HIGH or ERR), dark when unloaded.
        boolean lit=switch (node.led) {
            case InstrumentBoardBlockEntity.GREEN -> true;
            case InstrumentBoardBlockEntity.BLUE,InstrumentBoardBlockEntity.YELLOW -> tick/25%2==0;
            case InstrumentBoardBlockEntity.RED -> tick/5%2==0;
            default -> false;
        };
        // A brass casing plate under the bank, so the lines end at the gauge and the tubes read against Create's brass.
        float x=cx(node.slotX),y=cy(node.slotY),half=PLATE/32,z=FRONT+.5f/16;
        if (casing==null) casing=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CASING);
        var plate=buffers.getBuffer(RenderType.cutout());
        var last=pose.last();
        plate.addVertex(last,x-half,y-half,z).setColor(-1).setUv(casing.getU0(),casing.getV1()).setLight(light).setNormal(last,0,0,1);
        plate.addVertex(last,x+half,y-half,z).setColor(-1).setUv(casing.getU1(),casing.getV1()).setLight(light).setNormal(last,0,0,1);
        plate.addVertex(last,x+half,y+half,z).setColor(-1).setUv(casing.getU1(),casing.getV0()).setLight(light).setNormal(last,0,0,1);
        plate.addVertex(last,x-half,y+half,z).setColor(-1).setUv(casing.getU0(),casing.getV0()).setLight(light).setNormal(last,0,0,1);
        var rows=NixieText.rows(lit ? NixieText.text(node,goggles,tick) : "");
        // In panel pixels: the bank fills the half-block slot but a margin, and stands TD pixels out of the board.
        float rowHeight=TH/rows.length;
        for (int r=0;r<rows.length;r++) {
            pose.pushPose();
            // NixieStrip's frame faces -z with x to the viewer's left; turned about y it faces the viewer, u = 0 at the bank's left edge.
            pose.translate(x+1-TW/32,y+(TH/2-(r+1)*rowHeight)/16,z+TD/16);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            NixieStrip.draw(pose,buffers,rows[r],0,TW,0,rowHeight,0,TD,DyeColor.ORANGE,light);
            pose.popPose();
        }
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

    /**
     * A line drawn in short pieces whose colour wanders around the base, a little lighter or darker and a few degrees of hue either way, and drifts along
     * the line while it flows, so the glow is uneven like a real lamp instead of one flat colour.
     */
    private static void strand(VertexConsumer glow,Matrix4f m,List<Float> pts,float z,int rgb,float time) {
        float[] hsb=java.awt.Color.RGBtoHSB(rgb>>16&255,rgb>>8&255,rgb&255,null);
        float walked=0,piece=1/32f;
        for (int i=0;i+3<pts.size();i+=2) {
            float ax=pts.get(i),ay=pts.get(i+1),bx=pts.get(i+2),by=pts.get(i+3),len=(float)Math.hypot(bx-ax,by-ay);
            int n=Math.max(1,Math.round(len/piece));
            for (int k=0;k<n;k++) {
                float s=walked+len*(k+.5f)/n;
                // Two waves of different length make the pattern look irregular; time moves it toward the receiving end.
                float wave=(float)(Math.sin(s*9.1-time*2.2)*.6+Math.sin(s*23.7-time*3.9+1.3)*.4);
                float hue=hsb[0]+wave*.07f,sat=Math.clamp(hsb[1]*(1-.25f*Math.abs(wave)),0,1),bri=Math.clamp(hsb[2]*(.72f+.3f*wave),0,1);
                int c=java.awt.Color.HSBtoRGB(hue-(float)Math.floor(hue),sat,bri)&0xffffff;
                segment(glow,m,ax+(bx-ax)*k/n,ay+(by-ay)*k/n,ax+(bx-ax)*(k+1)/n,ay+(by-ay)*(k+1)/n,LW/2,z,c,255);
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

    private static int lerp(int a,int b,float f) {
        int r=Math.round((a>>16&255)+((b>>16&255)-(a>>16&255))*f),g=Math.round((a>>8&255)+((b>>8&255)-(a>>8&255))*f),bl=Math.round((a&255)+((b&255)-(a&255))*f);
        return r<<16|g<<8|bl;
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
