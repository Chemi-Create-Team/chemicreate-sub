package net.createkombinat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour.CTContext;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.createmod.catnip.render.FluidRenderHelper;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

/**
 * Draws the contents, rotating assembly and roof once from the vessel's controller.
 */
public class StirredTankRenderer extends SafeBlockEntityRenderer<StirredTankBlockEntity> {
    private static final float WALL = 2, MAX_ANGLE = 105;
    private static final PartialModel IMPELLER = PartialModel.of(CreateKombinat.location("block/stirred_tank/parts/internal/reactor_impeller_wide")),
        UPPER_IMPELLER = PartialModel.of(CreateKombinat.location("block/stirred_tank/parts/internal/reactor_impeller_blades"));
    private final Map<StirredTankBlockEntity, Swirl> swirls = new WeakHashMap<>();
    private static final class Swirl { float time, angle; }
    private static final PartialModel BEARING = PartialModel.of(CreateKombinat.location("block/stirred_tank/parts/shaft_bearing")),
        HATCH = PartialModel.of(CreateKombinat.location("block/stirred_tank/parts/hatch"));

    public static void init() { }

    public StirredTankRenderer(BlockEntityRendererProvider.Context context) { }

    @Override protected void renderSafe(StirredTankBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        ms.pushPose();
        var owner = be.getControllerBE();
        if (owner != null && owner.bored()) {
            var offset = be.getBlockPos().subtract(owner.getBlockPos());
            double x = 1.5 - offset.getX(), y = -offset.getY(), z = 1.5 - offset.getZ();
            float scale = StirredTankBlock.VISUAL_SCALE;
            ms.translate(x, y, z);
            ms.scale(scale, scale, scale);
            ms.translate(-x, -y, -z);
        }
        renderWindows(be, ms, buffer, light, overlay);
        if (be.isController()) renderVessel(be, partialTicks, ms, buffer, light, overlay);
        ms.popPose();
    }

    private void renderVessel(StirredTankBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        int width = be.getWidth(), height = be.getHeight();
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite top = atlas.apply(CreateKombinat.location("block/reactor/silver/top")), under = atlas.apply(CreateKombinat.location("block/reactor/steel")),
            edge = atlas.apply(CreateKombinat.location("block/stirred_tank/internal/steel")), fitting = atlas.apply(CreateKombinat.location("block/reactor/silver/frame"));
        // The bored 3x3 roof uses the same sheet layout with the hatch panel replaced by a rim around the bore.
        TextureAtlasSprite joined = width == 3 ? be.bored() ? atlas.apply(CreateKombinat.location(be.covered() ? "block/stirred_tank/stirred_cap_covered" : "block/stirred_tank/stirred_cap")) : PlantTankModels.VESSEL_CAP.getTarget() : width == 2 ? atlas.apply(CreateKombinat.location("block/stirred_tank/top_2")) : top;
        VertexConsumer vc = buffer.getBuffer(RenderType.solid());
        float span = width * 16, middle = span / 2;
        boolean bored = be.bored();
        // Only the stirred tank has the octagonal bore; the stirred tank keeps the square inside of an ordinary tank.
        if (bored) {
            var inner = atlas.apply(CreateKombinat.location("block/stirred_tank/internal/lining"));
            var dish = atlas.apply(CreateKombinat.location("block/stirred_tank/internal/dish"));
            StirredTankInterior.lining(ms, vc, height, windowMask(be, height), true, inner, dish, light, overlay);
            renderStirringAssembly(be, height, ms, vc, edge, atlas.apply(CreateKombinat.location("block/stirred_tank/internal/brace")), light, overlay);
        }
        if(width==1) {
            ms.pushPose();ms.translate(0,height-1,0);
            plate(vc,ms,WALL,WALL,16-WALL,16-WALL,16,top,under,light,overlay);
            ms.popPose();renderContents(be, partialTicks, width,height,ms,buffer,light,overlay);return;
        }
        box(vc, ms, middle - 2, -1, span - 7, middle + 2, 0, span - 3, fitting, fitting, edge, light, overlay);
        box(vc, ms, middle - 3, -2, span - 6, middle + 3, -1, span - 4, edge, edge, fitting, light, overlay);
        if (bored) {
            StirredTankInterior.boreRoof(ms, vc, height, edge, joined, be.covered(), light, overlay);
            renderContents(be, partialTicks, width, height, ms, buffer, light, overlay);
            return;
        }

        // Wide vessels keep a 22 px hatch in the middle of their joined top.
        float h0 = middle - StirredTankBlock.HATCH_HALF, h1 = middle + StirredTankBlock.HATCH_HALF;
        ms.pushPose();
        // Turn the vessel so that the hatch's hinge runs along its local north edge, on the top layer.
        ms.translate(width / 2f, height - 1, width / 2f);
        ms.mulPose(Axis.YP.rotationDegrees(180 - be.hinge().toYRot()));
        ms.translate(-width / 2f, 0, -width / 2f);
        squarePlate(vc, ms, span, h0, h1, joined, under, light, overlay);
        hole(vc, ms, h0, h1, edge, light, overlay);
        box(vc, ms, middle - 2, 15, h0 - 1, middle + 2, 17, h0 + 1, fitting, fitting, fitting, light, overlay);
        ms.translate(0, 1, h0 / 16);
        ms.mulPose(Axis.XP.rotationDegrees(-MAX_ANGLE * be.lidOpening(partialTicks)));
        ms.translate(0, -1, -h0 / 16);
        int hatchLight = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().offset(width / 2, height, width / 2));
        box(vc, ms, middle - 3, 16, h1 - 4, middle + 3, 17, h1 - 2, fitting, fitting, fitting, hatchLight, overlay);
        ms.translate(width / 2f - .5f, 0, width / 2f - .5f);
        CachedBuffers.partial(HATCH, be.getBlockState()).light(hatchLight).renderInto(ms, vc);
        ms.popPose();
        renderContents(be, partialTicks, width, height, ms, buffer, light, overlay);
    }

    /** The fixed top round the hatch: four strips inside the walls. */
    private static void squarePlate(VertexConsumer vc, PoseStack ms, float span, float h0, float h1, TextureAtlasSprite top, TextureAtlasSprite under, int light, int overlay) {
        float a = span == 48 ? 0 : WALL, b = span - a;
        plate(vc, ms, a, a, b, h0, span, top, under, light, overlay);
        plate(vc, ms, a, h1, b, b, span, top, under, light, overlay);
        plate(vc, ms, a, h0, h0, h1, span, top, under, light, overlay);
        plate(vc, ms, h1, h0, b, h1, span, top, under, light, overlay);
    }

    /** The 2 px rim round the hatch's opening, seen when it is open. */
    private static void hole(VertexConsumer vc, PoseStack ms, float h0, float h1, TextureAtlasSprite edge, int light, int overlay) {
        quad(vc, ms, edge, h0, 16, h0, h0, 14, h0, h1, 14, h0, h1, 16, h0, 0, 0, 16, 2, 0, 0, 1, light, overlay);
        quad(vc, ms, edge, h1, 16, h1, h1, 14, h1, h0, 14, h1, h0, 16, h1, 0, 0, 16, 2, 0, 0, -1, light, overlay);
        quad(vc, ms, edge, h0, 16, h1, h0, 14, h1, h0, 14, h0, h0, 16, h0, 0, 0, 16, 2, 1, 0, 0, light, overlay);
        quad(vc, ms, edge, h1, 16, h0, h1, 14, h0, h1, 14, h1, h1, 16, h1, 0, 0, 16, 2, -1, 0, 0, light, overlay);
    }

    /** A 2 px plate from y 14 to 16, split at block edges so each part takes its own block's share of the texture. */
    private static void plate(VertexConsumer vc, PoseStack ms, float x0, float z0, float x1, float z1, float span, TextureAtlasSprite top, TextureAtlasSprite under, int light, int overlay) {
        if (x0 >= x1 || z0 >= z1) return;
        for (float x = x0; x < x1; ) {
            float xe = Math.min(x1, (float) Math.floor(x / 16 + 1) * 16);
            for (float z = z0; z < z1; ) {
                float ze = Math.min(z1, (float) Math.floor(z / 16 + 1) * 16), u = x % 16, v = z % 16;
                if (span == 48) cap(vc, ms, x, z, xe, ze, 16, top, light, overlay);
                else up(vc, ms, x, z, xe, ze, 16, top, x * 16 / span, z * 16 / span, xe * 16 / span, ze * 16 / span, light, overlay);
                down(vc, ms, x, z, xe, ze, 14, under, u, v, u + xe - x, v + ze - z, light, overlay);
                z = ze;
            }
            x = xe;
        }
    }

    static int capTextureIndex(int x, int z) {
        var context = new CTContext();
        context.left = x > 0;context.right = x < 2;context.up = z > 0;context.down = z < 2;
        return PlantTankModels.VESSEL_CAP.getType().getTextureIndex(context);
    }

    private static void cap(VertexConsumer vc, PoseStack ms, float x0, float z0, float x1, float z1, float y, TextureAtlasSprite sprite, int light, int overlay) {
        int x = (int) x0 / 16, z = (int) z0 / 16, index = capTextureIndex(x, z);
        float u = index % 4 * 4, v = index / 4 * 4;
        up(vc, ms, x0, z0, x1, z1, y, sprite, u + (x0 - x * 16) / 4, v + (z0 - z * 16) / 4,
            u + (x1 - x * 16) / 4, v + (z1 - z * 16) / 4, light, overlay);
    }

    private static int windowMask(StirredTankBlockEntity be, int height) {
        if (!be.windowsEnabled()) return 0;
        int mask = 0;
        var centre = be.getBlockPos().offset(1, 0, 1);
        for (int layer = 0; layer < height; layer++) {
            for (int side = 0; side < StirredTankInterior.WINDOW_FACES.length; side++) {
                var face = StirredTankInterior.WINDOW_FACES[side];
                var pos = centre.above(layer).relative(face);
                if (!(be.getLevel().getBlockEntity(pos) instanceof StirredTankBlockEntity cell) || cell.getControllerBE() != be) continue;
                for (var opening : StirredTankWindowModel.profile(cell).openings())
                    if (opening.face() == face) mask |= 1 << (layer * 4 + side);
            }
        }
        return mask;
    }

    private static void renderStirringAssembly(StirredTankBlockEntity be, int height, PoseStack ms, VertexConsumer vc,
            TextureAtlasSprite steel, TextureAtlasSprite trim, int light, int overlay) {
        float roof = height * 16 - WALL;
        int baffleOutside = 24 - StirredTankBlock.BORE_RADIUS + 1;
        for (int side = 0; side < 4; side++) {
            ms.pushPose();
            ms.translate(1.5, 0, 1.5);
            ms.mulPose(Axis.YP.rotationDegrees(45 + side * 90));
            ms.translate(-1.5, 0, -1.5);
            for (float y = StirredTankInterior.SHOULDER; y < roof; ) {
                float end = Math.min(roof, (float) Math.floor(y / 16 + 1) * 16);
                box(vc, ms, 23.5f, y, baffleOutside, 24.5f, end, baffleOutside + 3, steel, steel, steel, light, overlay);
                y = end;
            }
            // The mounting cleat sits above the inspection slot and leaves the long plate off the wall.
            box(vc, ms, 23, roof - 2, baffleOutside - 1, 25, roof, baffleOutside + 1, steel, steel, steel, light, overlay);
            ms.popPose();
        }
        // Four fixed arms span the opening and meet the bearing without crossing the rotating shaft.
        float top = height * 16 - (be.covered() ? 0 : 2);
        for (int side = 0; side < 4; side++) {
            ms.pushPose();
            ms.translate(1.5, 0, 1.5);
            ms.mulPose(Axis.YP.rotationDegrees(side * 90));
            ms.translate(-1.5, 0, -1.5);
            box(vc, ms, 22, top, be.covered() ? 3 : 4, 26, top + 1.75f, 19, trim, steel, trim, light, overlay);
            ms.popPose();
        }

        float angle = AnimationTickHolder.getRenderTime(be.getLevel()) * be.rotationSpeed() * .3f % 360 * (float) Math.PI / 180;
        // Park the blades between the cross supports.
        float bladeAngle = angle + (float) Math.PI / 4;
        ms.pushPose();
        ms.translate(1, top / 16 - .25, 1);
        CachedBuffers.partial(BEARING, be.getBlockState()).light(light).renderInto(ms, vc);
        ms.translate(0, .25 - top / 16, 0);
        CachedBuffers.partial(IMPELLER, be.getBlockState()).rotateCentered(bladeAngle, Direction.UP).light(light).renderInto(ms, vc);
        ms.pushPose();
        ms.translate(0, .6875, 0);
        ms.scale(1, .3125f, 1);
        CachedBuffers.partial(com.simibubi.create.AllPartialModels.SHAFT, be.getBlockState()).rotateCentered(angle, Direction.UP).light(light).renderInto(ms, vc);
        ms.popPose();
        // A second set of blades on the same shaft higher up, as in a tall stirred tank, kept clear of the roof.
        ms.pushPose();
        ms.translate(0, (Math.min(height * 16 - 8, 29) - 8) / 16f, 0);
        if (height > 1) CachedBuffers.partial(UPPER_IMPELLER, be.getBlockState()).rotateCentered(bladeAngle, Direction.UP).light(light).renderInto(ms, vc);
        ms.popPose();
        ms.translate(.5, 0, .5);
        ms.mulPose(Axis.YP.rotation(angle));
        ms.translate(-.5, 0, -.5);
        for (int y = 1; y < height; y++) {
            ms.translate(0, 1, 0);
            CachedBuffers.partial(com.simibubi.create.AllPartialModels.SHAFT, be.getBlockState()).light(light).renderInto(ms, vc);
        }
        if (height > 1) {
            // Bridge the scaled shaft to the unchanged kinetic connection above the tank.
            ms.translate(0, 1, 0);
            ms.scale(1, height * (1 / StirredTankBlock.VISUAL_SCALE - 1), 1);
            CachedBuffers.partial(com.simibubi.create.AllPartialModels.SHAFT, be.getBlockState()).light(light).renderInto(ms, vc);
        }
        ms.popPose();
    }

    private void renderContents(StirredTankBlockEntity be, float partialTicks, int width, int height, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        var liquids = be.liquidLayers();
        var gases = be.gasLayers();
        long amount = liquids.stream().mapToLong(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum();
        float inset = WALL / 16, surface = inset;
        float depth = Math.min(1, (float) amount / be.getDisplayedCapacity()) * be.displayedFillScale() * (height - 2 * inset);
        depth = WetLiquidSurface.level(be, depth, partialTicks);
        renderItems(be, inset + depth, ms, buffer, light, overlay);
        var liquidBuffer = FluidRenderHelper.getFluidBuilder(buffer);
        for (int i = 0; i < liquids.size(); i++) {
            var fluid = liquids.get(i);
            float top = surface + depth * fluid.getAmount() / amount;
            var colored = TankLayerColors.tint(liquidBuffer, fluid, i, liquids.size() > 1);
            if (i == liquids.size() - 1 && be.bored() && be.leaching()) {
                float speed = be.rotationSpeed();
                float progress = Math.clamp(be.progress() / Math.max(1, be.cycleTicks()), 0f, 1f);
                float angle = AnimationTickHolder.getRenderTime(be.getLevel()) * speed * .3f % 360;
                float dip = Math.min((top - surface) * .3f, Math.abs(speed) / 2048f);
                StirredTankInterior.fluid(fluid, surface, top, colored, ms, light, overlay,
                    new StirredTankInterior.Leaching(liquidBuffer, progress, angle, dip, SuspensionView.of(be, be.suspensionField(), partialTicks)));
            } else renderLayer(fluid, width, be.bored(), surface, top, colored, ms, light, overlay);
            surface = top;
        }
        if (gases.isEmpty() || surface >= height - inset) return;
        long gasAmount = gases.stream().mapToLong(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum();
        float gasDepth = height - inset - surface, minSlice = gasDepth / (16 * gases.size());
        for (int i = 0; i < gases.size(); i++) {
            var gas = gases.get(i);
            float top = i == gases.size() - 1 ? height - inset : surface + minSlice + gasDepth * (15f / 16) * gas.getAmount() / gasAmount;
            if (!gas.is(net.createkombinat.registry.CEFluids.AIR_GAS.get())) {
                var vapour = TankLayerColors.tint(liquidBuffer, gas, i, gases.size() > 1);
                renderLayer(TankLayerColors.surface(gas), width, be.bored(), surface, top, vapour, ms, light, overlay);
            }
            surface = top;
        }
    }

    private static void renderLayer(FluidStack fluid, int width, boolean round, float bottom, float top, VertexConsumer vc, PoseStack ms, int light, int overlay) {
        if (round) StirredTankInterior.fluid(fluid, bottom, top, vc, ms, light, overlay, null);
        else {
            float inset = WALL / 16;
            NeoForgeCatnipServices.FLUID_RENDERER.renderFluidBox(fluid, inset, bottom, inset, width - inset, top, width - inset, vc, ms, light, false, true);
        }
    }

    private void renderItems(StirredTankBlockEntity be, float surface, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        int count = 0;
        for (int i = 0; i < be.displayedItemSlots(); i++) if (!be.displayedItem(i).isEmpty()) count++;
        if (count == 0) return;
        float time = AnimationTickHolder.getRenderTime(be.getLevel());
        Swirl swirl = swirls.computeIfAbsent(be, ignored -> new Swirl());
        // Like items in a basin under a mixer, the charge turns with the running stirrer.
        if (be.rotationSpeed() != 0) swirl.angle += Math.clamp(time - swirl.time, 0, 2) * Math.clamp(be.rotationSpeed() / 32, -4, 4) * .04f;
        swirl.time = time;
        boolean round = be.bored();
        float centre = be.getWidth() / 2f, y = Math.min(be.getHeight() - .3f, Math.max(.24f, surface + .06f));
        float radius = round ? StirredTankInterior.itemOrbit(y - .05f) : Math.min((be.getWidth() - .8f) / 2, 2);
        var renderer = Minecraft.getInstance().getItemRenderer();
        int index = 0;
        for (int i = 0; i < be.displayedItemSlots(); i++) {
            var stack = be.displayedItem(i);
            if (stack.isEmpty()) continue;
            float angle = index * 2.399963f + swirl.angle, distance = radius * (float) Math.sqrt((index + .5f) / count);
            float bob = surface > WALL / 16 ? (float) Math.sin(time * .09f + index * 1.7f) * .015f : 0;
            ms.pushPose();
            ms.translate(centre + Math.cos(angle) * distance, y + bob, centre + Math.sin(angle) * distance);
            ms.mulPose(Axis.YP.rotation(angle));
            if (!renderer.getModel(stack, be.getLevel(), null, i).isGui3d()) ms.mulPose(Axis.XP.rotationDegrees(90));
            float scale = round ? .48f : .65f;
            ms.scale(scale, scale, scale);
            renderer.renderStatic(stack, ItemDisplayContext.GROUND, light, overlay, ms, buffer, be.getLevel(), i);
            ms.popPose();
            index++;
        }
    }

    private static void renderWindows(StirredTankBlockEntity be, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        var openings = StirredTankWindowModel.profile(be).openings();
        if (openings.isEmpty()) return;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var owner = be.getControllerBE();
        var glass = atlas.apply(CreateKombinat.location(owner != null && owner.getHeight() == 1
            ? "block/tank/stainless_steel_tank_window_single" : "block/tank/stainless_steel_tank_window"));
        var frost = atlas.apply(CreateKombinat.location("block/stirred_tank/window_frost"));
        var trim = atlas.apply(CreateKombinat.location("block/stirred_tank/internal/steel"));
        var metal = buffer.getBuffer(RenderType.solid());
        float ice = owner == null ? 0 : owner.frostLevel();
        for (var opening : openings) {
            AABB b = opening.box();
            if (b.minY > 0) face(metal, ms, new AABB(b.minX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ), Direction.UP, trim, light, overlay);
            if (b.maxY < 1) face(metal, ms, new AABB(b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ), Direction.DOWN, trim, light, overlay);
            if (opening.face().getAxis() == Direction.Axis.Z) {
                if (b.minX > 0) face(metal, ms, new AABB(b.minX, b.minY, b.minZ, b.minX, b.maxY, b.maxZ), Direction.EAST, trim, light, overlay);
                if (b.maxX < 1) face(metal, ms, new AABB(b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ), Direction.WEST, trim, light, overlay);
            } else {
                if (b.minZ > 0) face(metal, ms, new AABB(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ), Direction.SOUTH, trim, light, overlay);
                if (b.maxZ < 1) face(metal, ms, new AABB(b.minX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ), Direction.NORTH, trim, light, overlay);
            }
        }
        var pane = buffer.getBuffer(RenderType.cutoutMipped());
        for (var opening : openings) {
            AABB b = opening.box();
            double plane = opening.face().getAxis() == Direction.Axis.X ? (b.minX + b.maxX) / 2 : (b.minZ + b.maxZ) / 2;
            AABB flat = opening.face().getAxis() == Direction.Axis.X ? new AABB(plane, b.minY, b.minZ, plane, b.maxY, b.maxZ)
                : new AABB(b.minX, b.minY, plane, b.maxX, b.maxY, plane);
            tankWindow(be, pane, ms, flat, opening.face(), glass, light, overlay);
        }
        if (ice <= 0) return;
        var frozen = new VertexConsumerWrapper(FluidRenderHelper.getFluidBuilder(buffer)) {
            @Override public VertexConsumer setColor(int r, int g, int b, int a) { parent.setColor(r, g, b, (int) (a * ice));return this; }
        };
        for (var opening : openings) {
            AABB b = opening.box();
            double plane = opening.face().getAxis() == Direction.Axis.X ? (b.minX + b.maxX) / 2 : (b.minZ + b.maxZ) / 2;
            AABB flat = opening.face().getAxis() == Direction.Axis.X ? new AABB(plane, b.minY, b.minZ, plane, b.maxY, b.maxZ)
                : new AABB(b.minX, b.minY, plane, b.maxX, b.maxY, plane);
            var offset = opening.face();
            var outer = flat.move(offset.getStepX() * .0005, 0, offset.getStepZ() * .0005);
            var inner = flat.move(-offset.getStepX() * .0005, 0, -offset.getStepZ() * .0005);
            face(frozen, ms, outer, offset, frost, light, overlay);
            face(frozen, ms, inner, offset.getOpposite(), frost, light, overlay);
        }
    }

    private static void tankWindow(StirredTankBlockEntity be, VertexConsumer vc, PoseStack ms, AABB b, Direction face, TextureAtlasSprite sprite, int light, int overlay) {
        var owner = be.getControllerBE();
        if (owner == null) return;
        int layer = be.getBlockPos().getY() - owner.getBlockPos().getY();
        int column = face.getAxis() == Direction.Axis.X ? be.getBlockPos().getZ() - owner.getBlockPos().getZ() : be.getBlockPos().getX() - owner.getBlockPos().getX();
        float low = (float) (face.getAxis() == Direction.Axis.X ? b.minZ : b.minX) * 16;
        float high = (float) (face.getAxis() == Direction.Axis.X ? b.maxZ : b.maxX) * 16;
        float u0 = face == Direction.NORTH || face == Direction.EAST ? owner.getWidth() * 8 + 4 - column * 16 - high : column * 16 + low - (owner.getWidth() * 8 - 4);
        if (layer > 0 && layer < owner.getHeight() - 1) u0 += 8;
        float u1 = u0 + high - low;
        float v0 = owner.getHeight() == 1 ? 0 : layer == 0 ? 4 : 0;
        if (owner.bored() && layer == 0) v0 += StirredTankBlock.DISH_RIM_HEIGHT - 4;
        float v1 = owner.getHeight() == 1 ? 8 : layer == owner.getHeight() - 1 ? 12 : 16;
        windowQuad(vc, ms, b, face, sprite, u0, v0, u1, v1, light, overlay);
        windowQuad(vc, ms, b, face.getOpposite(), sprite, u0, v0, u1, v1, light, overlay);
    }

    private static void windowQuad(VertexConsumer vc, PoseStack ms, AABB b, Direction face, TextureAtlasSprite sprite, float u0, float v0, float u1, float v1, int light, int overlay) {
        float x = (float) b.minX * 16, y = (float) b.minY * 16, z = (float) b.minZ * 16, X = (float) b.maxX * 16, Y = (float) b.maxY * 16, Z = (float) b.maxZ * 16;
        switch (face) {
            case NORTH -> quad(vc, ms, sprite, X, Y, z, X, y, z, x, y, z, x, Y, z, u0, v0, u1, v1, 0, 0, -1, light, overlay);
            case SOUTH -> quad(vc, ms, sprite, x, Y, Z, x, y, Z, X, y, Z, X, Y, Z, u0, v0, u1, v1, 0, 0, 1, light, overlay);
            case WEST -> quad(vc, ms, sprite, x, Y, z, x, y, z, x, y, Z, x, Y, Z, u0, v0, u1, v1, -1, 0, 0, light, overlay);
            case EAST -> quad(vc, ms, sprite, X, Y, Z, X, y, Z, X, y, z, X, Y, z, u0, v0, u1, v1, 1, 0, 0, light, overlay);
            default -> throw new IllegalArgumentException("A tank window must face a side");
        }
    }

    private static void face(VertexConsumer vc, PoseStack ms, AABB b, Direction face, TextureAtlasSprite sprite, int light, int overlay) {
        float x = (float) b.minX * 16, y = (float) b.minY * 16, z = (float) b.minZ * 16, X = (float) b.maxX * 16, Y = (float) b.maxY * 16, Z = (float) b.maxZ * 16;
        switch (face) {
            case UP -> up(vc, ms, x, z, X, Z, Y, sprite, x, z, X, Z, light, overlay);
            case DOWN -> down(vc, ms, x, z, X, Z, y, sprite, x, z, X, Z, light, overlay);
            case NORTH -> quad(vc, ms, sprite, X, Y, z, X, y, z, x, y, z, x, Y, z, x, 16 - Y, X, 16 - y, 0, 0, -1, light, overlay);
            case SOUTH -> quad(vc, ms, sprite, x, Y, Z, x, y, Z, X, y, Z, X, Y, Z, x, 16 - Y, X, 16 - y, 0, 0, 1, light, overlay);
            case WEST -> quad(vc, ms, sprite, x, Y, z, x, y, z, x, y, Z, x, Y, Z, z, 16 - Y, Z, 16 - y, -1, 0, 0, light, overlay);
            case EAST -> quad(vc, ms, sprite, X, Y, Z, X, y, Z, X, y, z, X, Y, z, z, 16 - Y, Z, 16 - y, 1, 0, 0, light, overlay);
        }
    }

    private static void box(VertexConsumer vc, PoseStack ms, float x0, float y0, float z0, float x1, float y1, float z1, TextureAtlasSprite top, TextureAtlasSprite bottom,
        TextureAtlasSprite side, int light, int overlay) {
        up(vc, ms, x0, z0, x1, z1, y1, top, 0, 0, x1 - x0, z1 - z0, light, overlay);
        down(vc, ms, x0, z0, x1, z1, y0, bottom, 0, 0, x1 - x0, z1 - z0, light, overlay);
        quad(vc, ms, side, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, x1 - x0, y1 - y0, 0, 0, -1, light, overlay);
        quad(vc, ms, side, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, x1 - x0, y1 - y0, 0, 0, 1, light, overlay);
        quad(vc, ms, side, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, 0, 0, z1 - z0, y1 - y0, -1, 0, 0, light, overlay);
        quad(vc, ms, side, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 0, 0, z1 - z0, y1 - y0, 1, 0, 0, light, overlay);
    }

    private static void up(VertexConsumer vc, PoseStack ms, float x0, float z0, float x1, float z1, float y, TextureAtlasSprite sprite, float u0, float v0, float u1, float v1, int light, int overlay) {
        quad(vc, ms, sprite, x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0, u0, v0, u1, v1, 0, 1, 0, light, overlay);
    }

    private static void down(VertexConsumer vc, PoseStack ms, float x0, float z0, float x1, float z1, float y, TextureAtlasSprite sprite, float u0, float v0, float u1, float v1, int light, int overlay) {
        quad(vc, ms, sprite, x0, y, z1, x0, y, z0, x1, y, z0, x1, y, z1, u0, v1, u1, v0, 0, -1, 0, light, overlay);
    }

    /** Corners in pixels, in vanilla's face order; the texture runs u0 to u1 from the first corner pair to the last, v0 to v1 top to bottom. */
    private static void quad(VertexConsumer vc, PoseStack ms, TextureAtlasSprite sprite, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
        float dx, float dy, float dz, float u0, float v0, float u1, float v1, float nx, float ny, float nz, int light, int overlay) {
        var pose = ms.last();
        float su0 = sprite.getU(u0 / 16), su1 = sprite.getU(u1 / 16), sv0 = sprite.getV(v0 / 16), sv1 = sprite.getV(v1 / 16);
        vertex(vc, pose, ax, ay, az, su0, sv0, nx, ny, nz, light, overlay);
        vertex(vc, pose, bx, by, bz, su0, sv1, nx, ny, nz, light, overlay);
        vertex(vc, pose, cx, cy, cz, su1, sv1, nx, ny, nz, light, overlay);
        vertex(vc, pose, dx, dy, dz, su1, sv0, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int overlay) {
        vc.addVertex(pose, x / 16, y / 16, z / 16).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
