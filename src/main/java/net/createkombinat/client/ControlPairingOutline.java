package net.createkombinat.client;

import net.createmod.catnip.outliner.Outliner;
import net.createkombinat.CreateKombinat;
import net.createkombinat.control.ControlPairing;
import net.createkombinat.control.ProcessMeasurement;
import net.createkombinat.item.ControlPairingItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** While a pairing item is held, outlines the valve and the machine it has selected, the machine over its whole structure. */
@EventBusSubscriber(modid = CreateKombinat.MOD_ID, value = Dist.CLIENT)
public final class ControlPairingOutline {
    private static final int VALVE = 0x4fc3f7, MACHINE = 0x7bd957;
    private ControlPairingOutline() { }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        var level = minecraft.level;
        if (player == null || level == null) return;
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof ControlPairingItem)) continue;
            var selection = ControlPairing.read(stack);
            if (selection == null || !selection.dimension().equals(level.dimension().location())) return;
            if (selection.valve() != null) outline("valve", new AABB(selection.valve()), VALVE);
            var master = selection.master();
            if (master != null) {
                var be = level.getBlockEntity(master);
                outline("machine", be == null ? new AABB(master) : ProcessMeasurement.bounds(be).intersect(new AABB(master).inflate(16)), MACHINE);
            }
            return;
        }
    }

    private static void outline(String slot, AABB box, int colour) { Outliner.getInstance().showAABB(slot, box.inflate(1 / 64d)).colored(colour).lineWidth(1 / 16f); }
}
