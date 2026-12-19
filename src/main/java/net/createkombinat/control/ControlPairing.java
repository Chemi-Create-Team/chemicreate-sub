package net.createkombinat.control;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.SmartControlPipeBlock;
import net.createkombinat.block.entity.InstrumentPanelBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.item.ControlPairingItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Pairing like Create's mechanical arm: with an instrument panel in hand, right-clicking a smart control pipe selects the valve and
 * right-clicking a measurable machine selects the target; clicking the same one again deselects it. With a smart control pipe in hand
 * only the machine can be selected. The selection rides on the held stack, so every client sees it to draw the outlines, and placing the
 * item links the new block ({@link #placed}). A sneaking click places as usual.
 */
@EventBusSubscriber(modid=CreateKombinat.MOD_ID)
public final class ControlPairing {
    /** How far a valve and a machine may be from the block being placed. */
    public static final int RANGE=64;
    private static final String TAG="control_pairing";
    /** What a stack has selected; null where nothing is. */
    public record Selection(ResourceLocation dimension,BlockPos valve,BlockPos master) { }
    private ControlPairing() { }

    public static Selection read(ItemStack stack) {
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if (data==null || !data.getUnsafe().contains(TAG)) return null;
        var tag=data.getUnsafe().getCompound(TAG);
        return new Selection(ResourceLocation.parse(tag.getString("dimension")),NbtUtils.readBlockPos(tag,"valve").orElse(null),NbtUtils.readBlockPos(tag,"master").orElse(null));
    }
    private static void write(ItemStack stack,Selection selection) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,data -> {
            data.remove(TAG);
            if (selection==null || selection.valve()==null && selection.master()==null) return;
            var tag=new net.minecraft.nbt.CompoundTag();
            tag.putString("dimension",selection.dimension().toString());
            if (selection.valve()!=null) tag.put("valve",NbtUtils.writeBlockPos(selection.valve()));
            if (selection.master()!=null) tag.put("master",NbtUtils.writeBlockPos(selection.master()));
            data.put(TAG,tag);
        });
        if (stack.get(DataComponents.CUSTOM_DATA).isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
    }
    /** The selection made in this dimension, or null. */
    private static Selection here(Level level,ItemStack stack) {
        var selection=read(stack);
        return selection!=null && selection.dimension().equals(level.dimension().location()) ? selection : null;
    }

    /** Whether a click on this block selects it for the held item rather than placing. Both sides ask, so the client does not place a block the server would not. */
    public static boolean selects(Level level,BlockPos pos,boolean panel) {
        return level.getBlockState(pos).getBlock() instanceof SmartControlPipeBlock || ProcessMeasurement.master(level,pos)!=null;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void click(PlayerInteractEvent.RightClickBlock event) {
        var player=event.getEntity();var stack=event.getItemStack();
        if (!(stack.getItem() instanceof ControlPairingItem item) || player.isShiftKeyDown() || player.isSpectator() || !selects(event.getLevel(),event.getPos(),item.panel())) return;
        if (!event.getLevel().isClientSide) select(player,stack,event.getPos(),item.panel());
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** Selects or deselects what the clicked block stands for. */
    public static void select(Player player,ItemStack stack,BlockPos clicked,boolean panel) {
        var level=player.level();var selection=here(level,stack);
        BlockPos valve=selection==null ? null : selection.valve(),master=selection==null ? null : selection.master();
        if (panel && level.getBlockState(clicked).getBlock() instanceof SmartControlPipeBlock) {
            boolean off=clicked.equals(valve);valve=off ? null : clicked.immutable();
            message(player,off ? "select.valve_off" : "select.valve",clicked);
        } else if (!panel && level.getBlockState(clicked).getBlock() instanceof SmartControlPipeBlock) {
            // With a smart control pipe in hand another valve is the one the new valve follows in ratio.
            boolean off=clicked.equals(master);master=off ? null : clicked.immutable();
            message(player,off ? "select.leader_off" : "select.leader",clicked);
        } else {
            var found=ProcessMeasurement.master(level,clicked);
            if (found==null) { player.displayClientMessage(Component.translatable(ControlText.KEY+"select.not_measurable"),true);return; }
            boolean off=found.equals(master);master=off ? null : found;
            player.displayClientMessage(Component.translatable(ControlText.KEY+(off ? "select.machine_off" : "select.machine"),level.getBlockState(found).getBlock().getName(),found.getX(),found.getY(),found.getZ()),true);
        }
        write(stack,new Selection(level.dimension().location(),valve,master));
    }
    private static void message(Player player,String key,BlockPos pos) {
        player.displayClientMessage(Component.translatable(ControlText.KEY+key,pos.getX(),pos.getY(),pos.getZ()),true);
    }

    /** The item has just placed its block at `at`: links it with what the stack had selected, then clears the selection. */
    public static void placed(ServerLevel level,BlockPos at,Selection selection,Player player,boolean panel) {
        if (selection==null || !selection.dimension().equals(level.dimension().location())) return;
        var master=selection.master();var valve=selection.valve();
        if (master==null || panel && valve==null) { player.displayClientMessage(Component.translatable(ControlText.KEY+(panel ? "place.incomplete" : "place.unlinked")),true);return; }
        if (!level.hasChunkAt(master) || !at.closerThan(master,RANGE) || panel && (!level.hasChunkAt(valve) || !at.closerThan(valve,RANGE))) { player.displayClientMessage(Component.translatable(ControlText.KEY+"place.range",RANGE),true);return; }
        boolean linked;
        if (panel) linked=level.getBlockEntity(valve) instanceof SmartControlPipeBlockEntity pipe && level.getBlockEntity(at) instanceof InstrumentPanelBlockEntity board && ControlLinking.linkRemote(pipe,board,master);
        else linked=level.getBlockEntity(at) instanceof SmartControlPipeBlockEntity pipe && ControlLinking.linkLocal(pipe,master);
        player.displayClientMessage(Component.translatable(ControlText.KEY+(linked ? panel ? "place.remote" : "place.local" : "place.failed")),true);
    }
    /** Drops the selection from a stack that outlives the placement. */
    public static void clear(ItemStack stack) { if (!stack.isEmpty() && read(stack)!=null) write(stack,null); }
}
