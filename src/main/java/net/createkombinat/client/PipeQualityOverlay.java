package net.createkombinat.client;

import java.util.ArrayList;
import java.util.List;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import net.createkombinat.CreateKombinat;
import net.createkombinat.transport.FluidHazards;
import net.createkombinat.transport.PipeMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** What a fluid is and what a pipe, pump or tank holds, as temperature and pressure ranges: on this mod's buckets, on pipe, pump and tank items, and on Create's own pipes seen through goggles. */
public final class PipeQualityOverlay {
    private static final String PREFIX = "transport." + CreateKombinat.MOD_ID + ".";

    public static void tooltip(ItemTooltipEvent event) {
        var item = event.getItemStack().getItem();
        boolean shift = net.minecraft.client.gui.screens.Screen.hasShiftDown();
        if (item == net.createkombinat.registry.CEWorldFluids.STAINLESS_BUCKET.get()) {
            net.createkombinat.thermal.TankGrade.STAINLESS.tooltip(event.getToolTip(), shift);
            if (!shift) event.getToolTip().add(Component.translatable(PREFIX + "shift").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            return;
        }
        if (net.createkombinat.item.StainlessBuckets.marked(event.getItemStack()))
            event.getToolTip().add(Component.translatable("item.create_kombinat.stainless_steel_bucket").withStyle(net.minecraft.ChatFormatting.GRAY));
        if (item instanceof net.minecraft.world.item.BucketItem bucket
            && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(CreateKombinat.MOD_ID)) {
            var sample = new net.neoforged.neoforge.fluids.FluidStack(bucket.content, 1);
            var chemical = FluidHazards.of(sample);
            event.getToolTip().add(Component.translatable(PREFIX + "state", net.createkombinat.thermal.FluidState.describe(sample)));
            if (chemical.corrosive()) event.getToolTip().add(Component.translatable(PREFIX + "corrosive." + chemical.corrosion().name().toLowerCase(java.util.Locale.ROOT)));
            if (chemical.gas()) event.getToolTip().add(Component.translatable(PREFIX + "gas"));
        }
        if (!(item instanceof BlockItem block)) return;
        if (PipeMaterial.carrier(block.getBlock().defaultBlockState()) instanceof PipeMaterial material) material.tooltip(event.getToolTip(), shift);
        else if (net.createkombinat.thermal.TankGrade.of(block.getBlock()) instanceof net.createkombinat.thermal.TankGrade grade) grade.tooltip(event.getToolTip(), shift);
        else return;
        if (!shift) event.getToolTip().add(Component.translatable(PREFIX + "shift").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    /** Create's own pipes have no goggle readout of their own; this mod's pipes show the same lines through Create's goggle interface. */
    public static void goggles(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || !GogglesItem.isWearingGoggles(mc.player)
            || !(mc.hitResult instanceof BlockHitResult hit)) return;
        var state = mc.level.getBlockState(hit.getBlockPos());
        var material = PipeMaterial.pipe(state);
        var pipe = mc.level.getBlockEntity(hit.getBlockPos());
        if (material == null || !material.createPipe() || pipe instanceof com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation) return;
        List<Component> lines = new ArrayList<>();
        material.describe(lines, PipeMaterial.contents(pipe), mc.player.isShiftKeyDown());
        net.createkombinat.transport.ContainmentWear.addWarning(pipe, lines);
        int x = mc.getWindow().getGuiScaledWidth() / 2 + 20, y = mc.getWindow().getGuiScaledHeight() / 2 + 8;
        for (var line : lines) { event.getGuiGraphics().drawString(mc.font, line, x, y, 0xE9E6CF, true); y += 10; }
    }

    private PipeQualityOverlay() { }
}
