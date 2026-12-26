package net.createkombinat.narrow;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.createkombinat.cloud.PipeJet;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

public final class NarrowFlow {
    private NarrowFlow() {}
    private record Lane(NarrowBE be, int slot) {}
    private static final int LIMIT = 64;

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, NarrowRegistry.ENTITY.get(), (be, side) -> {
            // A normal pipe has no quadrant address. Never bridge two networks on its behalf.
            int only = -1;
            for (int i = 0; i < NarrowBE.CELLS; i++) {
                if (!be.occupied(i) || side != null && !be.boundary(i,side)) continue;
                if (only >= 0) return null;
                only = i;
            }
            return only < 0 || be.pump(only) ? null : be.tanks[only];
        });
    }

    static boolean open(NarrowBE be, int slot, Direction side) {
        return (be.mask(slot) & 1 << side.ordinal()) != 0;
    }

    static int peer(NarrowBE other, int corner, Direction face) {
        int transverse = 7 ^ (1 << face.getAxis().ordinal());
        for (int i = 0; i < NarrowBE.CELLS; i++)
            if (other.occupied(i) && other.boundary(i,face.getOpposite())
                && ((other.corner(i) ^ corner) & transverse) == 0) return i;
        return -1;
    }

    static int internalPeer(NarrowBE be, int slot, Direction face) {
        if (!open(be,slot,face) || be.boundary(slot,face)) return -1;
        int corner = be.corner(slot) ^ NarrowBE.axisBit(face.getAxis());
        for (int i = 0; i < NarrowBE.CELLS; i++)
            if (be.occupied(i) && !be.pump(i) && be.corner(i) == corner
                && open(be,i,face.getOpposite()) && !be.boundary(i,face.getOpposite())) return i;
        return -1;
    }

    static boolean exposed(NarrowBE be, int slot, Direction face) {
        if (!be.boundary(slot,face)) return internalPeer(be,slot,face)<0;
        var level = be.getLevel();
        if (level == null) return true;
        var pos = be.getBlockPos().relative(face);
        if (level.getBlockEntity(pos) instanceof NarrowBE other)
            return peer(other,be.corner(slot),face)<0;
        return level.isEmptyBlock(pos);
    }

    // Use the same transfer budget and branch rotation as a connected tank.
    private static IFluidHandler vent(ServerLevel level, BlockPos pos, NarrowBE be, int slot, Direction face) {
        int corner = be.corner(slot);
        var mouth = be.getBlockPos().getCenter().add((corner & 1) == 0 ? -.25 : .25,
            (corner & 2) == 0 ? -.25 : .25, (corner & 4) == 0 ? -.25 : .25).relative(face, be.length(slot, face) / 16d);
        return new FluidTank(250) {
            @Override public int fill(FluidStack stack, FluidAction action) {
                if (!CETransport.gas(stack)) return 0;
                if (action.execute()) {
                    PipeJet.release(level, pos, mouth, face, true, stack.copy());
                }
                return stack.getAmount();
            }
        };
    }

    static Direction output(NarrowBE be, int i) {
        boolean positive = (NarrowDrive.speed(be,i) >= 0) != be.reversed(i);
        for (var d : Direction.values())
            if (open(be,i,d) && (d.getAxisDirection() == Direction.AxisDirection.POSITIVE) == positive) return d;
        return null;
    }

    // Only powered pumps walk a network. Mark each individual lane, including the starting pump.
    private record Stage(IFluidHandler tank, List<IFluidHandler> ports) {}

    private static void route(NarrowBE pump, int slot, Direction face, boolean pushing, int amount, long time) {
        var level = pump.getLevel();
        var queue = new ArrayDeque<Lane>();
        var visited = new HashSet<Lane>();
        var stages = new ArrayList<Stage>();
        var start = new Lane(pump,slot);
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            var lane = queue.remove();
            var be = lane.be;
            var ports = new ArrayList<IFluidHandler>();
            var tank = be.tanks[lane.slot];
            stages.add(new Stage(tank,ports));
            for (int j=0;j < NarrowBE.CELLS;j++) {
                if (!be.occupied(j) || j==lane.slot || be.group(j)!=be.group(lane.slot)) continue;
                var other=new Lane(be,j);
                if (visited.size()<LIMIT && visited.add(other)) {
                    queue.add(other);
                    ports.add(be.tanks[j]);
                }
            }
            for (var d : Direction.values()) {
                if (lane == start ? d != face : !open(be,lane.slot,d)) continue;
                if (pushing && !tank.isEmpty() && (!be.boundary(lane.slot,d)
                    || level.hasChunkAt(be.getBlockPos().relative(d))) && exposed(be,lane.slot,d)) {
                    if (CETransport.gas(tank.getFluid())) {
                        var exit = be.boundary(lane.slot,d) ? be.getBlockPos().relative(d) : be.getBlockPos();
                        if (level instanceof ServerLevel server && !server.isOutsideBuildHeight(exit))
                            ports.add(vent(server,exit,be,lane.slot,d));
                    } else be.pressurize(lane.slot,d,time);
                    continue;
                }
                if (!be.boundary(lane.slot,d)) {
                    int j = internalPeer(be,lane.slot,d);
                    if (j >= 0) {
                        var target = new Lane(be,j);
                        if (visited.size() < LIMIT && visited.add(target)) {
                            queue.add(target);
                            ports.add(be.tanks[j]);
                        }
                    }
                    continue;
                }
                var pos = be.getBlockPos().relative(d);
                if (!level.hasChunkAt(pos)) continue;
                if (level.getBlockEntity(pos) instanceof NarrowBE next) {
                    int j = peer(next,be.corner(lane.slot),d);
                    if (j < 0) continue;
                    var target = new Lane(next,j);
                    if (visited.size() >= LIMIT || !visited.add(target)) continue;
                    if (next.pump(j)) {
                        if (NarrowDrive.speed(next,j) != 0 && pushing && output(next,j) == d) ports.add(next.tanks[j]);
                    } else {
                        queue.add(target);
                        ports.add(next.tanks[j]);
                    }
                } else {
                    if (level.getBlockEntity(pos) instanceof net.createkombinat.block.entity.ElectrolysisCellBlockEntity cell) {
                        ports.add(cell.narrowPort(d.getOpposite(), be.corner(lane.slot) ^ NarrowBE.axisBit(d.getAxis())));
                        continue;
                    }
                    int exits = 0;
                    for (int j = 0; j < NarrowBE.CELLS; j++) if (be.occupied(j) && be.boundary(j,d)) exits++;
                    if (exits != 1) continue;
                    var port = level.getCapability(Capabilities.FluidHandler.BLOCK,pos,d.getOpposite());
                    if (port != null) ports.add(port);
                }
            }
        }
        // Work from the ends towards the pump. Suction passes through each tank;
        // discharge frees space before accepting the next parcel from upstream.
        for (int i = stages.size()-1; i >= 0; i--) {
            var stage = stages.get(i);
            transfer(stage.ports,stage.tank,pushing,amount,time);
        }
    }

    static int move(IFluidHandler from, IFluidHandler to, int limit) {
        if (from == to || limit <= 0) return 0;
        var sample = from.drain(limit,SIMULATE);
        if (sample.isEmpty()) return 0;
        int accepted = Math.min(sample.getAmount(),to.fill(sample,SIMULATE));
        if (accepted <= 0) return 0;
        var actual = from.drain(sample.copyWithAmount(accepted),EXECUTE);
        if (actual.isEmpty()) return 0;
        int sent = to.fill(actual,EXECUTE);
        if (sent < actual.getAmount()) from.fill(actual.copyWithAmount(actual.getAmount()-sent),EXECUTE);
        return sent;
    }

    public static void tick(NarrowBE be) {
        long time = be.getLevel().getGameTime();
        if (((time + be.getBlockPos().asLong()) & 3) != 0) return;
        pump(be,time);
    }

    static void pump(NarrowBE be, long time) {
        for (int i = 0; i < NarrowBE.CELLS; i++) {
            if (!be.occupied(i) || !be.pump(i)) continue;
            float rpm = Math.abs(NarrowDrive.speed(be,i));
            if (!(rpm > 0)) continue;
            int amount = Math.min(250, Math.max(1, Math.round(rpm / 2)));
            var out = output(be,i);
            if (out == null) continue;
            var buffer = be.tanks[i];
            if (buffer.getFluidAmount() < buffer.getCapacity())
                route(be,i,out.getOpposite(),false,amount,time);
            route(be,i,out,true,amount,time);
        }
    }

    private static void transfer(List<IFluidHandler> ports, IFluidHandler tank, boolean push, int budget, long time) {
        for (int k = 0; k < ports.size() && budget > 0; k++) {
            var port = ports.get((int)((time / 4 + k) % ports.size()));
            budget -= push ? move(tank,port,budget) : move(port,tank,budget);
        }
    }
}
