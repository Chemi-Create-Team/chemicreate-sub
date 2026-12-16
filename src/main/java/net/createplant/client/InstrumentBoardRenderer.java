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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.AABB;

/**
 * Draws a whole joined board from its controller: one bank of Create nixie tubes on a brass plate per device, glowing Create's orange with its DCS tag (with
 * goggles its measured value) and blinking by its state, joined by Create's factory gauge lines and arrows coloured and animated as Create's are.
 */
public class InstrumentBoardRenderer extends SafeBlockEntityRenderer<InstrumentBoardBlockEntity> {
    /** STILL is Create's grey for an idle gauge line. */
    private static final int TEXT=0x7c8aa0,WARN=0xff6a60,STILL=0x888898;
    /** The front face of the board model, measured from the block's centre toward its front. */
    private static final float FRONT=.5f-3/16f;
    /** A gauge's tube bank in pixels: width, height and how far it stands out of the board; the line width in blocks. */
    private static final float TW=16f,TH=8f,TD=1.2f;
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
        lines(be,pose,buffers,overlay,time);
        // The board's own frame: x to the viewer's right, y up, z out of the front, origin at the controller block's centre.
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        fittings(be,pose,buffers,light);
        for (var node:be.nodes) tube(node,pose,buffers,light,goggles,tick);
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
            float x=0,z=0;
            for (int i=0;i<path.size();i++) {
                var d=path.get(i);
                x+=d.getStepX()*.5f;z+=d.getStepZ()*.5f;
                PartialModel part=(i==0 && edge.directed() ? AllPartialModels.FACTORY_PANEL_ARROWS : AllPartialModels.FACTORY_PANEL_LINES).get(d.getOpposite());
                var line=CachedBuffers.partial(part,state).rotateCentered(yRot,Direction.UP).rotateCentered(xRot,Direction.EAST).rotateCentered((float)Math.PI,Direction.UP)
                    // Alternate heights keep crossing lines from z-fighting, as Create's own paths do.
                    .translate(lx(to.slotX)+.25f,0,lz(to.slotY)+.25f).translate(x,(1+d.get2DDataValue()%2*.125f)/512f,z);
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
        for (int e=0;e<be.edges.size();e++) {
            var cells=routes.get(e);
            int slots=cells.length/2;
            if (slots<3) continue;
            var shown=new java.util.HashSet<Integer>();
            for (var f:be.edges.get(e).fittings()) {
                // The route runs from the receiving gauge; `at` counts from the sending one.
                int k=Math.clamp(Math.round((1-f.at())*(slots-1)),1,slots-2);
                if (!shown.add(k)) continue;
                var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(f.item()));
                pose.pushPose();
                pose.translate(cx(cells[2*k]),cy(cells[2*k+1]),FRONT+1f/16);
                pose.scale(.36f,.36f,.01f);
                items.renderStatic(new ItemStack(item),ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,buffers,be.getLevel(),0);
                pose.popPose();
            }
        }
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
        float x=cx(node.slotX),y=cy(node.slotY),w=TW/32,h=TH/32,z=FRONT+.5f/16;
        if (casing==null) casing=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CASING);
        var plate=buffers.getBuffer(RenderType.cutout());
        var last=pose.last();
        plate.addVertex(last,x-w,y-h,z).setColor(-1).setUv(casing.getU0(),casing.getV1()).setLight(light).setNormal(last,0,0,1);
        plate.addVertex(last,x+w,y-h,z).setColor(-1).setUv(casing.getU1(),casing.getV1()).setLight(light).setNormal(last,0,0,1);
        plate.addVertex(last,x+w,y+h,z).setColor(-1).setUv(casing.getU1(),casing.getV0()).setLight(light).setNormal(last,0,0,1);
        plate.addVertex(last,x-w,y+h,z).setColor(-1).setUv(casing.getU0(),casing.getV0()).setLight(light).setNormal(last,0,0,1);
        var rows=NixieText.rows(lit ? NixieText.text(node,goggles,tick) : "");
        // In panel pixels: the bank is 16 x 8 pixels, and stands TD pixels out of the board.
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
            // Each line follows its real pipe run, mapped onto the board as the devices are.
            var facing=be.getBlockState().getValue(InstrumentBoardBlock.FACING);
            var roots=be.nodes.stream().map(g->g.info.root()).toList();
            var guides=new int[edges.length][];
            for (int e=0;e<edges.length;e++) guides[e]=GraphicLayout.guide(facing,roots,x,y,be.cols(),be.rows(),be.edges.get(e).pipes());
            ROUTES.put(be,cached=Map.entry(key,GraphicLayout.route(be.cols(),be.rows(),x,y,edges,guides)));
        }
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
