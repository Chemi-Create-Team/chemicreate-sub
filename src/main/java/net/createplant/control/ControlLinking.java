package net.createplant.control;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.simibubi.create.AllItems;
import net.createplant.CreatePlant;
import net.createplant.block.entity.InstrumentPanelBlockEntity;
import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Pairing by right-click: a valve, then the machine to watch, then a panel (remote) or a sneaking click (the valve controls alone). */
@EventBusSubscriber(modid=CreatePlant.MOD_ID)
public final class ControlLinking {
    public static final int TIMEOUT=1200,PARTICLE_INTERVAL=20;
    private record Pending(ResourceKey<Level> dimension,BlockPos valve,BlockPos master,long expires) { }
    /** Server thread only. */
    private static final Map<UUID,Pending> PENDING=new HashMap<>();
    private ControlLinking() { }

    /** Makes the valve control alone over the machine that the clicked block belongs to. False when that machine cannot be measured. */
    public static boolean linkLocal(SmartControlPipeBlockEntity valve,BlockPos clicked) {
        var master=ProcessMeasurement.master(valve.getLevel(),clicked);
        if (master==null) return false;
        release(valve.getLevel(),valve.panel(),valve.getBlockPos());
        valve.linkLocal(master);
        return true;
    }
    /** Pairs the valve with the panel over the machine that the clicked block belongs to; either one's earlier partner is released. */
    public static boolean linkRemote(SmartControlPipeBlockEntity valve,InstrumentPanelBlockEntity panel,BlockPos clicked) {
        var level=valve.getLevel();var master=ProcessMeasurement.master(level,clicked);
        if (master==null) return false;
        if (panel.valvePos()!=null && !panel.valvePos().equals(valve.getBlockPos()) && level.hasChunkAt(panel.valvePos()) && level.getBlockEntity(panel.valvePos()) instanceof SmartControlPipeBlockEntity old) old.unlink();
        release(level,valve.panel(),valve.getBlockPos());
        valve.linkRemote(panel.getBlockPos(),master);panel.link(valve.getBlockPos(),master);
        return true;
    }
    /** The valve leaves its panel, which stops waiting for it. */
    private static void release(Level level,BlockPos panel,BlockPos valve) {
        if (panel!=null && level.hasChunkAt(panel) && level.getBlockEntity(panel) instanceof InstrumentPanelBlockEntity old && valve.equals(old.valvePos())) old.unlink();
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void use(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || event.getHand()!=InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        var level=player.serverLevel();var pos=event.getPos();var be=level.getBlockEntity(pos);
        var pending=PENDING.get(player.getUUID());
        if (pending!=null && (pending.expires()<level.getGameTime() || pending.dimension()!=level.dimension())) { PENDING.remove(player.getUUID());pending=null; }
        boolean sneak=player.isShiftKeyDown(),empty=player.getMainHandItem().isEmpty(),wrench=AllItems.WRENCH.isIn(player.getMainHandItem());
        if (be instanceof SmartControlPipeBlockEntity valve && (sneak && empty || !sneak && wrench)) {
            if (pending!=null && pending.valve().equals(pos) && sneak) finish(player,level,pending,pos);
            else { PENDING.put(player.getUUID(),new Pending(level.dimension(),pos,null,level.getGameTime()+TIMEOUT));message(player,"link.start"); }
        } else if (pending==null) return;
        else if (sneak) finish(player,level,pending,pos);
        else if (be instanceof InstrumentPanelBlockEntity panel) {
            if (pending.master()==null) message(player,"link.need_machine");
            else if (level.getBlockEntity(pending.valve()) instanceof SmartControlPipeBlockEntity valve && linkRemote(valve,panel,pending.master())) { PENDING.remove(player.getUUID());message(player,"link.remote"); }
            else { PENDING.remove(player.getUUID());message(player,"link.failed"); }
        } else {
            var master=ProcessMeasurement.master(level,pos);
            if (master==null) message(player,"link.not_measurable");
            else {
                PENDING.put(player.getUUID(),new Pending(pending.dimension(),pending.valve(),master,level.getGameTime()+TIMEOUT));
                player.displayClientMessage(Component.translatable(ControlText.KEY+"link.machine",ControlText.machine(level,master)),true);
                outline(level,master);
            }
        }
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
    }
    /** A sneaking click: the valve controls alone once a machine is chosen; before that it cancels the pairing. */
    private static void finish(ServerPlayer player,ServerLevel level,Pending pending,BlockPos clicked) {
        PENDING.remove(player.getUUID());
        if (pending.master()==null) { message(player,"link.cancel");return; }
        if (level.getBlockEntity(pending.valve()) instanceof SmartControlPipeBlockEntity valve && linkLocal(valve,pending.master())) message(player,"link.local");
        else message(player,"link.failed");
    }
    private static void message(ServerPlayer player,String key) { player.displayClientMessage(Component.translatable(ControlText.KEY+key),true); }

    /** Once a second while a pairing waits: the valve and the chosen machine are outlined, and a stale pairing is dropped. */
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount%PARTICLE_INTERVAL!=0) return;
        var pending=PENDING.get(player.getUUID());
        if (pending==null) return;
        var level=player.serverLevel();
        if (pending.expires()<level.getGameTime()) { PENDING.remove(player.getUUID());message(player,"link.expired");return; }
        if (pending.dimension()!=level.dimension()) return;
        outline(level,new AABB(pending.valve()),ParticleTypes.END_ROD);
        if (pending.master()!=null) outline(level,pending.master());
    }
    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent event) { PENDING.remove(event.getEntity().getUUID()); }

    private static void outline(ServerLevel level,BlockPos master) {
        var be=level.getBlockEntity(master);
        outline(level,be==null ? new AABB(master) : ProcessMeasurement.bounds(be).intersect(new AABB(master).inflate(16)),ParticleTypes.ELECTRIC_SPARK);
    }
    /** Samples the twelve edges of the box, at most a dozen points to an edge. */
    private static void outline(ServerLevel level,AABB box,ParticleOptions particle) {
        double[] xs={box.minX,box.maxX},ys={box.minY,box.maxY},zs={box.minZ,box.maxZ};
        for (double a:xs) for (double b:ys) edge(level,particle,a,b,box.minZ,a,b,box.maxZ);
        for (double a:ys) for (double b:zs) edge(level,particle,box.minX,a,b,box.maxX,a,b);
        for (double a:xs) for (double b:zs) edge(level,particle,a,box.minY,b,a,box.maxY,b);
    }
    private static void edge(ServerLevel level,ParticleOptions particle,double x1,double y1,double z1,double x2,double y2,double z2) {
        int n=(int)Math.clamp(Math.ceil(Math.max(Math.abs(x2-x1),Math.max(Math.abs(y2-y1),Math.abs(z2-z1)))),1,12);
        for (int i=0;i<=n;i++) level.sendParticles(particle,x1+(x2-x1)*i/n,y1+(y2-y1)*i/n,z1+(z2-z1)*i/n,1,0,0,0,0);
    }
}
