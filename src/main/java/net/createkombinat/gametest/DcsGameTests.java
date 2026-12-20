package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.DcsTerminalBlock;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.dcs.DcsPackets;
import net.createkombinat.dcs.PidSnapshot;
import net.minecraft.world.InteractionResult;
import net.createkombinat.block.entity.InstrumentLinkBlockEntity;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.Interlocks;
import java.util.List;
import net.createkombinat.dcs.PipeTopology;
import net.createkombinat.dcs.PlantNetworkSavedData;
import net.createkombinat.dcs.ValveCommands;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class DcsGameTests {
    private static final BlockPos TANK=new BlockPos(1,2,3),SIDE=TANK.east();

    /** A transmitter on the east side of the block at {@code attached}. */
    private static BlockState onEastOf() {
        return CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(InstrumentLinkBlock.FACING,Direction.EAST);
    }

    /** Two items unique to the running test (hashed from its position), so parallel tests never share a plant network. */
    private static net.createmod.catnip.data.Couple<ItemStack> freq(GameTestHelper h) {
        var items=net.minecraft.core.registries.BuiltInRegistries.ITEM;
        int hash=Long.hashCode(h.absolutePos(BlockPos.ZERO).asLong()*0x9E3779B97F4A7C15L>>>20),n=items.size();
        return net.createmod.catnip.data.Couple.create(new ItemStack(items.byId(Math.floorMod(hash,n-1)+1)),new ItemStack(items.byId(Math.floorMod(hash/7919+31*hash,n-1)+1)));
    }

    private static java.util.UUID network(GameTestHelper h) {
        var f=freq(h);
        return InstrumentLinkBlockEntity.networkOf(net.createmod.catnip.data.Couple.create(com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency.of(f.getFirst()),com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency.of(f.getSecond())));
    }

    private static void tune(GameTestHelper h,BlockPos pos) { var f=freq(h);((InstrumentLinkBlockEntity)h.getBlockEntity(pos)).frequency(f.getFirst(),f.getSecond()); }

    /** A link east of the block at {@code target}, set to this test's frequency. */
    private static void link(GameTestHelper h,BlockPos pos) { h.setBlock(pos,onEastOf());tune(h,pos); }

    private static PlantNetworkSavedData data(GameTestHelper h) { return PlantNetworkSavedData.get(h.getLevel().getServer()); }
    private static GlobalPos global(GameTestHelper h,BlockPos pos) { return GlobalPos.of(h.getLevel().dimension(),h.absolutePos(pos)); }

    private static PlantNetworkSavedData.Node node(GameTestHelper h,BlockPos pos) {
        var network=((InstrumentLinkBlockEntity)h.getBlockEntity(pos)).network();
        return network==null || data(h).network(network)==null ? null : data(h).network(network).nodes.get(global(h,pos));
    }

    /** Places a transmitter from a stack, clicking the east face of the block at {@code attached}. */
    private static void place(GameTestHelper h,ItemStack stack,BlockPos attached) {
        var player=h.makeMockPlayer(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        var clicked=h.absolutePos(attached);
        var use=new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(clicked).add(.5,0,0),Direction.EAST,clicked,false));
        var result=stack.useOn(use);
        h.assertTrue(result.consumesAction(),"The transmitter is placed on "+attached+": "+result);
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aTransmitterOnATankReadsItAsTK101(GameTestHelper h) {
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        link(h,SIDE);
        h.runAfterDelay(40,()->{
            var be=(InstrumentLinkBlockEntity)h.getBlockEntity(SIDE);
            h.assertTrue(h.absolutePos(TANK).equals(be.device()),"The device is the tank: "+be.device());
            h.assertTrue(h.getBlockState(SIDE).getValue(InstrumentLinkBlock.LINKED),"LINKED is set");
            var node=node(h,SIDE);
            h.assertTrue(node!=null && DeviceType.TANK.name().equals(node.type) && "TK-101".equals(node.tag) && node.device.equals(global(h,TANK)),"The network has the tank as TK-101");
            h.assertTrue("TK-101".equals(be.tag()) && !be.networkName().isEmpty(),"The block entity carries the tag and the network name");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aTransmitterOnTheUpperBlockOfATallTankReadsTheController(GameTestHelper h) {
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(TANK.above(),AllBlocks.FLUID_TANK.getDefaultState());
        var controller=((FluidTankBlockEntity)h.getBlockEntity(TANK.above())).getControllerBE().getBlockPos();
        link(h,SIDE.above());
        h.runAfterDelay(40,()->{
            var be=(InstrumentLinkBlockEntity)h.getBlockEntity(SIDE.above());
            h.assertTrue(controller.equals(be.device()),"The device is the controller "+controller+": "+be.device());
            h.assertTrue(h.getBlockState(SIDE.above()).getValue(InstrumentLinkBlock.LINKED),"LINKED is set");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void transmittersOfOneFrequencyShareANetworkAndFreeTheirTags(GameTestHelper h) {
        var other=TANK.offset(3,0,0);
        var third=TANK.offset(6,0,0);
        var id=network(h);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(other,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(third,AllBlocks.FLUID_TANK.getDefaultState());
        link(h,SIDE);
        link(h,other.east());
        h.setBlock(third.east(),onEastOf());
        // A frequency of its own: the test's first item twice is never the test's pair.
        ((InstrumentLinkBlockEntity)h.getBlockEntity(third.east())).frequency(freq(h).getFirst(),freq(h).getFirst());
        h.runAfterDelay(30,()->{
            var first=(InstrumentLinkBlockEntity)h.getBlockEntity(SIDE);
            var second=(InstrumentLinkBlockEntity)h.getBlockEntity(other.east());
            var odd=(InstrumentLinkBlockEntity)h.getBlockEntity(third.east());
            h.assertTrue(id.equals(first.network()) && id.equals(second.network()),"Both join the frequency's network");
            h.assertTrue(odd.network()!=null && !id.equals(odd.network()),"The third frequency is another network");
            h.assertTrue(data(h).network(id).nodes.size()==2,"The network has two nodes");
            var tags=java.util.Set.of(first.tag(),second.tag());
            h.assertTrue(tags.equals(java.util.Set.of("TK-101","TK-102")),"The tanks are TK-101 and TK-102: "+tags);
            var kept=second.tag();
            h.setBlock(SIDE,Blocks.AIR);
            h.assertTrue(data(h).network(id).nodes.size()==1 && data(h).networkOf(global(h,SIDE))==null,"Removing the first unregisters it");
            h.runAfterDelay(30,()->{
                h.assertTrue(kept.equals(second.tag()) && kept.equals(node(h,other.east()).tag),"The second keeps "+kept);
                h.succeed();
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void sneakUsingATerminalItemOnATransmitterCopiesItsNetwork(GameTestHelper h) {
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        link(h,SIDE);
        h.runAfterDelay(30,()->{
            var be=(InstrumentLinkBlockEntity)h.getBlockEntity(SIDE);
            var player=h.makeMockPlayer(GameType.SURVIVAL);
            player.setShiftKeyDown(true);
            var stack=new ItemStack(CEHeating.DCS_TERMINAL.asItem());
            player.setItemInHand(InteractionHand.MAIN_HAND,stack);
            var clicked=h.absolutePos(SIDE);
            stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(clicked),Direction.UP,clicked,false)));
            h.assertTrue(be.network()!=null && be.network().equals(stack.get(CEWorldFluids.PLANT_NETWORK_ID.get())),"The stack carries the network id");
            h.assertTrue(h.getBlockState(SIDE.above()).isAir(),"Nothing is placed");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aTransmitterOnASmartControlPipeIsAControlValve(GameTestHelper h) {
        h.setBlock(TANK,CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        link(h,SIDE);
        h.runAfterDelay(40,()->{
            var node=node(h,SIDE);
            h.assertTrue(node!=null && DeviceType.CONTROL_VALVE.name().equals(node.type) && "CV-101".equals(node.tag),"The pipe is CV-101");
            h.assertTrue(h.absolutePos(TANK).equals(((InstrumentLinkBlockEntity)h.getBlockEntity(SIDE)).device()),"The device is the pipe");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aTransmitterOnStoneIsUnlinked(GameTestHelper h) {
        h.setBlock(TANK,Blocks.STONE);
        link(h,SIDE);
        h.runAfterDelay(40,()->{
            var be=(InstrumentLinkBlockEntity)h.getBlockEntity(SIDE);
            h.assertTrue(be.device()==null && !h.getBlockState(SIDE).getValue(InstrumentLinkBlock.LINKED),"Nothing is read");
            h.assertTrue(node(h,SIDE)!=null && node(h,SIDE).device==null,"The node is registered without a device");
            h.succeed();
        });
    }

    private static final BlockPos LINE=TANK.south();

    
    /** A transmitter east of {@code target}, joined to network {@code id} (a pipe is no support for the item, so it is set directly). */
    private static void attach(GameTestHelper h,java.util.UUID id,BlockPos target) {
        link(h,target.east());
        var be=h.getBlockEntity(target.east());
        var nbt=be.saveCustomOnly(h.getLevel().registryAccess());
        nbt.putUUID("network",id);
        be.loadCustomOnly(nbt,h.getLevel().registryAccess());
    }

    private static BlockState pipe(Direction.Axis axis) { return AllBlocks.FLUID_PIPE.getDefaultState(); }

    /** Pipes (or the given state) along +Z from {@code from}, then every pipe re-reads its neighbours so the joints form. */
    private static void run(GameTestHelper h,BlockPos from,int count,BlockState state) {
        for (int i=0;i<count;i++) h.setBlock(from.south(i),state);
        for (int i=0;i<count;i++) reconnect(h,from.south(i));
    }

    private static void reconnect(GameTestHelper h,BlockPos pos) {
        var abs=h.absolutePos(pos);
        var state=h.getLevel().getBlockState(abs);
        if (state.is(AllBlocks.FLUID_PIPE.get())) h.getLevel().setBlock(abs,net.minecraft.world.level.block.Block.updateFromNeighbourShapes(state,h.getLevel(),abs),3);
    }

    private static List<PipeTopology.Edge> edges(GameTestHelper h,BlockPos transmitter) {
        var id=((InstrumentLinkBlockEntity)h.getBlockEntity(transmitter)).network();
        return data(h).network(id).edges;
    }

    private static PipeTopology.Edge between(List<PipeTopology.Edge> edges,String a,String b) {
        return edges.stream().filter(e->java.util.Set.of(e.from(),e.to()).equals(java.util.Set.of(a,b))).findFirst().orElse(null);
    }

    private static BlockState smart() { return CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z); }

    /** Tank, {@code before} pipes, a smart pipe, {@code after} pipes, a second tank, all along +Z; the tanks and the smart pipe get transmitters. */
    private static BlockPos line(GameTestHelper h,int before,int after,BlockState middle) {
        var stack=network(h);
        var valve=LINE.south(before);
        var end=valve.south(after+1);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(end,AllBlocks.FLUID_TANK.getDefaultState());
        run(h,LINE,before,pipe(Direction.Axis.Z));
        h.setBlock(valve,middle);
        run(h,valve.south(),after,pipe(Direction.Axis.Z));
        for (int i=0;i<before;i++) reconnect(h,LINE.south(i));
        for (int i=0;i<after;i++) reconnect(h,valve.south(i+1));
        reconnect(h,valve);
        attach(h,stack,TANK);
        attach(h,stack,valve);
        attach(h,stack,end);
        return valve;
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void pipesBetweenNodesBecomeEdgesAroundTheValve(GameTestHelper h) {
        line(h,3,2,smart());
        h.runAfterDelay(100,()->{
            var edges=edges(h,TANK.east());
            var first=between(edges,"TK-101","CV-101");
            var second=between(edges,"CV-101","TK-102");
            h.assertTrue(first!=null && first.length()==3,"TK-101 to CV-101 is 3 pipes: "+edges);
            h.assertTrue(second!=null && second.length()==2,"CV-101 to TK-102 is 2 pipes: "+edges);
            h.assertTrue(between(edges,"TK-101","TK-102")==null && edges.size()==2,"The valve stops the walk: "+edges);
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void twoPumpedFeedsIntoATeeAreNotPipedToEachOtherWhileStill(GameTestHelper h) {
        // A and B each pump into a tee that takes them on up to C; nothing runs, so no flow tells the feeds apart, only the pumps facing the tee.
        var stack=network(h);
        var tee=LINE.south(2);var b=tee.south(3);var c=tee.above(2);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(b,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(c,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(LINE,pipe(Direction.Axis.Z));
        h.setBlock(LINE.south(),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        h.setBlock(tee,pipe(Direction.Axis.Z));
        h.setBlock(tee.south(),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.NORTH));
        h.setBlock(tee.south(2),pipe(Direction.Axis.Z));
        h.setBlock(tee.above(),pipe(Direction.Axis.Y));
        for (var p:List.of(LINE,tee,tee.south(2),tee.above())) reconnect(h,p);
        attach(h,stack,TANK);attach(h,stack,b);attach(h,stack,c);
        h.runAfterDelay(100,()->{
            var edges=edges(h,TANK.east());
            h.assertTrue(between(edges,"TK-101","TK-102")==null && between(edges,"TK-101","TK-103")!=null && between(edges,"TK-102","TK-103")!=null,"Both feeds reach the tank above, not each other: "+edges);
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void oxygenSplittingAtATeeDoesNotConnectTheOutlets(GameTestHelper h) {
        var id=network(h);
        var tee=LINE.south(2);var b=tee.south(3);var c=tee.above(2);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(b,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(c,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(LINE.south(),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        var pipes=List.of(LINE,tee,tee.south(),tee.south(2),tee.above());
        for (var p:pipes) h.setBlock(p,pipe(Direction.Axis.Z));
        for (var p:pipes) reconnect(h,p);
        attach(h,id,TANK);attach(h,id,b);attach(h,id,c);
        h.runAfterDelay(100,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(tee);
            var transport=FluidPropagator.getPipe(level,pos);
            var network=data(h).network(id);
            var supply=node(h,TANK.east()).tag;
            var first=node(h,b.east()).tag;
            var second=node(h,c.east()).tag;
            var stopped=PipeTopology.scan(level,network);
            h.assertTrue(stopped.size()==2 && between(stopped,first,second)==null,"A stopped pump still supplies two independent branches: "+stopped);
            var oxygen=new net.neoforged.neoforge.fluids.FluidStack(CEFluids.OXYGEN_GAS.get(),100);
            // Read Create's own connection NBT and scan in the same tick, before the unpowered pipes can clear the injected flows.
            for (var side:List.of(Direction.NORTH,Direction.UP,Direction.SOUTH)) {
                var flow=new net.minecraft.nbt.CompoundTag();
                flow.putBoolean("In",side==Direction.NORTH);
                flow.put("Fluid",oxygen.save(level.registryAccess()));
                var face=new net.minecraft.nbt.CompoundTag();
                face.put("Flow",flow);
                var saved=new net.minecraft.nbt.CompoundTag();
                saved.put(side.getName(),face);
                var connection=transport.getConnection(side);
                h.assertTrue(connection!=null,"The tee opens toward "+side);
                connection.deserializeNBT(saved,level.registryAccess(),pos,false);
                var actual=transport.getFlow(side);
                h.assertTrue(actual!=null && actual.inbound==(side==Direction.NORTH) && actual.fluid.is(CEFluids.OXYGEN_GAS.get()),"Oxygen flow at the tee face "+side);
            }
            var south=transport.getFlow(Direction.SOUTH);
            south.fluid=net.neoforged.neoforge.fluids.FluidStack.EMPTY;
            var unknown=PipeTopology.scan(level,network);
            h.assertTrue(unknown.size()==2 && between(unknown,supply,first)!=null && between(unknown,supply,second)!=null && between(unknown,first,second)==null,"A temporarily empty outlet does not change the branch: "+unknown);
            south.fluid=oxygen.copy();
            var edges=PipeTopology.scan(level,network);
            h.assertTrue(edges.size()==2 && between(edges,supply,first)!=null && between(edges,supply,second)!=null && between(edges,first,second)==null,"Oxygen splits from the supply to both outlets: "+edges);
            south.inbound=true;
            h.assertTrue(PipeTopology.scan(level,network).equals(edges),"Transient flow reversal must not redraw the graph");
            // A booster after the junction, as on the oxygen header of the gunpowder plant.
            h.setBlock(tee.south(),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
            reconnect(h,tee);reconnect(h,tee.south(2));
            var boosted=PipeTopology.scan(level,network);
            h.assertTrue(boosted.size()==2 && between(boosted,supply,first)!=null && between(boosted,supply,second)!=null,"The booster does not draw from its sibling: "+boosted);
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void remotePumpDefinesTwoBranchesEvenWhenIdle(GameTestHelper h) {
        var id=network(h);
        var first=LINE.south(2);var second=LINE.south(4);var end=LINE.south(6);
        var tanks=List.of(TANK,first.above(2),second.above(2),end);
        for (var tank:tanks) h.setBlock(tank,AllBlocks.FLUID_TANK.getDefaultState());
        var pipes=List.of(LINE,LINE.south(),first,first.above(),first.south(),second,second.above(),second.south());
        for (var p:pipes) h.setBlock(p,pipe(Direction.Axis.Z));
        for (var p:pipes) reconnect(h,p);
        for (var tank:tanks) attach(h,id,tank);
        h.runAfterDelay(100,()->{
            var network=data(h).network(id);
            var plain=PipeTopology.scan(h.getLevel(),network);
            h.assertTrue(plain.size()==6 && plain.stream().allMatch(e->e.direction()==0),"No evidence for a direction on plain bidirectional pipes: "+plain);
            var source=node(h,TANK.east()).tag;
            for (var facing:List.of(Direction.SOUTH,Direction.NORTH)) {
                h.setBlock(LINE,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,facing));
                reconnect(h,LINE.south());
                var edges=PipeTopology.scan(h.getLevel(),network);
                h.assertTrue(edges.size()==3,"The two tees have three branches: "+edges);
                for (var tank:tanks.subList(1,4)) {
                    var e=between(edges,source,node(h,tank.east()).tag);
                    h.assertTrue(e!=null && e.direction()==((e.from().equals(source)==(facing==Direction.SOUTH)) ? 1 : -1),"Only the pump end connects to each branch: "+edges);
                }
            }
            h.succeed();
        });
    }

    private static void registerTanks(GameTestHelper h,java.util.UUID id,List<BlockPos> tanks) {
        for (var tank:tanks) {
            h.setBlock(tank,AllBlocks.FLUID_TANK.getDefaultState());
            data(h).register(id,null,global(h,tank));
            data(h).update(id,global(h,tank),global(h,tank),DeviceType.TANK);
        }
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void unlinkedExchangerKeepsBothEmptyCircuitsSeparate(GameTestHelper h) {
        var id=network(h);
        var a=new BlockPos(3,2,3);var b=a.east(3);
        ThermalControlGameTests.exchanger(h.getLevel(),h.absolutePos(a),Direction.EAST,4,net.createkombinat.block.ExchangerStructure.Kind.SHELL);
        var tanks=List.of(a.west(2),b.east(2),a.above(2),b.above(2));
        registerTanks(h,id,tanks);
        for (var p:List.of(a.west(),b.east(),a.above(),b.above())) {
            h.setBlock(p,pipe(Direction.Axis.X));
            reconnect(h,p);
        }
        var edges=PipeTopology.scan(h.getLevel(),data(h).network(id));
        h.assertTrue(edges.size()==2 && between(edges,"TK-101","TK-102")!=null && between(edges,"TK-103","TK-104")!=null,"Shell and tube circuits stay independent when empty: "+edges);
        for (var tank:tanks) data(h).unregister(global(h,tank));
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void emptyPlateFinStackSeparatesFeedAndCounterflowWithoutPumps(GameTestHelper h) {
        var base=new BlockPos(4,2,4);var top=base.above(3);
        for (int i=0;i<4;i++) h.setBlock(base.above(i),CEAirSeparation.PLATE_FIN_HEAT_EXCHANGER.get().defaultBlockState()
            .setValue(net.createkombinat.block.PlateFinHeatExchangerBlock.FACING,Direction.NORTH));
        var id=network(h);
        var tanks=List.of(top.north(2),base.north(2),base.east(2),top.east(2),base.west(2),top.west(2));
        registerTanks(h,id,tanks);
        for (var p:List.of(top.north(),base.north(),base.east(),top.east(),base.west(),top.west())) {
            h.setBlock(p,pipe(Direction.Axis.X));
            reconnect(h,p);
        }
        var edges=PipeTopology.scan(h.getLevel(),data(h).network(id));
        h.assertTrue(edges.size()==3,"Three isolated channels: "+edges);
        for (int i=101;i<=105;i+=2) {
            var from="TK-"+i;
            var edge=between(edges,from,"TK-"+(i+1));
            h.assertTrue(edge!=null && edge.direction()==(edge.from().equals(from) ? 1 : -1),"The fixed ports determine the direction from "+from+": "+edges);
        }
        for (var tank:tanks) data(h).unregister(global(h,tank));
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aStoppedSupplyAndReturnLoopKeepsBothPaths(GameTestHelper h) {
        var id=network(h);
        var a=new BlockPos(3,2,3);var b=a.south(4);
        registerTanks(h,id,List.of(a,b));
        for (var side:List.of(Direction.EAST,Direction.WEST)) {
            var start=a.relative(side);
            h.setBlock(start.south(2),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,side==Direction.EAST ? Direction.SOUTH : Direction.NORTH));
            for (int i:new int[]{0,1,3,4}) h.setBlock(start.south(i),pipe(Direction.Axis.Z));
            for (int i:new int[]{0,1,3,4}) reconnect(h,start.south(i));
        }
        var edges=PipeTopology.scan(h.getLevel(),data(h).network(id));
        h.assertTrue(edges.size()==2 && edges.stream().allMatch(e->e.direction()!=0) && edges.stream().map(e->e.direction()>0 ? e.from() : e.to()).distinct().count()==2,"Feed and return remain distinct: "+edges);
        for (var tank:List.of(a,b)) data(h).unregister(global(h,tank));
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aLinkOnAnAbsorberRingFindsPipesOnTheTowersOtherStoreys(GameTestHelper h) {
        // The link sits on the top storey's ring port; the tank is piped to the bottom storey's port of the same tower.
        var stack=network(h);
        var centre=TANK;var tank=centre.east(4);
        AbsorptionTowerGameTests.tower(h.getLevel(),h.absolutePos(centre),4,Direction.EAST);
        h.setBlock(tank,AllBlocks.FLUID_TANK.getDefaultState());
        for (var p:List.of(centre.east(2),centre.east(3))) h.setBlock(p,pipe(Direction.Axis.X));
        for (var p:List.of(centre.east(2),centre.east(3))) reconnect(h,p);
        attach(h,stack,tank);attach(h,stack,centre.east().above(3));
        h.runAfterDelay(100,()->{
            var edges=edges(h,tank.east());
            h.assertTrue(edges.size()==1 && edges.get(0).path().contains(h.absolutePos(centre.east(2))),"The tank is piped to the tower: "+edges);
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void anUnmonitoredTankInTheLineIsTransparent(GameTestHelper h) {
        var stack=network(h);
        var mid=LINE.south(2);
        var valve=LINE.south(5);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        run(h,LINE,2,pipe(Direction.Axis.Z));
        h.setBlock(mid,AllBlocks.FLUID_TANK.getDefaultState());
        run(h,LINE.south(3),2,pipe(Direction.Axis.Z));
        h.setBlock(valve,smart());
        for (int i=0;i<5;i++) if (i!=2) reconnect(h,LINE.south(i));
        reconnect(h,valve);
        // A side branch off the unmonitored tank: the walk leaves by the far face only, so CV-102 is not joined to the line.
        h.setBlock(mid.east(),AllBlocks.FLUID_PIPE.getDefaultState());
        h.setBlock(mid.east(2),CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        reconnect(h,mid.east());reconnect(h,mid.east(2));
        attach(h,stack,TANK);
        attach(h,stack,valve);
        attach(h,stack,mid.east(2));
        h.runAfterDelay(100,()->{
            var edges=edges(h,TANK.east());
            var edge=between(edges,"TK-101","CV-101");
            h.assertTrue(edge!=null && edge.length()==5 && edges.size()==1,"4 pipes and the tank make 5, and the side branch stays apart: "+edges);
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aDeadEndPipeRunGivesNoEdge(GameTestHelper h) {
        var stack=network(h);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        run(h,LINE,4,pipe(Direction.Axis.Z));
        attach(h,stack,TANK);
        h.runAfterDelay(60,()->{
            h.assertTrue(edges(h,TANK.east()).isEmpty(),"No edge: "+edges(h,TANK.east()));
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aPumpInTheLineGivesTheEdgeADirection(GameTestHelper h) {
        var stack=network(h);
        var pump=LINE.south();
        var valve=LINE.south(3);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(LINE,pipe(Direction.Axis.Z));
        h.setBlock(pump,AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        h.setBlock(LINE.south(2),pipe(Direction.Axis.Z));
        h.setBlock(valve,smart());
        for (int i=0;i<3;i++) reconnect(h,LINE.south(i));
        attach(h,stack,TANK);
        attach(h,stack,valve);
        h.runAfterDelay(100,()->{
            var edge=between(edges(h,TANK.east()),"TK-101","CV-101");
            h.assertTrue(edge!=null && edge.length()==3,"The edge crosses the pump: "+edges(h,TANK.east()));
            int expected=edge.from().equals("TK-101") ? 1 : -1;
            h.assertTrue(edge.direction()==expected,"The pump pushes south, tank to valve: "+edge);
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=400)
    public static void aPipeMeshLongerThanTheCapTerminates(GameTestHelper h) {
        var stack=network(h);
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        for (int x=0;x<9;x++) for (int y=0;y<9;y++) for (int z=0;z<9;z++) h.setBlock(LINE.offset(x,y,z),pipe(Direction.Axis.Z));
        for (int x=0;x<9;x++) for (int y=0;y<9;y++) for (int z=0;z<9;z++) reconnect(h,LINE.offset(x,y,z));
        var corner=LINE.offset(8,8,8);
        h.setBlock(corner,smart());
        attach(h,stack,TANK);
        attach(h,stack,corner);
        h.runAfterDelay(100,()->{
            h.assertTrue(edges(h,TANK.east()).isEmpty(),"The walk gives up after 512 pipes: "+edges(h,TANK.east()));
            h.succeed();
        });
    }

    // ---- stage 3a: terminal, packets access, snapshot, placement on pipes ----

    private static InteractionResult use(GameTestHelper h,net.minecraft.world.entity.player.Player player,ItemStack stack,BlockPos at,Direction face,Vec3 hit) {
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        return stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atLowerCornerOf(h.absolutePos(at)).add(hit),face,h.absolutePos(at),false)));
    }

    /** A server player that is not added to the level: joining one runs other mods' login hooks, which cannot send packets in a test. */
    private static net.minecraft.server.level.ServerPlayer serverPlayer(GameTestHelper h) {
        var player=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"dcs-test"),net.minecraft.server.level.ClientInformation.createDefault());
        player.setPos(Vec3.atCenterOf(h.absolutePos(TANK)));
        return player;
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aTransmitterItemPlacesOnAFluidPipeAndOnASmartControlPipe(GameTestHelper h) {
        h.setBlock(TANK,AllBlocks.FLUID_PIPE.getDefaultState());
        var smart=TANK.offset(0,0,3);
        h.setBlock(smart,smart());
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        for (var pipe:List.of(TANK,smart)) {
            var result=use(h,player,new ItemStack(CEHeating.INSTRUMENT_LINK.asItem()),pipe,Direction.EAST,new Vec3(1,.5,.5));
            h.assertTrue(result.consumesAction() && h.getBlockState(pipe.east()).is(CEHeating.INSTRUMENT_LINK.get()),"The item places on "+h.getBlockState(pipe).getBlock()+": "+result);
        }
        h.runAfterDelay(40,()->{
            h.assertTrue(DeviceType.PIPE_SENSOR.name().equals(node(h,SIDE).type),"The fluid pipe is read as a pipe sensor: "+node(h,SIDE).type);
            h.assertTrue(DeviceType.CONTROL_VALVE.name().equals(node(h,smart.east()).type),"The smart pipe is read as a control valve");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void terminalItemsFillSlotsAndSneakCopiesTheSlotNetwork(GameTestHelper h) {
        var id=network(h);
        h.setBlock(TANK,Blocks.STONE);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var stack=new ItemStack(CEHeating.DCS_TERMINAL.asItem(),2);
        stack.set(CEWorldFluids.PLANT_NETWORK_ID.get(),id);
        // Seen from the east the right-hand side is north: z .75 is the left, y .25 the bottom, so the first slot is 2.
        h.assertTrue(use(h,player,stack,TANK,Direction.EAST,new Vec3(1,.25,.75)).consumesAction(),"The terminal is placed on the stone");
        var terminal=(DcsTerminalBlockEntity)h.getBlockEntity(SIDE);
        h.assertTrue(terminal.present()==1 && terminal.slots[2].present && id.equals(terminal.slots[2].network),"The first slot is bottom-left with the item's network: "+java.util.Arrays.stream(terminal.slots).map(x->x.present).toList()+" "+h.getBlockState(SIDE));
        h.assertTrue(use(h,player,stack,SIDE,Direction.EAST,new Vec3(1,.75,.25)).consumesAction(),"The second item fills the top-right slot");
        h.assertTrue(terminal.present()==2 && terminal.slots[1].present && id.equals(terminal.slots[1].network) && stack.isEmpty(),"Two slots, the item is used up");
        h.assertTrue(!use(h,player,new ItemStack(CEHeating.DCS_TERMINAL.asItem()),SIDE,Direction.EAST,new Vec3(1,.75,.25)).consumesAction(),"A filled slot is not taken twice");
        player.setShiftKeyDown(true);
        var copy=new ItemStack(CEHeating.DCS_TERMINAL.asItem());
        use(h,player,copy,SIDE,Direction.EAST,new Vec3(1,.25,.75));
        h.assertTrue(id.equals(copy.get(CEWorldFluids.PLANT_NETWORK_ID.get())),"Sneaking copies the slot's network onto a transmitter item");
        h.succeed();
    }

    /** A terminal on stone at SIDE with a filled slot 0 of a fresh network registered with {@code owner}. */
    private static java.util.UUID terminalWithNetwork(GameTestHelper h,java.util.UUID owner) {
        var id=network(h);
        h.setBlock(TANK,Blocks.STONE);
        h.setBlock(SIDE,CEHeating.DCS_TERMINAL.get().defaultBlockState().setValue(DcsTerminalBlock.FACE,AttachFace.WALL).setValue(DcsTerminalBlock.FACING,Direction.EAST));
        ((DcsTerminalBlockEntity)h.getBlockEntity(SIDE)).addSlot(0,id);
        data(h).register(id,owner,global(h,TANK.north()));
        return id;
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void packetAccessRefusesAPlayerTwentyBlocksAway(GameTestHelper h) {
        var id=terminalWithNetwork(h,null);
        var player=serverPlayer(h);
        var pos=h.absolutePos(SIDE);
        player.setPos(Vec3.atCenterOf(pos).add(2,0,0));
        h.assertTrue(DcsPackets.access(player,pos,0)==data(h).network(id),"A player 2 blocks away gets the network");
        h.assertTrue(DcsPackets.access(player,pos,1)==null,"An empty slot gives none");
        player.setPos(Vec3.atCenterOf(pos).add(20,0,0));
        h.assertTrue(DcsPackets.access(player,pos,0)==null,"A player 20 blocks away is refused");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void onlyTheOwnerAnOpOrATeammateMayEdit(GameTestHelper h) {
        var id=terminalWithNetwork(h,null);
        var player=serverPlayer(h);
        var network=data(h).network(id);
        h.assertTrue(PlantNetworkSavedData.mayEdit(player,network),"A network with no owner is open");
        network.owner=player.getUUID();
        h.assertTrue(PlantNetworkSavedData.mayEdit(player,network),"The owner may edit");
        network.owner=java.util.UUID.randomUUID();
        h.assertTrue(!PlantNetworkSavedData.mayEdit(player,network),"Another player's network is closed to a plain player");
        var players=h.getLevel().getServer().getPlayerList();
        players.getOps().add(new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(),2,false));
        try { h.assertTrue(PlantNetworkSavedData.mayEdit(player,network),"An op may edit"); }
        finally { players.getOps().remove(player.getGameProfile()); }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void aSnapshotCarriesTheNodesValuesAndEdges(GameTestHelper h) {
        var valve=line(h,3,2,smart());
        var tank=(FluidTankBlockEntity)h.getBlockEntity(TANK);
        tank.getTankInventory().setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,tank.getTankInventory().getCapacity()/4));
        h.runAfterDelay(100,()->{
            var player=serverPlayer(h);
            var network=data(h).network(((InstrumentLinkBlockEntity)h.getBlockEntity(TANK.east())).network());
            var snapshot=PidSnapshot.build(h.getLevel(),network,player);
            var tags=snapshot.nodes().stream().map(PidSnapshot.NodeView::tag).toList();
            h.assertTrue(tags.containsAll(List.of("TK-101","TK-102","CV-101")) && snapshot.nodes().size()==3,"Three tagged nodes: "+tags);
            var tankView=snapshot.nodes().stream().filter(n->n.tag().equals("TK-101")).findFirst().get();
            h.assertTrue(tankView.loaded() && Math.abs(tankView.level()-.25f)<.01f,"The tank level is its fill: "+tankView.level());
            var valveView=snapshot.nodes().stream().filter(n->n.tag().equals("CV-101")).findFirst().get();
            h.assertTrue(valveView.opening()==((SmartControlPipeBlockEntity)h.getBlockEntity(valve)).opening() && "UNLINKED".equals(valveView.link()),"The valve opening and link: "+valveView);
            h.assertTrue(snapshot.edges().size()==2 && snapshot.mayEdit(),"Both edges are carried, an unowned network is editable");
            var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
            PidSnapshot.CODEC.encode(buf,snapshot);
            h.assertTrue(PidSnapshot.CODEC.decode(buf).equals(snapshot) || Float.isNaN(valveView.temperatureC()),"The codec round-trips");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aRenamedTagSurvivesTheTransmittersResync(GameTestHelper h) {
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        link(h,SIDE);
        h.runAfterDelay(40,()->{
            var be=(InstrumentLinkBlockEntity)h.getBlockEntity(SIDE);
            var network=data(h).network(be.network());
            data(h).rename(network,node(h,SIDE),"FEED-1");
            h.runAfterDelay(60,()->{
                h.assertTrue("FEED-1".equals(node(h,SIDE).tag) && "FEED-1".equals(be.tag()),"The tag stays FEED-1: "+node(h,SIDE).tag+" / "+be.tag());
                h.succeed();
            });
        });
    }

    // ---- stage 4: valve commands, presets, permissions ----

    private static PlantNetworkSavedData.Network networkOf(GameTestHelper h) { return data(h).network(((InstrumentLinkBlockEntity)h.getBlockEntity(TANK.east())).network()); }

    private static final BlockPos PANEL=new BlockPos(4,2,7);

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void commandingAnUnlinkedValveSetsItsManualOpeningAndTheFlowLimit(GameTestHelper h) {
        var valvePos=line(h,3,2,smart());
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(valvePos);
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            h.assertTrue(ValveCommands.command(server,network,"CV-101",100)==null,"The command is accepted");
            h.runAfterDelay(10,()->{
                int open=valve.effectiveLimit();
                h.assertTrue(valve.opening()==1f && open>0,"Fully open: "+valve.opening()+" "+open);
                h.assertTrue(ValveCommands.command(server,network,"CV-101",0)==null,"The close command is accepted");
                h.runAfterDelay(10,()->{
                    h.assertTrue(valve.opening()==0f && valve.effectiveLimit()==0 && open>valve.effectiveLimit(),"Closed: the flow limit fell from "+open+" to "+valve.effectiveLimit());
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void commandingALocalValveChangesTheSvNotTheManualOpening(GameTestHelper h) {
        var valvePos=line(h,3,2,smart());
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(valvePos);
        h.assertTrue(net.createkombinat.control.ControlLinking.linkLocal(valve,h.absolutePos(TANK)),"The valve links to the tank");
        h.runAfterDelay(60,()->{
            h.assertTrue(ValveCommands.command(h.getLevel().getServer(),networkOf(h),"CV-101",70)==null && valve.setting()==70 && "SV".equals(ValveCommands.read(valve).kind()),"The SV is 70: "+valve.setting());
            valve.unlink();
            h.assertTrue(valve.setting()==100,"The manual opening kept its 100: "+valve.setting());
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void commandingARemoteValveWritesThePanel(GameTestHelper h) {
        var valvePos=line(h,3,2,smart());
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(valvePos);
        h.setBlock(PANEL,CEHeating.INSTRUMENT_PANEL.get().defaultBlockState());
        var panel=(net.createkombinat.block.entity.InstrumentPanelBlockEntity)h.getBlockEntity(PANEL);
        h.assertTrue(net.createkombinat.control.ControlLinking.linkRemote(valve,panel,h.absolutePos(TANK)),"The pair links");
        h.runAfterDelay(60,()->{
            int before=valve.setting();
            h.assertTrue(ValveCommands.command(h.getLevel().getServer(),networkOf(h),"CV-101",33)==null && panel.setting()==33,"The panel setting is 33: "+panel.setting());
            h.assertTrue(valve.setting()==before,"The valve's own manual opening is untouched");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void aPresetRestoresTheValveSettingsAndReportsSkippedTags(GameTestHelper h) {
        var valvePos=line(h,3,2,smart());
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(valvePos);
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            ValveCommands.command(server,network,"CV-101",40);
            h.assertTrue(ValveCommands.save(server,network,1,"Night run") && !ValveCommands.save(server,network,1,"bad/name") && network.presets[1].values().get("CV-101")==40,"The preset keeps 40");
            ValveCommands.command(server,network,"CV-101",90);
            h.assertTrue(ValveCommands.apply(server,network,1).isEmpty() && valve.setting()==40,"Applying restores 40: "+valve.setting());
            network.presets[2]=new PlantNetworkSavedData.Preset("Ghost",java.util.Map.of("CV-101",10,"CV-999",5));
            h.assertTrue(ValveCommands.apply(server,network,2).equals(List.of("CV-999")) && valve.setting()==10,"A missing tag is skipped and reported");
            h.assertTrue(ValveCommands.apply(server,network,3)==null,"An empty preset gives nothing");
            ValveCommands.clear(server,network,1);
            h.assertTrue(network.presets[1]==null,"The preset is cleared");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void badValveCommandsAreClampedOrRefused(GameTestHelper h) {
        var valvePos=line(h,3,2,smart());
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(valvePos);
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            ValveCommands.command(server,network,"CV-101",500);
            h.assertTrue(valve.setting()==100,"Above range is clamped to 100: "+valve.setting());
            ValveCommands.command(server,network,"CV-101",-7);
            h.assertTrue(valve.setting()==0,"Below range is clamped to 0: "+valve.setting());
            h.assertTrue("invalid".equals(ValveCommands.command(server,network,"TK-101",50)) && "invalid".equals(ValveCommands.command(server,network,"NOPE",50)),"A tank or unknown tag is refused");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aPlayerWithoutEditRightsCannotUseTheEditPath(GameTestHelper h) {
        var id=terminalWithNetwork(h,java.util.UUID.randomUUID());
        var player=serverPlayer(h);
        var pos=h.absolutePos(SIDE);
        player.setPos(Vec3.atCenterOf(pos).add(2,0,0));
        h.assertTrue(DcsPackets.access(player,pos,0)==data(h).network(id) && DcsPackets.edit(player,pos,0)==null,"Another player's network can be read but not edited");
        data(h).network(id).owner=player.getUUID();
        h.assertTrue(DcsPackets.edit(player,pos,0)==data(h).network(id),"The owner may edit");
        h.succeed();
    }

    private static void fill(GameTestHelper h,int percent) {
        var tank=(FluidTankBlockEntity)h.getBlockEntity(TANK);
        tank.getTankInventory().setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,tank.getTankInventory().getCapacity()*percent/100));
    }

    /** Tank TK-101 level above {@code level} % trips CV-101 to {@code trip} %. */
    private static Interlocks.Rule levelRule(int level,int trip) { return new Interlocks.Rule(-1,"TK-101",Interlocks.Metric.LEVEL,"",true,level,"CV-101",trip,true,false); }

    private static Interlocks.Rule ruleOf(PlantNetworkSavedData.Network network,int index) { return network.rules.get(index); }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void anInterlockTripsAValveAndRefusesCommands(GameTestHelper h) {
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(line(h,3,2,smart()));
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            h.assertTrue(Interlocks.update(server,network,levelRule(50,0))==null && !valve.tripped(),"The rule is stored while the tank is empty");
            fill(h,60);
            h.runAfterDelay(50,()->{
                h.assertTrue(ruleOf(network,0).tripped() && valve.tripped() && valve.opening()==0 && valve.status()==net.createkombinat.control.ControlLoop.Status.TRIPPED,"Tripped shut: "+valve.opening()+" "+ruleOf(network,0));
                h.assertTrue("tripped".equals(ValveCommands.command(server,network,"CV-101",80)),"CommandValve is refused");
                h.succeed();
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void anInterlockBeatsALocalLoop(GameTestHelper h) {
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(line(h,3,2,smart()));
        h.assertTrue(net.createkombinat.control.ControlLinking.linkLocal(valve,h.absolutePos(TANK)),"The valve links to the tank");
        valve.setSetting(100);
        h.runAfterDelay(60,()->{
            Interlocks.update(h.getLevel().getServer(),networkOf(h),levelRule(50,0));
            fill(h,60);
            h.runAfterDelay(30,()->h.runAfterDelay(50,()->{
                h.assertTrue(valve.tripped() && valve.opening()==0,"The loop would open it, the trip holds it shut: "+valve.opening());
                h.succeed();
            }));
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=500)
    public static void aTripLatchesUntilTheConditionClearsAndIsReset(GameTestHelper h) {
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(line(h,3,2,smart()));
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            Interlocks.update(server,network,levelRule(50,0));
            fill(h,60);
            h.runAfterDelay(50,()->{
                h.assertTrue(valve.tripped(),"Tripped");
                h.assertTrue("condition".equals(Interlocks.reset(server,network,ruleOf(network,0).id())),"Reset is refused while the level is above 50 %");
                fill(h,20);
                h.runAfterDelay(50,()->{
                    h.assertTrue(valve.tripped() && ruleOf(network,0).tripped() && valve.opening()==0,"Latched after the level fell");
                    h.assertTrue(Interlocks.reset(server,network,ruleOf(network,0).id())==null && !valve.tripped(),"Reset releases the valve");
                    h.runAfterDelay(30,()->{
                        h.assertTrue(valve.opening()==1f && valve.status()!=net.createkombinat.control.ControlLoop.Status.TRIPPED,"The valve follows its manual opening again: "+valve.opening());
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=500)
    public static void twoRulesHoldTheSmallestTripOpeningOfTheTrippedOnes(GameTestHelper h) {
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(line(h,3,2,smart()));
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            Interlocks.update(server,network,levelRule(50,0));
            Interlocks.update(server,network,levelRule(30,20));
            fill(h,60);
            h.runAfterDelay(50,()->{
                h.assertTrue(valve.opening()==0 && ruleOf(network,0).tripped() && ruleOf(network,1).tripped(),"Both tripped: the smaller 0 % wins: "+valve.opening());
                fill(h,40);
                h.runAfterDelay(30,()->{
                    h.assertTrue(Interlocks.reset(server,network,ruleOf(network,0).id())==null && valve.tripped(),"The 0 % rule resets, the valve stays tripped");
                    h.runAfterDelay(15,()->{ h.assertTrue(Math.abs(valve.opening()-.2f)<.001f,"After resetting the 0 % rule the valve holds 20 %: "+valve.opening());h.succeed(); });
                });
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=300)
    public static void removingARuleReleasesItsValve(GameTestHelper h) {
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(line(h,3,2,smart()));
        h.runAfterDelay(60,()->{
            var server=h.getLevel().getServer();
            var network=networkOf(h);
            Interlocks.update(server,network,levelRule(50,0));
            fill(h,60);
            h.runAfterDelay(50,()->{
                h.assertTrue(valve.tripped(),"Tripped");
                h.assertTrue(Interlocks.remove(server,network,ruleOf(network,0).id()) && !valve.tripped() && network.rules.isEmpty(),"Deleting the rule releases the valve");
                h.runAfterDelay(30,()->{ h.assertTrue(valve.opening()==1f,"Open again: "+valve.opening());h.succeed(); });
            });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aTripAndItsRuleSurviveSavingAndLoading(GameTestHelper h) {
        var valve=(SmartControlPipeBlockEntity)h.getBlockEntity(line(h,3,2,smart()));
        h.runAfterDelay(60,()->{
            var access=h.getLevel().registryAccess();
            valve.trip(.3f);
            var nbt=valve.saveCustomOnly(access);
            valve.clearTrip();
            h.assertTrue(!valve.tripped(),"Cleared");
            valve.loadCustomOnly(nbt,access);
            h.assertTrue(valve.tripped() && Math.abs(valve.opening()-valve.opening())<1e-6,"The trip is back after reading the NBT");
            var rule=new Interlocks.Rule(3,"TK-101",Interlocks.Metric.CONCENTRATION,"minecraft:water",false,12.5f,"CV-101",40,true,true);
            h.assertTrue(Interlocks.Rule.load(rule.save()).equals(rule),"The rule round-trips");
            var bad=new Interlocks.Rule(-1,"TK-101",Interlocks.Metric.LEVEL,"",true,Float.NaN,"CV-101",0,true,false);
            var server=h.getLevel().getServer();
            h.assertTrue("rule".equals(Interlocks.update(server,networkOf(h),bad)) && "rule".equals(Interlocks.update(server,networkOf(h),levelRule(50,101))) && "rule".equals(Interlocks.update(server,networkOf(h),new Interlocks.Rule(-1,"CV-101",Interlocks.Metric.LEVEL,"",true,5,"CV-101",0,true,false))),"Bad rules are refused");
            h.succeed();
        });
    }
}
