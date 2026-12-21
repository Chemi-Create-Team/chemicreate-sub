package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.FluidRenderHelper;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.WetProcessBlockEntity;
import net.createkombinat.registry.CEWetProcessing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid = CreateKombinat.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WetProcessRenderer extends KineticBlockEntityRenderer<WetProcessBlockEntity> {
    private static final ResourceLocation SLURRY_SPRITE = CreateKombinat.location("block/wet_processing/slurry_still");
    private static final ResourceLocation CLOUD_SPRITE = CreateKombinat.location("block/wet_processing/clarifier_cloud");
    private static final PartialModel SHAFT = part("shaft"), BRIDGE = part("bridge"), SCRAPER = part("scraper"), WELL = part("feedwell");
    private static PartialModel part(String name) { return PartialModel.of(CreateKombinat.location("block/wet_processing/" + name)); }
    public static void init() { }
    public WetProcessRenderer(BlockEntityRendererProvider.Context context) { super(context); }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) { event.registerBlockEntityRenderer(CEWetProcessing.DRIVE_ENTITY.get(), WetProcessRenderer::new); }
    @Override protected void renderSafe(WetProcessBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!be.formed() || be.width() == 0) return;
        pose.pushPose();
        pose.translate(.5, 1 - be.height(), .5);
        TankShell.draw(pose, buffers, be.width(), be.height(), light, overlay);
        pose.popPose();
        float time = AnimationTickHolder.getRenderTime(be.getLevel());
        float angle = (time * be.getSpeed() * 3 / 10) % 360;
        float depth = be.height() - 1.25f, bottom = 2 - be.height() + .125f;
        draw(BRIDGE, be, pose, buffers, light, 0, .8f, 0, be.width(), 1, 1, angle);
        draw(SCRAPER, be, pose, buffers, light, 0, bottom + .15f, 0, be.width() - (be.width() % 2 == 0 ? 3 : 2), 1, 1, angle);
        draw(SHAFT, be, pose, buffers, light, 0, bottom, 0, 1, depth + .8f, 1, angle);
        FluidStack dirty = be.tanks[0].getFluid();
        FluidStack clear = be.tanks[2].getFluid();
        FluidStack heavy = be.tanks[1].getFluid();
        int amount = dirty.getAmount() + clear.getAmount() + heavy.getAmount();
        float fill = WetLiquidSurface.level(be, Math.min(1f, (float) amount / be.capacity()), partialTicks);
        float top = bottom + fill * depth;
        float collarCenter = Math.clamp(top, bottom + .75f, .5f);
        float lip = Math.min(.79f, Math.max(collarCenter + .25f, top + .04f));
        float skirt = collarCenter - .3125f;
        draw(WELL, be, pose, buffers, light, 0, bottom + .35f, 0, .75f, skirt - bottom - .35f, .75f, 0);
        ClarifierFeedwell.draw(pose, buffers, skirt, lip, light, overlay);
        if (fill <= 0) return;
        float bed = bottom + Math.min(.14f, Math.min(fill * depth * .8f, depth * heavy.getAmount() / be.capacity()
            + .125f * be.items.getStackInSlot(4).getCount() / 64));
        int sediment = 0xff000000 | WetLiquidSurface.tint(heavy, 0x594639);
        int water = dirty.isEmpty() && clear.isEmpty() ? sediment & 0xffffff : WetLiquidSurface.tint(clear, 0x91bdcf);
        float density = Math.min(1f, dirty.getAmount() / (amount * .05f));
        // Fine particles veil the floor before the first solid tailings item accumulates.
        bed = Math.max(bed, bottom + Math.min(fill * depth * .5f, density / 64));
        float phase = (time % 240) * ((float) Math.PI * 2 / 240);
        var field = SuspensionView.of(be, be.suspensionField(), time % 1);
        var shape = ClarifierSurface.of(be.width());
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        pose.pushPose();pose.translate(.5, 0, .5);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-be.getBlockState().getValue(net.createkombinat.block.WetProcessDriveBlock.FACING).toYRot()));
        pose.translate(-.5, 0, -.5);
        if (bed > bottom) shape.drawBed(field, buffers.getBuffer(RenderType.solid()), pose.last(), atlas.apply(SLURRY_SPRITE), bed,
            Math.min(.018f, (bed - bottom) * .25f), phase, sediment, light, overlay);
        shape.drawTop(FluidRenderHelper.getFluidBuilder(buffers), pose.last(), atlas.apply(CLOUD_SPRITE), top + .004f,
            field, angle, water, density, light, overlay);
        pose.popPose();
    }
    private static void draw(PartialModel model, WetProcessBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light,
        float x, float y, float z, float sx, float sy, float sz, float angle) {
        pose.pushPose();pose.translate(.5 + x, y, .5 + z);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(angle));pose.scale(sx, sy, sz);pose.translate(-.5, 0, -.5);
        CachedBuffers.partial(model, be.getBlockState()).light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));pose.popPose();
    }
    @Override public AABB getRenderBoundingBox(WetProcessBlockEntity be) { return be.getRenderBoundingBox(); }
}
