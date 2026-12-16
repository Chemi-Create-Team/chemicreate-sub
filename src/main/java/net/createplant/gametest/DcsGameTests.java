package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.FieldTransmitterBlock;
import net.createplant.block.entity.FieldTransmitterBlockEntity;
import net.createplant.dcs.DeviceType;
import java.util.List;
import net.createplant.dcs.PipeTopology;
import net.createplant.dcs.PlantNetworkSavedData;
import net.createplant.registry.*;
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

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class DcsGameTests {
    private static final BlockPos TANK=new BlockPos(1,2,3),SIDE=TANK.east();

    /** A transmitter on the east side of the block at {@code attached}. */
    private static BlockState onEastOf() {
        return CEHeating.FIELD_TRANSMITTER.get().defaultBlockState().setValue(FieldTransmitterBlock.FACE,AttachFace.WALL).setValue(FieldTransmitterBlock.FACING,Direction.EAST);
    }

    private static PlantNetworkSavedData data(GameTestHelper h) { return PlantNetworkSavedData.get(h.getLevel().getServer()); }
    private static GlobalPos global(GameTestHelper h,BlockPos pos) { return GlobalPos.of(h.getLevel().dimension(),h.absolutePos(pos)); }

    private static PlantNetworkSavedData.Node node(GameTestHelper h,BlockPos pos) {
        var network=((FieldTransmitterBlockEntity)h.getBlockEntity(pos)).network();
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
        h.setBlock(SIDE,onEastOf());
        h.runAfterDelay(40,()->{
            var be=(FieldTransmitterBlockEntity)h.getBlockEntity(SIDE);
            h.assertTrue(h.absolutePos(TANK).equals(be.device()),"The device is the tank: "+be.device());
            h.assertTrue(h.getBlockState(SIDE).getValue(FieldTransmitterBlock.LINKED),"LINKED is set");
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
        h.setBlock(SIDE.above(),onEastOf());
        h.runAfterDelay(40,()->{
            var be=(FieldTransmitterBlockEntity)h.getBlockEntity(SIDE.above());
            h.assertTrue(controller.equals(be.device()),"The device is the controller "+controller+": "+be.device());
            h.assertTrue(h.getBlockState(SIDE.above()).getValue(FieldTransmitterBlock.LINKED),"LINKED is set");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void transmittersFromOneStackShareANetworkAndFreeTheirTags(GameTestHelper h) {
        var other=TANK.offset(3,0,0);
        var id=java.util.UUID.randomUUID();
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(other,AllBlocks.FLUID_TANK.getDefaultState());
        var stack=new ItemStack(CEHeating.FIELD_TRANSMITTER.asItem(),2);
        stack.set(CEWorldFluids.PLANT_NETWORK_ID.get(),id);
        place(h,stack,TANK);
        place(h,stack,other);
        h.runAfterDelay(30,()->{
            var first=(FieldTransmitterBlockEntity)h.getBlockEntity(SIDE);
            var second=(FieldTransmitterBlockEntity)h.getBlockEntity(other.east());
            h.assertTrue(id.equals(first.network()) && id.equals(second.network()),"Both join the stack's network");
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
    public static void sneakUsingTheItemOnATransmitterCopiesItsNetwork(GameTestHelper h) {
        h.setBlock(TANK,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(SIDE,onEastOf());
        h.runAfterDelay(30,()->{
            var be=(FieldTransmitterBlockEntity)h.getBlockEntity(SIDE);
            var player=h.makeMockPlayer(GameType.SURVIVAL);
            player.setShiftKeyDown(true);
            var stack=new ItemStack(CEHeating.FIELD_TRANSMITTER.asItem());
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
        h.setBlock(SIDE,onEastOf());
        h.runAfterDelay(40,()->{
            var node=node(h,SIDE);
            h.assertTrue(node!=null && DeviceType.CONTROL_VALVE.name().equals(node.type) && "CV-101".equals(node.tag),"The pipe is CV-101");
            h.assertTrue(h.absolutePos(TANK).equals(((FieldTransmitterBlockEntity)h.getBlockEntity(SIDE)).device()),"The device is the pipe");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void aTransmitterOnStoneIsUnlinked(GameTestHelper h) {
        h.setBlock(TANK,Blocks.STONE);
        h.setBlock(SIDE,onEastOf());
        h.runAfterDelay(40,()->{
            var be=(FieldTransmitterBlockEntity)h.getBlockEntity(SIDE);
            h.assertTrue(be.device()==null && !h.getBlockState(SIDE).getValue(FieldTransmitterBlock.LINKED),"Nothing is read");
            h.assertTrue(node(h,SIDE)!=null && node(h,SIDE).device==null,"The node is registered without a device");
            h.succeed();
        });
    }

    private static final BlockPos LINE=TANK.south();

    private static java.util.UUID network() { return java.util.UUID.randomUUID(); }

    /** A transmitter east of {@code target}, joined to network {@code id} (a pipe is no support for the item, so it is set directly). */
    private static void attach(GameTestHelper h,java.util.UUID id,BlockPos target) {
        h.setBlock(target.east(),onEastOf());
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
        var id=((FieldTransmitterBlockEntity)h.getBlockEntity(transmitter)).network();
        return data(h).network(id).edges;
    }

    private static PipeTopology.Edge between(List<PipeTopology.Edge> edges,String a,String b) {
        return edges.stream().filter(e->java.util.Set.of(e.from(),e.to()).equals(java.util.Set.of(a,b))).findFirst().orElse(null);
    }

    private static BlockState smart() { return CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z); }

    /** Tank, {@code before} pipes, a smart pipe, {@code after} pipes, a second tank, all along +Z; the tanks and the smart pipe get transmitters. */
    private static BlockPos line(GameTestHelper h,int before,int after,BlockState middle) {
        var stack=network();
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
    public static void aDeadEndPipeRunGivesNoEdge(GameTestHelper h) {
        var stack=network();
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
        var stack=network();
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
        var stack=network();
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
}
