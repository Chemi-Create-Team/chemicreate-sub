package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.*;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class DistillationGameTests {
    public static FractionatingColumnBlockEntity build(ServerLevel level,BlockPos origin,int width,int height) {
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) for (int z=0;z<width;z++) level.setBlock(origin.offset(x,y,z),CEDistillation.COLUMN.get().defaultBlockState(),3);
        var last=(FractionatingColumnBlockEntity)level.getBlockEntity(origin.offset(width-1,height-1,width-1));last.rebuild();
        // Air-mode tests start from a column already at operating temperature; ColumnCooldownGameTests covers the warm start.
        var owner=last.getControllerBE();if (owner!=null) owner.setColumnKelvin(80);return owner;
    }
    static IFluidHandler port(FractionatingColumnBlockEntity owner,int x,int y,int z,Direction side) {
        return ((FractionatingColumnBlockEntity)owner.getLevel().getBlockEntity(owner.getBlockPos().offset(x,y,z))).port(side);
    }
    /** The inlet on the east face: layer 3 takes compressed, cooled air. */
    public static IFluidHandler inlet(FractionatingColumnBlockEntity owner,int layer) { return port(owner,owner.getWidth()-1,layer,(owner.getWidth()-1)/2,Direction.EAST); }
    /** An outlet on the north face: layer 1 gives liquid oxygen, layer 11 crude argon and layer 15 nitrogen. */
    public static IFluidHandler outlet(FractionatingColumnBlockEntity owner,int layer) { return port(owner,(owner.getWidth()-1)/2,layer,0,Direction.NORTH); }
    public static void run(FractionatingColumnBlockEntity owner,int ticks) { for (int t=0;t<ticks;t++) owner.tick(); }
    /** Gives the cold column its nitrogen reflux: 2 mB of liquid air through the inlet, separated, then every gas product drawn so only the liquid reserve stays. */
    public static void reflux(FractionatingColumnBlockEntity owner) {
        inlet(owner,2).fill(FluidForm.LIQUID_AIR.stack(2),EXECUTE);run(owner,3*DistillationProfile.CYCLE_TICKS+5);
        for (int layer:new int[]{0,10,14}) outlet(owner,layer).drain(1000000,EXECUTE);
    }
    /** Fills compressed, cooled air as a pump from an 8 bar vessel would. */
    private static int fill(IFluidHandler feed,int amount,IFluidHandler.FluidAction action) {
        try {
            return feed.fill(net.createkombinat.thermal.FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(),amount),100,130000),action);
        } finally { }
    }
    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void onlyOneBlockWideColumnsFormWithTheSpecifiedPorts(GameTestHelper h) {
        for (int w=1;w<=3;w++) {
            BlockPos origin=h.absolutePos(new BlockPos(w*8,2,4));var owner=build(h.getLevel(),origin,w,DistillationProfile.AIR_HEIGHT-1);
            if(w!=1) {
                // Side-by-side columns never merge: every block column is its own one-wide column.
                var controllers=new java.util.HashSet<BlockPos>();
                for(int x=0;x<w;x++)for(int z=0;z<w;z++){
                    var part=(FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(origin.offset(x,DistillationProfile.AIR_HEIGHT-2,z));part.rebuild();var c=part.getControllerBE();
                    h.assertTrue(c.getWidth()==1 && c.getHeight()==DistillationProfile.AIR_HEIGHT-1 && c.getBlockPos().getX()==origin.getX()+x && c.getBlockPos().getZ()==origin.getZ()+z,"Adjacent columns stay separate one-wide columns: "+w);
                    controllers.add(c.getBlockPos());
                }
                h.assertTrue(controllers.size()==w*w,"Each block column has its own controller");
                continue;
            }
            h.assertTrue(owner.ready() && fill(inlet(owner,2),1000,EXECUTE)==0,"Fourteen layers can hold chemical fractions but must reject air in a "+w+"x"+w+" column");
            h.getLevel().setBlock(origin.offset(0,DistillationProfile.AIR_HEIGHT-1,0),CEDistillation.COLUMN.get().defaultBlockState(),3);
            ((FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(origin.offset(0,DistillationProfile.AIR_HEIGHT-1,0))).rebuild();
            owner=((FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(origin)).getControllerBE();
            h.assertTrue(owner.getWidth()==w && owner.getHeight()==DistillationProfile.AIR_HEIGHT && owner.ready(),"The fifteenth layer forms the column: "+owner.status());
            h.assertTrue(owner.batchCapacity()==4,"The one-wide column runs four simultaneous batches");
            BlockPos air=origin.offset(0,2,0);
            h.assertTrue(FluidPipeBlock.canConnectTo(h.getLevel(),air,h.getLevel().getBlockState(air),Direction.WEST)
                && !FluidPipeBlock.canConnectTo(h.getLevel(),air,h.getLevel().getBlockState(air),Direction.EAST)
                && !FluidPipeBlock.canConnectTo(h.getLevel(),air,h.getLevel().getBlockState(air),Direction.DOWN),"Create pipes recognize the east inlet and reject the other faces of its layer");
            for (int layer=0;layer<DistillationProfile.AIR_HEIGHT;layer++) {
                boolean in=layer==2,out=layer==0 || layer==10 || layer==14;
                h.assertTrue((inlet(owner,layer)!=null)==in && (outlet(owner,layer)!=null)==out,"Layer "+(layer+1)+" has the expected ports");
                h.assertTrue(port(owner,0,layer,0,Direction.SOUTH)==null && (port(owner,0,layer,0,Direction.WEST)==null)!=(owner.airMode() && (layer==0 || layer==14)) && port(owner,0,layer,0,Direction.UP)==null,"No other face exposes a port (in air mode the west face of the outlet cell draws the liquid)");
            }
            run(owner,20);long scans=owner.structureScans();run(owner,200);h.assertTrue(owner.structureScans()==scans,"Waiting ticks reuse the structure cache");
        }
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=150)
    public static void anExtraLayerStopsTheColumnAndRemovingItRecovers(GameTestHelper h) {
        int w=1;
        BlockPos origin=h.absolutePos(new BlockPos(w*8,2,4));var owner=build(h.getLevel(),origin,w,DistillationProfile.MAX_HEIGHT);
        h.assertTrue(owner.ready(),"A complete column is valid for width "+w);
        IFluidHandler stale=inlet(owner,DistillationProfile.feedLayer(DistillationProfile.MAX_HEIGHT));
        for (int x=0;x<w;x++) for (int z=0;z<w;z++) h.getLevel().setBlock(origin.offset(x,DistillationProfile.MAX_HEIGHT,z),CEDistillation.COLUMN.get().defaultBlockState(),3);
        ((FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(origin.offset(w-1,DistillationProfile.MAX_HEIGHT,w-1))).rebuild();
        h.assertTrue(!owner.ready() && fill(stale,100,EXECUTE)==0,"An excessive connected layer stops the column and cached ports");
        for (int x=0;x<w;x++) for (int z=0;z<w;z++) h.getLevel().setBlock(origin.offset(x,DistillationProfile.MAX_HEIGHT,z),Blocks.AIR.defaultBlockState(),3);
        ((FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(origin.offset(w-1,DistillationProfile.MAX_HEIGHT-1,w-1))).rebuild();
        var restored=((FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(origin)).getControllerBE();h.assertTrue(restored.ready() && restored.getHeight()==DistillationProfile.MAX_HEIGHT,"Removing the excessive layer restores the column");
        h.assertTrue(DistillationProfile.MAX_HEIGHT==30 && owner.getMaxLength(Direction.Axis.Y,1)==30,"A column may be 30 layers tall");
        restored.setHeight(31);h.assertTrue(restored.getHeight()==30,"A 31-layer height clamps to 30");restored.setHeight(30);
        h.assertTrue(DistillationProfile.fractionLayer(1,31,2)==-1 && DistillationProfile.fractionLayer(1,30,2)>=0,"A 31-layer column has no cut layers");
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=600)
    public static void airSplitsIntoTheAirCompositionAtThreeOutletsAndKeepsItsMass(GameTestHelper h) {
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.AIR_HEIGHT);reflux(owner);
        var feed=inlet(owner,2);
        h.assertTrue(fill(feed,1000,SIMULATE)==1000 && owner.stock(DistillationProfile.AIR)==0,"Simulating the feed does not fill the hold-up");
        h.assertTrue(feed.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(),1000),EXECUTE)==0,"The air inlet takes only air");
        h.assertTrue(fill(feed,4000,EXECUTE)==4000,"Cold dry air enters at layer 3");
        run(owner,4*DistillationProfile.CYCLE_TICKS+5);
        h.assertTrue(owner.stock(DistillationProfile.AIR)==0,"Four batches consume exactly 4000 mB of air");
        // Gas feed brings no liquid credit: oxygen leaves as cold vapour, never as liquid.
        h.assertTrue(outlet(owner,0).drain(FluidForm.LIQUID_OXYGEN.stack(1000),EXECUTE).isEmpty(),"Gaseous feed gives no liquid oxygen");
        var oxygen=outlet(owner,0).drain(1000,EXECUTE);
        h.assertTrue(oxygen.is(CEFluids.OXYGEN_GAS.get()) && oxygen.getAmount()==840,"Layer 1 gives the oxygen in the air as cold vapour: "+oxygen);
        var argon=outlet(owner,10).drain(1000,EXECUTE);
        h.assertTrue(argon.is(CEFluids.ARGON_GAS.get()) && argon.getAmount()==40,"Layer 11 gives crude argon: "+argon);
        var nitrogen=outlet(owner,14).drain(10000,EXECUTE);
        h.assertTrue(nitrogen.is(CEFluids.NITROGEN_GAS.get()) && nitrogen.getAmount()==3120,"Layer 15 gives high-purity nitrogen: "+nitrogen);
        h.assertTrue(outlet(owner,0).drain(new FluidStack(CEFluids.NITROGEN_GAS.get(),100),EXECUTE).isEmpty(),"An outlet gives only its own fluid");
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void compressedCooledAirIsSeparatedInTheColumn(GameTestHelper h) {
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.AIR_HEIGHT);reflux(owner);var feed=inlet(owner,2);
        h.assertTrue(feed.fill(net.createkombinat.thermal.AirImpurities.with(new FluidStack(CEFluids.AIR_GAS.get(),1000),net.createkombinat.thermal.AirImpurities.AMBIENT),EXECUTE)==0,"Atmospheric wet air is rejected");
        h.assertTrue(fill(feed,1000,EXECUTE)==1000,"Typed compressed air is accepted");run(owner,DistillationProfile.CYCLE_TICKS+5);
        h.assertTrue(owner.stock(DistillationProfile.AIR)==0 && outlet(owner,14).drain(1000,EXECUTE).getAmount()==780,"One fixed air batch is separated");h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=200)
    public static void aPumpFeedsColdDryAirFromATankIntoTheColumn(GameTestHelper h) {
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.AIR_HEIGHT);
        BlockPos pump=new BlockPos(6,4,5),tank=new BlockPos(7,4,5),motor=new BlockPos(7,4,6);
        h.setBlock(tank,CETransport.IRON_TANK.get().defaultBlockState());
        h.setBlock(pump,com.simibubi.create.AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,Direction.WEST));
        h.setBlock(new BlockPos(6,4,6),com.simibubi.create.AllBlocks.COGWHEEL.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,Direction.Axis.X));
        h.setBlock(motor,com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,Direction.WEST));
        var stored=((com.simibubi.create.content.fluids.tank.FluidTankBlockEntity)h.getBlockEntity(tank)).getTankInventory();
        stored.fill(net.createkombinat.thermal.FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(),80000),100,130000),EXECUTE);
        h.runAfterDelay(5,()->((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)h.getBlockEntity(motor)).generatedSpeed.setValue(64));
        h.succeedWhen(()->{
            var nitrogen=outlet(owner,14);
            h.assertTrue(owner.stock(DistillationProfile.AIR)>0 || nitrogen!=null && nitrogen.getFluidInTank(0).getAmount()>0,"Pumped compressed air reaches the column: "+stored.getFluidAmount());
        });
    }
    @GameTest(template="test_fractionation",timeoutTicks=150)
    public static void fourParallelAirBatchesConserveVolume(GameTestHelper h) {
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.AIR_HEIGHT);reflux(owner);
        int held=owner.stock(DistillationProfile.OXYGEN)+owner.stock(DistillationProfile.ARGON)+owner.stock(DistillationProfile.NITROGEN);
        h.assertTrue(owner.batchCapacity()==4 && fill(inlet(owner,2),4000,EXECUTE)==4000,"The 2×2 tower admits four parallel batches");
        run(owner,DistillationProfile.CYCLE_TICKS+5);
        int total=owner.stock(DistillationProfile.OXYGEN)+owner.stock(DistillationProfile.ARGON)+owner.stock(DistillationProfile.NITROGEN)-held;
        h.assertTrue(total==4000 && owner.stock(DistillationProfile.AIR)==0,"Four parallel batches conserve all supplied air");h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void fullOutputsAndRedstoneConsumeNothing(GameTestHelper h) {
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.AIR_HEIGHT);
        reflux(owner);int maximum=(owner.capacity()-owner.stock(DistillationProfile.NITROGEN))/780;
        // The column separates continuously: it fills its nitrogen buffer to the brim and keeps the air it has no room for.
        for (int batch=0;batch<=maximum;batch++) { fill(inlet(owner,2),1000,EXECUTE);run(owner,DistillationProfile.CYCLE_TICKS+5); }
        int nitrogen=owner.stock(DistillationProfile.NITROGEN), air=owner.stock(DistillationProfile.AIR);
        h.assertTrue(nitrogen==owner.capacity() && air>0 && air<1000 && owner.status().equals("products_full"),"A full product buffer stops the column with its remaining air: "
            +nitrogen+" of "+owner.capacity()+", air "+air+" "+owner.status());
        run(owner,400);h.assertTrue(owner.stock(DistillationProfile.AIR)==air && owner.stock(DistillationProfile.NITROGEN)==nitrogen,"Waiting with a full output changes nothing");
        outlet(owner,14).drain(1000,EXECUTE);run(owner,DistillationProfile.CYCLE_TICKS+5);
        h.assertTrue(owner.stock(DistillationProfile.AIR)==0,"Draining the product lets the remaining air through");
        fill(inlet(owner,2),1000,EXECUTE);h.getLevel().setBlock(owner.getBlockPos().west(),Blocks.REDSTONE_BLOCK.defaultBlockState(),3);run(owner,200);
        h.assertTrue(owner.status().equals("redstone") && owner.stock(DistillationProfile.AIR)==1000,"Redstone pauses the column and keeps its stock");
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=100)
    public static void reloadKeepsStockAndProgressWithoutDuplicatingABatch(GameTestHelper h) {
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.AIR_HEIGHT);
        fill(inlet(owner,2),1200,EXECUTE);run(owner,50);
        int[] before={owner.stock(DistillationProfile.AIR),owner.stock(DistillationProfile.OXYGEN),owner.stock(DistillationProfile.NITROGEN)};
        var saved=owner.saveWithoutMetadata(h.getLevel().registryAccess());owner.loadWithComponents(saved,h.getLevel().registryAccess());owner.rebuild();
        h.assertTrue(owner.stock(DistillationProfile.AIR)==before[0] && owner.stock(DistillationProfile.OXYGEN)==before[1] && owner.stock(DistillationProfile.NITROGEN)==before[2],
            "NBT restore retains the feed and the products made so far: "+owner.stock(DistillationProfile.AIR)+"/"+before[0]);
        run(owner,60);
        // Products never run ahead of the air taken: each 1000 mB of air gives 780 mB of nitrogen and 210 mB of oxygen.
        int consumed=1200-owner.stock(DistillationProfile.AIR);
        h.assertTrue(consumed>=1200-before[0] && owner.stock(DistillationProfile.NITROGEN)<=consumed*780/1000 && owner.stock(DistillationProfile.NITROGEN)>=consumed*780/1000-1
            && owner.stock(DistillationProfile.OXYGEN)<=consumed*210/1000 && owner.stock(DistillationProfile.OXYGEN)>=consumed*210/1000-1,
            "Reload keeps the progress and converts the air once: "+consumed+" air to "+owner.stock(DistillationProfile.NITROGEN)+" N2, "+owner.stock(DistillationProfile.OXYGEN)+" O2");
        h.succeed();
    }
    @GameTest(template="test_fractionation",timeoutTicks=200)
    public static void aFullCrudeTowerDrawsItsCutsAtTheTableLayers(GameTestHelper h) {
        var recipe=DistillationProfile.fraction("distill_crude");
        var order=java.util.List.of(CEPetroFluids.NAPHTHA.get(),CEPetroFluids.GASOLINE.get(),CEPetroFluids.KEROSENE.get(),CEPetroFluids.DIESEL.get(),CEPetroFluids.HEAVY_OIL.get());
        double previous=0;
        for(int i=0;i<order.size();i++) {
            var cut=recipe.outputs().get(i);double boiling=net.createkombinat.thermal.FluidMaterials.boilingOrder(cut);
            h.assertTrue(cut.is(order.get(i)) && boiling>previous,"Crude cuts sort light to heavy: naphtha < gasoline < kerosene < diesel < heavy oil, got "+cut+" at "+boiling+" K");previous=boiling;
        }
        var owner=build(h.getLevel(),h.absolutePos(new BlockPos(5,2,5)),1,DistillationProfile.REFERENCE_HEIGHT);
        h.assertTrue(DistillationProfile.feedLayer(DistillationProfile.REFERENCE_HEIGHT)==3,"A full tower takes its feed at layer 3 (the fourth block)");
        h.assertTrue(inlet(owner,3).fill(net.createkombinat.thermal.FluidThermal.at(FluidForm.PREHEATED_CRUDE_OIL.stack(1000),650),EXECUTE)==1000,"The inlet at layer 3 takes preheated crude");
        run(owner,recipe.ticks()+10);
        int[] layers={24,20,14,8,0};
        for(int layer=0;layer<DistillationProfile.REFERENCE_HEIGHT;layer++) {
            var port=outlet(owner,layer);
            int cut=-1;for(int i=0;i<layers.length;i++)if(layers[i]==layer)cut=i;
            if(cut<0) { h.assertTrue(port==null || port.drain(Integer.MAX_VALUE,SIMULATE).isEmpty(),"Layer "+layer+" has no crude cut");continue; }
            var expected=recipe.outputs().get(cut);var drawn=port.drain(Integer.MAX_VALUE,EXECUTE);
            h.assertTrue(drawn.is(expected.getFluid()) && drawn.getAmount()==expected.getAmount(),"Layer "+layer+" draws "+expected+" but gave "+drawn);
        }
        for(int slot=0;slot<6;slot++)h.assertTrue(owner.stock(slot)==0,"The whole batch left through the five cuts");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void requiredHeightFollowsTheNumberOfProducts(GameTestHelper h) {
        h.assertTrue(DistillationProfile.fraction("separate_nitric_oxide").outputs().size()==2 && DistillationProfile.requiredHeight("separate_nitric_oxide")==8,"A two-product fraction needs 8 layers");
        h.assertTrue(DistillationProfile.fraction("separate_hydrotreater_effluent").outputs().size()==3 && DistillationProfile.requiredHeight("separate_hydrotreater_effluent")==15,"A three-product fraction needs 15 layers");
        h.assertTrue(DistillationProfile.requiredHeight("distill_crude")==15 && DistillationProfile.requiredHeight("air")==15 && DistillationProfile.AIR_HEIGHT==15,"Crude oil and air need 15 layers");
        h.succeed();
    }
    @GameTest(template="test_fractionation")
    public static void rectangularColumnsAreIndependentOneBlockColumns(GameTestHelper h) {
        int index=0;
        for(int[] size:new int[][]{{1,2},{2,3},{3,2}}) {
            var at=h.absolutePos(new BlockPos(3+index++*8,2,5));
            for(int y=0;y<5;y++)for(int x=0;x<size[0];x++)for(int z=0;z<size[1];z++)
                h.getLevel().setBlock(at.offset(x,y,z),CEDistillation.COLUMN.get().defaultBlockState(),3);
            for(int y=0;y<5;y++)for(int x=0;x<size[0];x++)for(int z=0;z<size[1];z++)
                ((FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(at.offset(x,y,z))).rebuild();
            for(int y=0;y<5;y++)for(int x=0;x<size[0];x++)for(int z=0;z<size[1];z++) {
                var part=(FractionatingColumnBlockEntity)h.getLevel().getBlockEntity(at.offset(x,y,z));var c=part.getControllerBE();
                h.assertTrue(c.getWidth()==1 && c.getBlockPos().getX()==at.getX()+x && c.getBlockPos().getZ()==at.getZ()+z,"A rectangular block group splits into independent one-wide columns");
            }
        }
        h.succeed();
    }
}
