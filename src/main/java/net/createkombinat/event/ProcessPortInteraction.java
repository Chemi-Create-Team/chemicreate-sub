package net.createkombinat.event;

import com.simibubi.create.AllItems;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ProcessPorts;
import net.createkombinat.block.entity.GasifierBlockEntity;
import net.createkombinat.block.entity.TankCasingBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@EventBusSubscriber(modid = CreateKombinat.MOD_ID)
public final class ProcessPortInteraction {
    private ProcessPortInteraction() { }

    @SubscribeEvent
    public static void use(PlayerInteractEvent.RightClickBlock event) {
        var level = event.getLevel();
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getEntity().isSpectator()
            || !level.mayInteract(event.getEntity(), event.getPos())) return;
        var be = level.getBlockEntity(event.getPos());
        var face = event.getFace();
        if (be == null || face == null || !ProcessPorts.plant(be)) return;
        var player = event.getEntity();
        var held = event.getItemStack();
        boolean emptyHands = held.isEmpty() && player.getOffhandItem().isEmpty();
        var kind = ProcessPorts.at(be, face);
        if (kind != ProcessPorts.Kind.HATCH) return;
        var handler = ProcessPorts.items(be, face);
        if (handler == null) return;
        if (emptyHands && player.isShiftKeyDown()) {
            var taken = extract(be, handler, face, true);
            if (taken.isEmpty()) return;
            if (!level.isClientSide) {
                taken = extract(be, handler, face, false);
                if (!taken.isEmpty() && !player.addItem(taken)) player.drop(taken, false);
            }
        } else {
            if (held.isEmpty() || player.isShiftKeyDown() || held.is(AllItems.WRENCH.get())) return;
            var offered = held.copyWithCount(1);
            if (!ItemHandlerHelper.insertItemStacked(handler, offered, true).isEmpty()) return;
            if (!level.isClientSide && ItemHandlerHelper.insertItemStacked(handler, offered, false).isEmpty() && !player.isCreative()) held.shrink(1);
        }
        if (!level.isClientSide) level.playSound(null, be.getBlockPos(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .5f, 1.2f);
        consume(event);
    }

    private static ItemStack extract(BlockEntity be, net.neoforged.neoforge.items.IItemHandler handler, Direction face, boolean simulate) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            var taken = handler.extractItem(slot, 64, simulate);
            if (!taken.isEmpty()) return taken;
        }
        if (be instanceof GasifierBlockEntity gasifier) return gasifier.takeIdleFeed(face, simulate);
        if (be instanceof TankCasingBlockEntity casing && casing.clarifier() != null) return casing.clarifier().takeFlocculant(simulate);
        return ItemStack.EMPTY;
    }

    private static void consume(PlayerInteractEvent.RightClickBlock event) {
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }
}
