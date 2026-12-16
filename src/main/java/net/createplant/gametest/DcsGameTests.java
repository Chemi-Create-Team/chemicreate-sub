package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.FieldTransmitterBlock;
import net.createplant.block.entity.FieldTransmitterBlockEntity;
import net.createplant.dcs.DeviceType;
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
}
