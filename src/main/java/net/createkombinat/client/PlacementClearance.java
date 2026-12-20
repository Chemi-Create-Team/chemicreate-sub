package net.createkombinat.client;

import net.createmod.catnip.outliner.Outliner;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ProtrudingShapePlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = CreateKombinat.MOD_ID, value = Dist.CLIENT)
public final class PlacementClearance {
    private record Obstacle(net.minecraft.core.BlockPos pos) {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !(mc.hitResult instanceof BlockHitResult hit)
            || hit.getType() != HitResult.Type.BLOCK) return;
        for (var hand : InteractionHand.values()) {
            var stack = mc.player.getItemInHand(hand);
            if (!(stack.getItem() instanceof BlockItem item)) continue;
            var block = item.getBlock();
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(CreateKombinat.MOD_ID)) return;
            var context = new BlockPlaceContext(mc.player, hand, stack, hit);
            if (!context.canPlace()) return;
            var state = block.getStateForPlacement(context);
            if (state == null) return;
            var blocked = ProtrudingShapePlacement.obstructions(context, state);
            if (blocked.isEmpty()) return;
            var pos = context.getClickedPos();
            var outlines = Outliner.getInstance();
            outlines.showAABB(PlacementClearance.class, state.getShape(mc.level, pos).bounds().move(pos))
                .colored(0xffcc44).lineWidth(1 / 32f);
            for (var cell : blocked)
                outlines.showAABB(new Obstacle(cell), new AABB(cell).inflate(.01)).colored(0xff4838).lineWidth(1 / 16f);
            return;
        }
    }
}
