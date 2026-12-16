package net.createplant.item;

import net.createplant.block.ProcessGraphicPanelBlock;
import net.createplant.block.entity.ProcessGraphicPanelBlockEntity;
import net.createplant.control.ProcessMeasurement;
import net.createplant.dcs.PlantTopologyScanner;
import net.createplant.registry.CEWorldFluids;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * Right-click a machine to take it as the start of a plant, then a process graphic panel to scan the plant from it and lay it out on the screen.
 * Sneak-click a panel to scan again from the start the screen already has.
 */
public class InstrumentLinkToolItem extends Item {
    private static final String KEY="gp.create_refinery_n_reactors.";

    public InstrumentLinkToolItem(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var level=context.getLevel();var player=context.getPlayer();var pos=context.getClickedPos();
        if (!(level instanceof ServerLevel server) || player==null) return InteractionResult.sidedSuccess(level.isClientSide);
        var stack=context.getItemInHand();
        if (level.getBlockState(pos).getBlock() instanceof ProcessGraphicPanelBlock) {
            if (!(level.getBlockEntity(pos) instanceof ProcessGraphicPanelBlockEntity clicked) || clicked.controllerBE()==null) return InteractionResult.PASS;
            var screen=clicked.controllerBE();
            var from=player.isShiftKeyDown() && screen.start!=null ? screen.start : stack.get(CEWorldFluids.LINK_START.get());
            if (from==null) { player.displayClientMessage(Component.translatable(KEY+"no_start"),true);return InteractionResult.SUCCESS; }
            if (!from.dimension().equals(server.dimension())) { player.displayClientMessage(Component.translatable(KEY+"invalid"),true);return InteractionResult.SUCCESS; }
            int placed=screen.link(server,from);
            player.displayClientMessage(placed<0 ? Component.translatable(KEY+"too_small",-placed) : placed==0 ? Component.translatable(KEY+"invalid") : Component.translatable(KEY+"placed",placed),true);
            return InteractionResult.SUCCESS;
        }
        var root=PlantTopologyScanner.root(server,pos);
        var master=root==null ? ProcessMeasurement.master(server,pos) : null;
        if (master!=null) root=PlantTopologyScanner.root(server,master);
        if (root==null) { player.displayClientMessage(Component.translatable(KEY+"invalid"),true);return InteractionResult.PASS; }
        stack.set(CEWorldFluids.LINK_START.get(),GlobalPos.of(server.dimension(),root));
        player.displayClientMessage(Component.translatable(KEY+"start_set",server.getBlockState(root).getBlock().getName()),true);
        return InteractionResult.SUCCESS;
    }
}
