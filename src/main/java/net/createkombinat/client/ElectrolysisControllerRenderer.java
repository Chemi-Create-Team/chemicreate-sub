package net.createkombinat.client;

import java.util.Locale;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import static net.createkombinat.client.ElectrolysisDisplayState.*;

public class ElectrolysisControllerRenderer  {
    private static final PartialModel NEEDLE = part("needle"), METERS = part("meters");
    private static final ResourceLocation READOUT = texture("readout"), GLASS = texture("glass_reflection");
    private static final String CHARACTERS = "0123456789.%VA";
    private static PartialModel part(String name) { return PartialModel.of(CreateKombinat.location("block/electrolysis_cell/" + name)); }
    private static ResourceLocation texture(String name) { return CreateKombinat.location("textures/block/electrolysis_cell/" + name + ".png"); }
    public static void init() { }
    private ElectrolysisControllerRenderer() { }

    static void renderMeters(ElectrolysisControllerBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();if (!be.isMaster() || !be.formed()) return;
        var owner = be.master();if (owner == null) owner = be;
        var display = ElectrolysisDisplayState.sample(owner, AnimationTickHolder.getRenderTime(be.getLevel()));
        pose.pushPose();pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - net.createkombinat.block.ElectrodeHeadBlock.endFace(state).toYRot()));pose.translate(-.5, 0, -.5);
        // Leave the lid clear for the posts and keep both meters on the basin end face.
        pose.translate(0, -1, 0);
        {
            CachedBuffers.partial(METERS, state).light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
            needle(pose, buffers, state, 4.5f, 10.6f, .94f, -50 + 100 * display.value(VOLTS), 2.65f, light);
            needle(pose, buffers, state, 11.5f, 10.6f, .94f, -50 + 100 * display.value(AMPS), 2.65f, light);
            readout(pose, buffers, String.format(Locale.ROOT, "%.0f", owner.volts()), 4.5f, 8.61f, 4.3f, .93f, .92f, light);
            readout(pose, buffers, String.format(Locale.ROOT, "%.1f", owner.amps()), 11.5f, 8.61f, 4.3f, .93f, .92f, light);
            reflection(pose, buffers, 1.19f, 10.09f, 7.81f, 14.79f, 1.02f, light);
            reflection(pose, buffers, 8.19f, 10.09f, 14.81f, 14.79f, 1.02f, light);
        }
        pose.popPose();
    }

    private static void at(PoseStack pose, float x, float y, float proud) { pose.translate((16-x)/16, y/16, -proud/16); }

    private static void needle(PoseStack pose, MultiBufferSource buffers, BlockState state, float x, float y, float proud, float degrees, float length, int light) {
        pose.pushPose();at(pose, x, y, proud);pose.mulPose(Axis.ZP.rotationDegrees(degrees));pose.scale(1, length/4, 1);
        CachedBuffers.partial(NEEDLE, state).light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));pose.popPose();
    }

    private static void readout(PoseStack pose, MultiBufferSource buffers, String text, float x, float y, float width, float height, float proud, int light) {
        float advance = Math.min(width / Math.max(1, text.length()), height * .54f);
        float start = x - text.length()*advance/2;
        for (int n = 0; n < text.length(); n++) {
            int glyph = CHARACTERS.indexOf(text.charAt(n));if (glyph < 0) continue;
            quad(pose, buffers, RenderType.entityCutoutNoCull(READOUT), start+n*advance, y, start+(n+1)*advance, y+height, proud,
                glyph/16f, 0, (glyph+1)/16f, 1, 0xffffffff, light);
        }
    }

    private static void reflection(PoseStack pose, MultiBufferSource buffers, float x0, float y0, float x1, float y1, float proud, int light) {
        float tilt = Math.min(1, Math.abs(pose.last().normal().m20()));
        int alpha = 95 + (int) (tilt*90);
        quad(pose, buffers, RenderType.entityTranslucent(GLASS), x0, y0, x1, y1, proud,
            .08f+.04f*tilt,.03f,.92f+.04f*tilt,.97f,(alpha<<24)|0xf4f3e8,light);
    }

    private static void quad(PoseStack pose, MultiBufferSource buffers, RenderType type, float x0, float y0, float x1, float y1, float proud,
        float u0, float v0, float u1, float v1, int colour, int light) {
        var vertices = buffers.getBuffer(type);var frame=pose.last();
        vertices.addVertex(frame,(16-x0)/16,y0/16,-proud/16).setColor(colour).setUv(u0,v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(frame,0,0,-1);
        vertices.addVertex(frame,(16-x1)/16,y0/16,-proud/16).setColor(colour).setUv(u1,v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(frame,0,0,-1);
        vertices.addVertex(frame,(16-x1)/16,y1/16,-proud/16).setColor(colour).setUv(u1,v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(frame,0,0,-1);
        vertices.addVertex(frame,(16-x0)/16,y1/16,-proud/16).setColor(colour).setUv(u0,v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(frame,0,0,-1);
    }

}
