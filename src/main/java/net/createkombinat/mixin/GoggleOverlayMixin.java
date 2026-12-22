package net.createkombinat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.equipment.goggles.GoggleOverlayRenderer;
import java.util.List;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.client.ProcessGoggles;
import net.createkombinat.registry.CEReactor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Create draws the goggle icon over the left of the tooltip; lines that do not start with its indent are hidden behind it. */
@Mixin(value = GoggleOverlayRenderer.class, remap = false)
public class GoggleOverlayMixin {
    @WrapOperation(method = "renderOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;", remap = true))
    private static BlockEntity createKombinat$largePressFrame(ClientLevel level, BlockPos pos, Operation<BlockEntity> original) {
        return original.call(level, ProcessGoggles.target(level, pos));
    }

    @WrapOperation(method = "renderOverlay", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/api/equipment/goggles/IHaveGoggleInformation;addToGoggleTooltip(Ljava/util/List;Z)Z"))
    private static boolean createKombinat$indent(IHaveGoggleInformation goggles, List<Component> tooltip, boolean sneaking, Operation<Boolean> original) {
        if (goggles instanceof BatteryTerminalBlockEntity battery) {
            var hit = Minecraft.getInstance().hitResult;
            return battery.addToGoggleTooltip(tooltip, sneaking, hit instanceof BlockHitResult blockHit ? blockHit : null);
        }
        original.call(goggles, tooltip, sneaking);
        if (goggles instanceof BlockEntity source) ProcessGoggles.add(source, tooltip, sneaking);
        tooltip.replaceAll(line -> line.getString().isEmpty() || line.getString().startsWith(" ") ? line : Component.literal("    ").append(line));
        // Create removes a separator when this returns true, but only adds it for nonempty lists.
        return !tooltip.isEmpty();
    }

    @WrapOperation(method = "renderOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;guiWidth()I"))
    private static int createKombinat$fitWidth(GuiGraphics graphics, Operation<Integer> original, @Local(name = "be") BlockEntity source,
        @Local(name = "tooltipTextWidth") int textWidth, @Local(name = "tooltipHeight") int textHeight, @Share("tooltipScale") LocalFloatRef scale) {
        int width = original.call(graphics);
        boolean stirred = source instanceof StirredTankBlockEntity vessel && vessel.stirred();
        if (!stirred && !(source instanceof AbsorptionTowerBlockEntity) && (source == null || !source.getBlockState().is(CEReactor.LARGE_ABSORPTION_RING.get()))) return width;
        float fit = Math.min(1, (float) width / (textWidth + 40));
        if (stirred) fit = Math.min(fit, (float) graphics.guiHeight() / (textHeight + 40));
        if (fit >= 1) return width;
        // Create has already pushed this pose. Size and place the icon and tooltip together.
        graphics.pose().scale(fit, fit, 1);
        scale.set(fit);
        return Mth.floor(width / fit);
    }

    @WrapOperation(method = "renderOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;guiHeight()I"))
    private static int createKombinat$fitHeight(GuiGraphics graphics, Operation<Integer> original, @Share("tooltipScale") LocalFloatRef scale) {
        int height = original.call(graphics);
        float fit = scale.get();
        return fit > 0 ? Mth.floor(height / fit) : height;
    }
}
