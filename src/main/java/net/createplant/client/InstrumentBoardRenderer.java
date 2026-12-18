package net.createplant.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.AllSpriteShifts;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.math.AngleHelper;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.theme.Color;
import net.minecraft.core.Direction;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.AABB;

/**
 * Draws a whole joined board from its controller: one glowing brass P&ID symbol per device with its DCS tag on an orange plate (with goggles its
 * measured value) blinking by its state, a tank showing its level, joined by Create's factory gauge lines and arrows coloured and animated as Create's are.
 */
public class InstrumentBoardRenderer extends SafeBlockEntityRenderer<InstrumentBoardBlockEntity> {
    /** STILL is Create's grey for an idle gauge line. */
    private static final int TEXT=0x7c8aa0,WARN=0xff6a60,STILL=0x888898;
    /** The front face of the board model, measured from the block's centre toward its front. */
    private static final float FRONT=.5f-3/16f;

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
        lines(be,pose,buffers,overlay,time);
        // The board's own frame: x to the viewer's right, y up, z out of the front, origin at the controller block's centre.
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        fittings(be,pose,buffers,light);
        for (int i=0;i<be.nodes.size();i++) gauge(be,i,be.nodes.get(i),pose,buffers,goggles,tick);
        if (be.nodes.isEmpty()) message(pose,buffers,be.required>0 ? Component.translatable("gp.create_refinery_n_reactors.too_small",be.required) : Component.translatable("gp.create_refinery_n_reactors.empty"),(be.w-1)/2f,(be.h-1)/2f,be.w-.3f,.085f,be.required>0 ? WARN : TEXT);
        pose.popPose();
    }

    /**
     * The connections as Create's factory gauges draw them: Create's shaded line and arrow models between the gauges, hung on the board's front, along the
     * routed paths. A flowing line runs Create's animated connection texture and takes the colour of the receiving device's state as a gauge's line does:
     * green running, teal waiting, blue pulsing toward white for a pull request, dark red pulsing toward orange on an alarm; a still line is Create's grey.
     * The lines glow (full bright) so they read on the dark board in any light.
     */
    private static void lines(InstrumentBoardBlockEntity be,PoseStack pose,MultiBufferSource buffers,int overlay,float time) {
        var state=be.getBlockState();
        var facing=state.getValue(InstrumentBoardBlock.FACING);
        float xRot=(float)(Math.PI/2),yRot=AngleHelper.rad(AngleHelper.horizontalAngle(facing));
        float wave=(float)(Math.sin(time*Math.PI)*.5+.5);
        var routes=routes(be);
        pose.pushPose();
        // A wall gauge in the block in front would hang on that block's back face; moved back by 3 px it hangs on the board's front.
        pose.translate(facing.getStepX()*(1-3/16f),0,facing.getStepZ()*(1-3/16f));
        var cutout=buffers.getBuffer(RenderType.cutoutMipped());
        for (int e=0;e<be.edges.size();e++) {
            var edge=be.edges.get(e);
            var to=be.nodes.get(edge.to());
            int colour=!edge.flowing() ? STILL : switch (to.led) {
                case InstrumentBoardBlockEntity.GREEN -> 0x9eff7f;
                case InstrumentBoardBlockEntity.YELLOW -> 0x22afaf;
                case InstrumentBoardBlockEntity.BLUE -> Color.mixColors(0x3d6ebd,0xeaf2ec,wave*.5f);
                case InstrumentBoardBlockEntity.RED -> Color.mixColors(0x5b3b3b,0xe5654b,wave);
                default -> STILL;
            };
            var path=steps(routes.get(e));
            var under=crossings(routes,e,be);
            float x=0,z=0;
            for (int i=0;i<path.size();i++) {
                var d=path.get(i);
                x+=d.getStepX()*.5f;z+=d.getStepZ()*.5f;
                PartialModel part=(i==0 && edge.directed() ? AllPartialModels.FACTORY_PANEL_ARROWS : AllPartialModels.FACTORY_PANEL_LINES).get(d.getOpposite());
                var line=CachedBuffers.partial(part,state).rotateCentered(yRot,Direction.UP).rotateCentered(xRot,Direction.EAST).rotateCentered((float)Math.PI,Direction.UP)
                    // Alternate heights keep crossing lines from z-fighting, as Create's own paths do.
                    .translate(lx(routes.get(e)[0])+.25f,0,lz(routes.get(e)[1])+.25f).translate(x,(1+d.get2DDataValue()%2*.125f)/512f,z);
                // Where an up-and-down line crosses a line running across, it stops short on both sides, so the line across passes over it.
                boolean ends=under.contains(i+1),starts=under.contains(i);
                if (ends || starts) {
                    float keep=(ends && starts ? .5f-2*GAP : .5f-GAP)/.5f;
                    if (ends) line.translate(-d.getStepX()*GAP,0,-d.getStepZ()*GAP);
                    line.scale(d.getAxis()==Direction.Axis.X ? keep : 1,1,d.getAxis()==Direction.Axis.Z ? keep : 1);
                }
                if (edge.flowing()) line.shiftUV(AllSpriteShifts.FACTORY_PANEL_CONNECTIONS);
                line.color(colour).light(LightTexture.FULL_BRIGHT).overlay(overlay).renderInto(pose,cutout);
            }
        }
        pose.popPose();
    }

    /**
     * The pumps and valves in the pipe runs, as their own block icons standing on the line where they sit along the run (each pipe run's fittings spread
     * over the route's slots between the two gauges; several on one slot show once).
     */
    private static void fittings(InstrumentBoardBlockEntity be,PoseStack pose,MultiBufferSource buffers,int light) {
        var routes=routes(be);
        var items=Minecraft.getInstance().getItemRenderer();
        var at=new java.util.HashMap<net.minecraft.core.BlockPos,int[]>();
        var busy=busy(be,routes);
        for (int e=0;e<be.edges.size();e++) {
            var cells=routes.get(e);
            int slots=cells.length/2;
            if (slots<3) continue;
            var shown=new java.util.HashSet<Integer>();
            for (var f:be.edges.get(e).fittings()) {
                if (f.item().endsWith("pump")) continue; // pumps run on every line; only valves are worth a symbol
                // The route runs from the receiving gauge; `at` counts from the sending one.
                int k=Math.clamp(Math.round((1-f.at())*(slots-1)),1,slots-2);
                // Not under a long symbol (an exchanger reaches a slot out either side): the nearest free slot toward the middle of the run.
                while (busy.getOrDefault(cells[2*k]+","+cells[2*k+1],0)>=SOLID && k!=slots/2) k+=k<slots/2 ? 1 : -1;
                if (busy.getOrDefault(cells[2*k]+","+cells[2*k+1],0)>=SOLID) continue;
                at.putIfAbsent(f.pos(),new int[]{cells[2*k],cells[2*k+1]});
                if (!shown.add(k)) continue;
                int cell=fittingSymbol(f.item());
                if (cell>=0) { symbol(pose,buffers,cell,cx(cells[2*k]),cy(cells[2*k+1]),6f/16,FRONT+.3f/16);continue; }
                var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(f.item()));
                pose.pushPose();
                pose.translate(cx(cells[2*k]),cy(cells[2*k+1]),FRONT+1f/16);
                pose.scale(.36f,.36f,.01f);
                items.renderStatic(new ItemStack(item),ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,buffers,be.getLevel(),0);
                pose.popPose();
            }
        }
        // A ratio-following valve is tied to the valve it follows by a dashed signal line, as on a P&ID.
        for (var edge:be.edges) for (var f:edge.fittings()) {
            if (f.leader()==null || !at.containsKey(f.pos()) || !at.containsKey(f.leader())) continue;
            int[] a=at.get(f.leader()),b=at.get(f.pos());
            var path=signalPath(busy,a,b);
            for (int i=0;i+1<path.size();i++) dashed(pose,buffers,path.get(i),path.get(i+1),i==0,i+2==path.size());
        }
    }

    /**
     * What a cell holds, for laying valves and signal lines: {@link #SOLID} under a symbol, its plate or the slot its dome reaches into, else bit 1 for a
     * line running across through it and bit 2 for one running up or down.
     */
    private static java.util.Map<String,Integer> busy(InstrumentBoardBlockEntity be,List<int[]> routes) {
        var busy=new java.util.HashMap<String,Integer>();
        for (var cells:routes) for (int i=0;i+1<cells.length;i+=2) {
            int bits=0;
            for (int o=-2;o<=2;o+=4) if (i+o>=0 && i+o+1<cells.length) bits|=cells[i+o]!=cells[i] ? 1 : 2;
            busy.merge(cells[i]+","+cells[i+1],bits,(p,q)->p|q);
        }
        for (var node:be.nodes) {
            var type=node.info.type();
            int x=node.slotX,y=node.slotY;
            for (int dy=-1;dy<=(type.tall() ? 2 : type.wide() ? 0 : 1);dy++) busy.put(x+","+(y+dy),SOLID);
            if (type.wide()) for (int dx=-1;dx<=1;dx+=2) busy.put((x+dx)+","+y,SOLID);
        }
        return busy;
    }
    private static final int SOLID=100;

    /**
     * A signal line's corners from slot a to slot b, square as signal lines run: the path of at most three legs (across-up-across or up-across-up, an L
     * among them) that passes the fewest symbols, then runs along the fewest lines (crossing one costs less), then turns least and is shortest.
     */
    private static List<int[]> signalPath(java.util.Map<String,Integer> busy,int[] a,int[] b) {
        List<int[]> best=null;float bestCost=Float.MAX_VALUE;
        int x0=Math.min(a[0],b[0])-2,x1=Math.max(a[0],b[0])+2,y0=Math.min(a[1],b[1])-2,y1=Math.max(a[1],b[1])+2;
        var candidates=new ArrayList<List<int[]>>();
        for (int mx=x0;mx<=x1;mx++) candidates.add(List.of(a,new int[]{mx,a[1]},new int[]{mx,b[1]},b));
        for (int my=y0;my<=y1;my++) candidates.add(List.of(a,new int[]{a[0],my},new int[]{b[0],my},b));
        for (var path:candidates) {
            float cost=0;int turns=0;
            for (int i=0;i+1<path.size();i++) {
                int[] p=path.get(i),q=path.get(i+1);
                int dx=Integer.signum(q[0]-p[0]),dy=Integer.signum(q[1]-p[1]),bit=dx!=0 ? 1 : 2;
                if (dx==0 && dy==0) continue;
                turns++;
                for (int x=p[0]+dx,y=p[1]+dy;;x+=dx,y+=dy) {
                    if (x==b[0] && y==b[1]) break;
                    int held=busy.getOrDefault(x+","+y,0);
                    cost+=held>=SOLID ? SOLID : (held&bit)!=0 ? 5 : held!=0 ? 1 : 0;
                    cost+=.01f;
                    if (x==q[0] && y==q[1]) break;
                }
            }
            cost+=turns*.3f;
            if (cost<bestCost) { bestCost=cost;best=path; }
        }
        // Drop the legs of no length, so the dashes stop short only at the two valves.
        var corners=new ArrayList<int[]>();
        for (int[] c:best) if (corners.isEmpty() || !java.util.Arrays.equals(corners.getLast(),c)) corners.add(c);
        return corners;
    }

    /** Dashes between two slots, stopping short of a valve symbol at an end that has one. */
    private static void dashed(PoseStack pose,MultiBufferSource buffers,int[] from,int[] to,boolean symbolAtStart,boolean symbolAtEnd) {
        float[] a={cx(from[0]),cy(from[1])},b={cx(to[0]),cy(to[1])};
        float dx=b[0]-a[0],dy=b[1]-a[1],len=(float)Math.sqrt(dx*dx+dy*dy),dash=2f/16,step=3.5f/16,half=.4f/16;
        float start=symbolAtStart ? 3.5f/16 : 0,end=len-(symbolAtEnd ? 3.5f/16 : 0);
        if (end<=start) return;
        float ux=dx/len,uy=dy/len,nx=-uy*half,ny=ux*half,z=FRONT+.35f/16;
        var buffer=buffers.getBuffer(RenderType.text(SYMBOLS));
        var m=pose.last().pose();
        float u0=(WHITE%4+.4f)/4f,u1=(WHITE%4+.6f)/4f,v0=(WHITE/4+.4f)/8f,v1=(WHITE/4+.6f)/8f;
        for (float t=start;t<end;t+=step) {
            float e=Math.min(t+dash,end),x0=a[0]+ux*t,y0=a[1]+uy*t,x1=a[0]+ux*e,y1=a[1]+uy*e;
            buffer.addVertex(m,x0-nx,y0-ny,z).setColor(SIGNAL).setUv(u0,v1).setLight(LightTexture.FULL_BRIGHT);
            buffer.addVertex(m,x1-nx,y1-ny,z).setColor(SIGNAL).setUv(u1,v1).setLight(LightTexture.FULL_BRIGHT);
            buffer.addVertex(m,x1+nx,y1+ny,z).setColor(SIGNAL).setUv(u1,v0).setLight(LightTexture.FULL_BRIGHT);
            buffer.addVertex(m,x0+nx,y0+ny,z).setColor(SIGNAL).setUv(u0,v0).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    /** Half the gap an up-and-down line leaves where it crosses a line across, in blocks. */
    private static final float GAP=.09f;

    /** The slots (as indexes into edge e's route) where it runs straight up or down through another line's straight run across, not one its pipe joins. */
    private static java.util.Set<Integer> crossings(List<int[]> routes,int e,InstrumentBoardBlockEntity be) {
        var found=new java.util.HashSet<Integer>();
        var cells=routes.get(e);
        for (int i=1;i+1<cells.length/2;i++) {
            int cx=cells[2*i],cy=cells[2*i+1];
            if (cells[2*i-2]!=cx || cells[2*i+2]!=cx) continue;
            for (int o=0;o<routes.size() && !found.contains(i);o++) {
                if (o==e || !java.util.Collections.disjoint(be.edges.get(o).pipes(),be.edges.get(e).pipes())) continue;
                var other=routes.get(o);
                for (int j=1;j+1<other.length/2;j++)
                    if (other[2*j]==cx && other[2*j+1]==cy && other[2*j-1]==cy && other[2*j+3]==cy) { found.add(i);break; }
            }
        }
        return found;
    }

    /** The gauge frame's local axes: x grows to the viewer's left by half a block per slot, z grows upward. Slot (0, 0) is the controller's bottom-left slot. */
    private static float lx(int slotX) { return (1-slotX)*.5f; }
    private static float lz(int slotY) { return slotY*.5f; }

    /** A route's slots as steps in the gauge frame (EAST = left, SOUTH = up), from the receiving gauge. */
    private static List<Direction> steps(int[] cells) {
        var steps=new ArrayList<Direction>();
        for (int i=2;i+1<cells.length;i+=2) {
            int dx=cells[i]-cells[i-2],dy=cells[i+1]-cells[i-1];
            steps.add(dx<0 ? Direction.EAST : dx>0 ? Direction.WEST : dy>0 ? Direction.SOUTH : Direction.NORTH);
        }
        return steps;
    }

    private static float cx(int slotX) { return -.5f+(slotX+.5f)*.5f; }
    private static float cy(int slotY) { return -.5f+(slotY+.5f)*.5f; }

    /** The P&ID symbols, 32 px cells four to a row, eight rows: DeviceType order; the hand valve, the relief valve, a white cell for tinted quads; then the stirred tank, its agitator and the reaction tower; cells 20 and 21 together hold the long shell-and-tube exchanger. */
    private static final ResourceLocation SYMBOLS=ResourceLocation.fromNamespaceAndPath("create_refinery_n_reactors","textures/gui/instrument_board_symbols.png");
    private static final int HAND_VALVE=12,RELIEF_VALVE=13,WHITE=15,STIRRED=16,AGITATOR=17,TOWER=18,EXCHANGER=20;
    /** The symbol's size and lift above the slot centre, the tag plate's height and widest width, in panel pixels; the tank's level colour. */
    private static final float SYMBOL=11f,LIFT=1.5f,PLATE_H=4.4f,PLATE_W=15.5f;
    private static final int LEVEL=0xff40c8e0,PLATE=0xff2a1a0e,PLATE_RIM=0xffb86a28,TAG=0xffffa040,SIGNAL=0xfffff0a0;

    /** A square of cell {@code cell} of the symbol sheet centred at (x, y) in blocks on the board frame, {@code size} blocks wide, tinted {@code argb}. */
    private static void quad(PoseStack pose,MultiBufferSource buffers,int cell,float x0,float y0,float x1,float y1,float z,int argb,float v0,float v1) {
        quad(pose,buffers,cell,x0,y0,x1,y1,z,argb,0,1,v0,v1);
    }

    /** As above, taking only the part {@code f0}..{@code f1} of the cell's width. */
    private static void quad(PoseStack pose,MultiBufferSource buffers,int cell,float x0,float y0,float x1,float y1,float z,int argb,float f0,float f1,float v0,float v1) {
        var buffer=buffers.getBuffer(RenderType.text(SYMBOLS));
        var m=pose.last().pose();
        float u0=(cell%4+f0)/4f,u1=(cell%4+f1)/4f,c0=(cell/4)/8f;
        float top=c0+v0*.125f,bottom=c0+v1*.125f;
        buffer.addVertex(m,x0,y0,z).setColor(argb).setUv(u0,bottom).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(m,x1,y0,z).setColor(argb).setUv(u1,bottom).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(m,x1,y1,z).setColor(argb).setUv(u1,top).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(m,x0,y1,z).setColor(argb).setUv(u0,top).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void symbol(PoseStack pose,MultiBufferSource buffers,int cell,float x,float y,float size,float z) {
        quad(pose,buffers,cell,x-size/2,y-size/2,x+size/2,y+size/2,z,-1,0,1);
    }

    /**
     * One device as its P&ID symbol, glowing brass on the board (a tank shows its real level inside), with its tag on a small orange plate under it.
     * The plate shows the measured value with goggles and blinks by the state: slowly while waiting or requesting a pull, fast on an alarm
     * (alternating with LOW, HIGH or ERR), dark when unloaded.
     */
    private static void gauge(InstrumentBoardBlockEntity be,int index,GraphNode node,PoseStack pose,MultiBufferSource buffers,boolean goggles,long tick) {
        boolean lit=switch (node.led) {
            case InstrumentBoardBlockEntity.GREEN -> true;
            case InstrumentBoardBlockEntity.BLUE,InstrumentBoardBlockEntity.YELLOW -> tick/25%2==0;
            case InstrumentBoardBlockEntity.RED -> tick/5%2==0;
            default -> false;
        };
        float x=cx(node.slotX),y=cy(node.slotY),z=FRONT+.5f/16,size=SYMBOL/16,sy=y+LIFT/16;
        var type=node.info.type();
        if (type.tall())
            // A reaction tower (and the other reactors) stands two rows tall, up into the row above; the layout keeps that row free.
            quad(pose,buffers,type==net.createplant.dcs.DeviceType.REACTION_TOWER ? TOWER : 0,x-4.5f/16,sy-size/2,x+4.5f/16,sy-size/2+24f/16,z,-1,.25f,.75f,0,1);
        // An exchanger is a long shell and tube, a slot out either side, centred on its line; one heating with steam takes it in at the right above,
        // its nozzles mirroring those of one cooled from below.
        else if (type.wide()) {
            boolean steam=heating(be,index);
            quad(pose,buffers,EXCHANGER,x-12f/16,y-6f/16,x+12f/16,y+6f/16,z,-1,steam ? 2 : 0,steam ? 0 : 2,0,1);
        }
        else symbol(pose,buffers,type==net.createplant.dcs.DeviceType.STIRRED_TANK ? STIRRED : type.ordinal(),x,sy,size,z);
        if ((type==net.createplant.dcs.DeviceType.TANK || type==net.createplant.dcs.DeviceType.STIRRED_TANK) && !Float.isNaN(node.fill) && node.fill>0) {
            // The tank cell's inside runs from 8 to 24 px across and 11 to 27 px down of its 32.
            float l=x-size/2+size*8/32,r=x-size/2+size*24/32,bottom=sy-size/2+size*5/32,full=size*16/32;
            quad(pose,buffers,WHITE,l,bottom,r,bottom+full*Math.min(1,node.fill),z+.001f,LEVEL,0,1);
        }
        if (type==net.createplant.dcs.DeviceType.STIRRED_TANK) symbol(pose,buffers,AGITATOR,x,sy,size,z+.002f); // the agitator over its level
        float top=y-(type.wide() ? 6f : SYMBOL/2-LIFT)/16,h=PLATE_H/16;
        var text=lit ? String.join("",NixieText.rows(NixieText.text(node,goggles,tick))) : "";
        var font=Minecraft.getInstance().font;
        float w=Math.min(PLATE_W/16,Math.max(h*2.5f,font.width(text)*(h*.8f/font.lineHeight)+h*.5f));
        quad(pose,buffers,WHITE,x-w/2,top-h,x+w/2,top,z,PLATE_RIM,0,1);
        quad(pose,buffers,WHITE,x-w/2+.3f/16,top-h+.3f/16,x+w/2-.3f/16,top-.3f/16,z+.004f,PLATE,0,1);
        if (!text.isEmpty()) {
            pose.pushPose();
            pose.translate(0,0,.5f/16+.006f);
            message(pose,buffers,Component.literal(text),x,top-h/2,w-h*.4f,h*.8f,TAG);
            pose.popPose();
        }
    }

    /** The symbol cell of a pump or valve in a pipe run, or -1 to draw the block's own icon. */
    private static int fittingSymbol(String item) {
        if (item.endsWith("pump")) return net.createplant.dcs.DeviceType.PUMP.ordinal();
        if (item.endsWith("smart_control_pipe")) return net.createplant.dcs.DeviceType.CONTROL_VALVE.ordinal();
        if (item.endsWith("pressure_valve")) return RELIEF_VALVE;
        if (item.endsWith("valve")) return HAND_VALVE;
        return -1;
    }



    private static final java.util.WeakHashMap<InstrumentBoardBlockEntity,Map.Entry<String,List<int[]>>> ROUTES=new java.util.WeakHashMap<>();

    /** The lines' routes, worked out again only when the gauges or the connections change. */
    private static List<int[]> routes(InstrumentBoardBlockEntity be) {
        int n=be.nodes.size();
        var x=new int[n];var y=new int[n];
        for (int i=0;i<n;i++) { x[i]=be.nodes.get(i).slotX;y[i]=be.nodes.get(i).slotY; }
        var edges=new int[be.edges.size()][];
        for (int e=0;e<edges.length;e++) edges[e]=new int[]{be.edges.get(e).from(),be.edges.get(e).to()};
        var key=be.cols()+"x"+be.rows()+Arrays.toString(x)+Arrays.toString(y)+Arrays.deepToString(edges)+be.edges.stream().map(e->e.pipes().hashCode()).toList();
        var cached=ROUTES.get(be);
        if (cached==null || !cached.getKey().equals(key)) {
            // The board lays the plant out by its flow, not as a map: a line is not held to its pipe's course, but one closing a loop keeps to a frame above.
            var tall=new boolean[n];
            for (int i=0;i<n;i++) tall[i]=be.nodes.get(i).info.type().tall();
            var guides=GraphicLayout.loops(be.rows(),x,y,tall,edges);
            var axes=new int[edges.length][];
            for (int e=0;e<edges.length;e++) {
                var pipes=be.edges.get(e).pipes();
                axes[e]=pipes.isEmpty() ? null : new int[]{GraphicLayout.rule(be.nodes.get(edges[e][1]).info,pipes.getLast(),heating(be,edges[e][1])),GraphicLayout.rule(be.nodes.get(edges[e][0]).info,pipes.getFirst(),heating(be,edges[e][0]))};
            }
            // Lines share board slots only where their pipes meet; separate nozzles on one machine get separate lines.
            var joined=new boolean[edges.length][edges.length];
            for (int a=0;a<edges.length;a++) for (int b=0;b<edges.length;b++)
                joined[a][b]=a==b || !java.util.Collections.disjoint(be.edges.get(a).pipes(),be.edges.get(b).pipes());
            // A line to an exchanger's shell ends at its nozzle, a slot off its centre: the supply at the right, the return at the left.
            var wide=new boolean[n];
            for (int i=0;i<n;i++) wide[i]=be.nodes.get(i).info.type().wide();
            var ends=new int[edges.length][];
            for (int e=0;e<edges.length;e++) {
                if (axes[e]==null || axes[e][0]<10 && axes[e][1]<10) continue;
                int to=edges[e][1],from=edges[e][0];
                ends[e]=new int[]{x[to]+(axes[e][0]>=10 && wide[to] ? 1 : 0),y[to],x[from]-(axes[e][1]>=10 && wide[from] ? 1 : 0),y[from]};
            }
            ROUTES.put(be,cached=Map.entry(key,GraphicLayout.route(be.cols(),be.rows(),x,y,edges,guides,axes,tall,joined,wide,ends)));
        }
        return cached.getValue();
    }

    /** Whether the board's exchanger {@code i} heats with steam on its shell. */
    private static boolean heating(InstrumentBoardBlockEntity be,int i) {
        return GraphicLayout.heating(new net.createplant.dcs.PlantTopologyScanner.Graph(be.nodes.stream().map(g->g.info).toList(),be.edges),i);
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
