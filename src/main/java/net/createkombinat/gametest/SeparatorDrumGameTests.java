package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import java.util.HashSet;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.AmmoniaSeparatorBlock;
import net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class SeparatorDrumGameTests {
    private static AmmoniaSeparatorBlockEntity part(ServerLevel level,BlockPos at){return (AmmoniaSeparatorBlockEntity)level.getBlockEntity(at);}
    private static AmmoniaSeparatorBlockEntity column(ServerLevel level,BlockPos at,int height){
        for(int y=0;y<height;y++)level.setBlock(at.above(y),CETransport.AMMONIA_SEPARATOR.get().defaultBlockState(),3);
        ConnectivityHandler.formMulti(part(level,at));return (AmmoniaSeparatorBlockEntity)part(level,at).getControllerBE();
    }
    private static IFluidHandler port(ServerLevel level,BlockPos at,Direction side){return level.getCapability(Capabilities.FluidHandler.BLOCK,at,side);}

    @GameTest(template="test_fractionation")
    public static void adjacentColumnsStayOneWideAndASeventhLayerStartsAnotherDrum(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)column(level,at.offset(x,0,z),7);
        var roots=new HashSet<BlockPos>();
        for(int x=0;x<2;x++)for(int z=0;z<2;z++){
            var base=at.offset(x,0,z);var root=part(level,base).getControllerBE();roots.add(root.getBlockPos());
            h.assertTrue(root.getWidth()==1 && root.getHeight()==6,"Each adjacent column stops at six layers");
            for(int y=0;y<6;y++)h.assertTrue(part(level,base.above(y)).getControllerBE()==root,"All six parts share their own column");
            var seventh=part(level,base.above(6));ConnectivityHandler.formMulti(seventh);
            h.assertTrue(seventh.isController() && seventh.getHeight()==1 && !seventh.ready(),"The seventh layer is a separate short drum");
        }
        h.assertTrue(roots.size()==4,"A 2x2 array remains four separate drums");h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void aTwoLayerDrumCondensesInOneStepAndOnlyExposesItsPorts(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));var root=column(level,at,2);
        var inlet=port(level,at.above(),Direction.NORTH);var cold=HaberBoschGameTests.coldLoop(18000);
        h.assertTrue(inlet.getTankCapacity(0)==32000 && inlet.fill(cold,EXECUTE)==18000,"Each process inventory holds 16000 mB per layer");
        h.assertTrue(root.liquid().isEmpty() && root.feed().getAmount()==18000,"The feed waits for the drum's next step");root.process(.25);
        var liquid=port(level,at,Direction.DOWN).drain(100000,EXECUTE);var gas=port(level,at.above(),Direction.UP).drain(100000,EXECUTE);
        h.assertTrue(root.feed().isEmpty() && FluidForm.LIQUID_AMMONIA.matches(liquid) && liquid.getAmount()==2000/HaberBoschGameTests.ammoniaRatio() && gas.getAmount()==18000-liquid.getAmount()*HaberBoschGameTests.ammoniaRatio()-root.held().getAmount() && root.held().getAmount()<HaberBoschGameTests.ammoniaRatio(),"The drum condenses the whole millibuckets of liquid its ammonia makes in one step and holds the remainder");
        for(var side:Direction.Plane.HORIZONTAL)h.assertTrue(port(level,at.above(),side)!=null && port(level,at,side)==null,"Only the upper side exposes feed");
        h.assertTrue(port(level,at,Direction.UP)==null && port(level,at.above(),Direction.DOWN)==null,"The interior top and bottom are not ports");
        var single=column(level,at.east(4),1);single.process(1);
        h.assertTrue(!single.ready() && port(level,single.getBlockPos(),Direction.NORTH)==null && port(level,single.getBlockPos(),Direction.UP)==null,"A single layer cannot accept feed or operate");
        var text=new java.util.ArrayList<net.minecraft.network.chat.Component>();single.addToGoggleTooltip(text,false);
        h.assertTrue(text.toString().contains("separator.create_kombinat.short"),"Single layer retains the short-drum explanation");h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void placementFrontSurvivesReloadGrowthAndWrenchWithSightGlass(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));var root=column(level,at,2);var player=FakePlayerFactory.getMinecraft(level);
        for(var front:Direction.Plane.HORIZONTAL){
            player.setYRot(front.getOpposite().toYRot());var block=CETransport.AMMONIA_SEPARATOR.get();block.setPlacedBy(level,at,level.getBlockState(at),player,new ItemStack(block));root.notifyMultiUpdated();part(level,at.above()).notifyMultiUpdated();
            var saved=root.saveWithoutMetadata(level.registryAccess());root.loadWithComponents(saved,level.registryAccess());
            h.assertTrue(root.front()==front && saved.getString("Front").equals(front.getSerializedName()),"Placed front persists for every horizontal direction");
            h.assertTrue(level.getBlockState(at.above()).getValue(AmmoniaSeparatorBlock.FACING)==front,"Members use the controller front");
        }
        var context=new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.NORTH,at,false));
        root.setWindows(false);
        CETransport.AMMONIA_SEPARATOR.get().onWrenched(level.getBlockState(at),context);
        h.assertTrue(level.getBlockState(at).getValue(FluidTankBlock.SHAPE)==FluidTankBlock.Shape.WINDOW && level.getBlockState(at.above()).getValue(FluidTankBlock.SHAPE)==FluidTankBlock.Shape.WINDOW,"A wrench fits the sight glass across the drum");
        CETransport.AMMONIA_SEPARATOR.get().onWrenched(level.getBlockState(at),context);
        h.assertTrue(level.getBlockState(at).getValue(FluidTankBlock.SHAPE)==FluidTankBlock.Shape.PLAIN && level.getBlockState(at.above()).getValue(FluidTankBlock.SHAPE)==FluidTankBlock.Shape.PLAIN,"A second wrench click removes the sight glass");
        level.setBlock(at.above(2),CETransport.AMMONIA_SEPARATOR.get().defaultBlockState(),3);ConnectivityHandler.formMulti(root);
        h.assertTrue(part(level,at.above(2)).front()==root.front(),"Growth follows the bottom controller's front");h.succeed();
    }

    @GameTest(template="test_fractionation")
    public static void realTankItemAddsOnlyOneLayerAndLiquidGaugeTracksWaterAndDraining(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));var root=column(level,at,2);var player=FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CETransport.AMMONIA_SEPARATOR.get(),16));player.setShiftKeyDown(false);
        var hit=new BlockHitResult(Vec3.atCenterOf(at.above()).add(0,.5,0),Direction.UP,at.above(),false);
        var context=new BlockPlaceContext(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
        h.assertTrue(((BlockItem)player.getMainHandItem().getItem()).place(context).consumesAction(),"The registered PlantTankItem places onto a drum");ConnectivityHandler.formMulti(root);
        h.assertTrue(root.getWidth()==1 && root.getHeight()==3 && level.getBlockState(at.above(2).east()).isAir() && player.getMainHandItem().getCount()==15,"Bulk placement adds one block, without a horizontal layer");
        var inlet=port(level,at.above(2),Direction.NORTH);var water=new FluidStack(Fluids.WATER,24000);
        h.assertTrue(inlet.fill(water,SIMULATE)==24000 && root.liquidFraction()==0,"A simulated fill cannot move the gauge");inlet.fill(water,EXECUTE);
        h.assertTrue(root.gaugeLiquid().is(Fluids.WATER) && root.liquidFraction()==.5f,"Half the total liquid inventory fills half the sight glass");
        port(level,at,Direction.DOWN).drain(12000,EXECUTE);h.assertTrue(root.liquidFraction()==.25f,"The gauge falls when bottom water is drained");
        var saved=root.saveWithoutMetadata(level.registryAccess());root.loadWithComponents(saved,level.registryAccess());h.assertTrue(root.liquidFraction()==.25f,"Gauge quantity survives reload");
        port(level,at,Direction.DOWN).drain(12000,EXECUTE);h.assertTrue(root.gaugeLiquid().isEmpty() && root.liquidFraction()==0,"An empty drum leaves empty glass");h.succeed();
    }

    @GameTest(template="test_fractionation",timeoutTicks=200)
    public static void aStreamOfSmallParcelsCondensesWholeMillibucketsAndKeepsTheRemainderAcrossReload(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));var root=column(level,at,2);
        int ratio=HaberBoschGameTests.ammoniaRatio(),parcels=200,ammonia=300/9,liquid=0,gas=0;
        for(int i=0;i<parcels;i++){
            var parcel=net.createkombinat.thermal.FluidState.with(HaberBoschGameTests.coldLoop(300),230,13e5);var inlet=port(level,at.above(),Direction.NORTH);var out=port(level,at,Direction.DOWN);var top=port(level,at.above(),Direction.UP);
            int taken=inlet.fill(parcel,EXECUTE);h.assertTrue(taken==300,"A small parcel is taken whole, however little liquid it makes: parcel "+i);
            root.process(.25);liquid+=out.drain(100000,EXECUTE).getAmount();gas+=top.drain(100000,EXECUTE).getAmount();
            if(i==parcels/2-1){root.loadWithComponents(root.saveWithoutMetadata(level.registryAccess()),level.registryAccess());root=(AmmoniaSeparatorBlockEntity)part(level,at).getControllerBE();}
        }
        int total=ammonia*parcels;
        h.assertTrue(liquid==total/ratio,"The stream yields its ammonia's liquid within a millibucket: "+liquid+" of "+total/(double)ratio);
        h.assertTrue(root.feed().isEmpty() && root.held().getAmount()==total%ratio,"The sub-millibucket remainder is held, and it survived the reload");
        h.assertTrue(liquid*ratio+root.held().getAmount()+gas==300*parcels,"Condensed vapour, held remainder and passed gas add up to the feed");h.succeed();
    }

    @GameTest(template="test_fractionation",timeoutTicks=200)
    public static void theStatusStaysCondensingForTheLatchAfterTheLastParcelThenWaitsForFeed(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));var root=column(level,at,2);
        h.assertTrue(root.status().equals("no_feed"),"A drum with no feed waits for it");
        h.assertTrue(port(level,at.above(),Direction.NORTH).fill(HaberBoschGameTests.coldLoop(9000),EXECUTE)==9000,"The drum takes the cold loop gas");
        h.runAfterDelay(10,()->{
            h.assertTrue(root.feed().isEmpty() && root.status().equals("condensing") && !root.condensate().isEmpty(),"The parcel passed through in one step: "+root.status());
            h.runAfterDelay(60,()->{
                h.assertTrue(root.status().equals("condensing"),"With no feed the status is still condensing inside the latch: "+root.status());
                h.runAfterDelay(80,()->{h.assertTrue(root.status().equals("no_feed"),"After the latch it waits for feed: "+root.status());h.succeed();});
            });
        });
    }

    @GameTest(template="test_fractionation",timeoutTicks=200)
    public static void aTwoPhaseStreamSplitOnArrivalShowsSeparatingForTheLatch(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));var root=column(level,at,2);
        h.assertTrue(port(level,at.above(),Direction.NORTH).fill(TwoPhaseGameTests.wetStream(1000,.5),EXECUTE)>0,"The drum takes a two-phase stream");
        h.runAfterDelay(20,()->{h.assertTrue(root.status().equals("separating"),"The split stream shows as separating: "+root.status());h.succeed();});
    }
}
