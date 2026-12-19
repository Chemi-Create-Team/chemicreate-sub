package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.createkombinat.block.DcsTerminalBlock;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import com.mojang.math.Axis;

/**
 * The four mini screens on a terminal's face. They are drawn in the frame of the floor model (front = +y, top toward +z, right toward -x), turned like the blockstate turns it:
 * a brass-framed dark screen with the node's tag, a bar (level or opening), and a blinking red frame on alarm.
 */
public class DcsTerminalRenderer extends SafeBlockEntityRenderer<DcsTerminalBlockEntity> {
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int BRASS=0xb8913f,SCREEN=0x0b1830,TRACK=0x2a3550,BAR=0x4fd1ff,TEXT=0xd8ecff,RED=0xdc3c32,BLINK_TICKS=10;
    private static final float TOP=2/16f,SIZE=8/16f,PX=1/16f;

    public DcsTerminalRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(DcsTerminalBlockEntity be,float partialTicks,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var state=be.getBlockState();
        boolean blink=(be.getLevel().getGameTime()/BLINK_TICKS)%2==0;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(DcsTerminalBlock.turn(state));
        pose.translate(-.5,-.5,-.5);
        for (int i=0;i<4;i++) {
            var slot=be.slots[i];
            if (!slot.present) continue;
            // The text switches the buffer source to the font's render type, so the quads' buffer is fetched again for every slot.
            var quads=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
            float x=(1-(i&1))*SIZE,z=(1-(i>>1))*SIZE;
            quad(quads,pose,x+.5f*PX,z+.5f*PX,x+7.5f*PX,z+7.5f*PX,TOP+.0005f,slot.alarm && blink ? RED : BRASS,light);
            quad(quads,pose,x+1*PX,z+1*PX,x+7*PX,z+7*PX,TOP+.001f,SCREEN,LightTexture.FULL_BRIGHT);
            if (!Float.isNaN(slot.bar)) {
                quad(quads,pose,x+1.5f*PX,z+1.5f*PX,x+6.5f*PX,z+2.5f*PX,TOP+.0015f,TRACK,LightTexture.FULL_BRIGHT);
                quad(quads,pose,x+(6.5f-5*Math.clamp(slot.bar,0f,1f))*PX,z+1.5f*PX,x+6.5f*PX,z+2.5f*PX,TOP+.002f,BAR,LightTexture.FULL_BRIGHT);
            }
            text(slot.label.isEmpty() ? slot.name : slot.label,x,z,pose,buffers);
        }
        pose.popPose();
    }

    /** A quad on the plate's front, seen from above (+y): counter-clockwise from there. */
    private static void quad(VertexConsumer v,PoseStack pose,float x1,float z1,float x2,float z2,float y,int rgb,int light) {
        var m=pose.last();
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        v.addVertex(m,x1,y,z2).setColor(r,g,b,255).setUv(0,0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,1,0);
        v.addVertex(m,x2,y,z2).setColor(r,g,b,255).setUv(0,0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,1,0);
        v.addVertex(m,x2,y,z1).setColor(r,g,b,255).setUv(0,0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,1,0);
        v.addVertex(m,x1,y,z1).setColor(r,g,b,255).setUv(0,0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,1,0);
    }

    /** The name centered in the upper part of the screen, shrunk to fit 5 px; {@code x}, {@code z} is the slot's corner. */
    private static void text(String text,float x,float z,PoseStack pose,MultiBufferSource buffers) {
        if (text.isEmpty()) return;
        var font=Minecraft.getInstance().font;
        float scale=Math.min(5*PX/font.width(text),3*PX/font.lineHeight);
        pose.pushPose();
        pose.translate(x+4*PX,TOP+.0025f,z+5*PX);
        // Font x runs right and y down; on the plate the viewer's right is -x and down is -z.
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(scale,scale,scale);
        font.drawInBatch(text,-font.width(text)/2f,-font.lineHeight/2f,TEXT,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
