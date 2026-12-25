package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ColumnLadder;
import net.createkombinat.block.ReactionTowerBlock;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.IItemHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ReactionTowerGameTests {
    public static final BlockPos BASE=new BlockPos(21,2,4),CENTRE=BASE.offset(1,0,1);
    private static void build(GameTestHelper h,int layers){for(int y=0;y<layers;y++)for(int x=0;x<3;x++)for(int z=0;z<3;z++)h.setBlock(BASE.offset(x,y,z),CETransport.REACTION_TOWER.get());}
    static ReactionTowerBlockEntity owner(GameTestHelper h){return ((ReactionTowerBlockEntity)h.getBlockEntity(CENTRE)).owner();}
    private static IFluidHandler fluid(GameTestHelper h,BlockPos relative,Direction side){return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(relative),side);}
    public static IItemHandler items(GameTestHelper h,BlockPos relative,Direction side){return h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,h.absolutePos(relative),side);}
    private static void heat(GameTestHelper h){heat(h,BlazeBurnerBlock.HeatLevel.KINDLED);}
    private static void heat(GameTestHelper h,BlazeBurnerBlock.HeatLevel level){h.setBlock(BASE.offset(0,-1,0),AllBlocks.BLAZE_BURNER.get().defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL,level));}
    /** Builds and forms a 3x3 tower at once from its north-west bottom corner, with, unless empty, the catalyst in every layer; returns its owner. */
    public static ReactionTowerBlockEntity tower(ServerLevel level,BlockPos corner,int layers,ItemStack catalyst){
        for(int y=0;y<layers;y++)for(int x=0;x<3;x++)for(int z=0;z<3;z++)level.setBlock(corner.offset(x,y,z),CETransport.REACTION_TOWER.get().defaultBlockState(),3);
        com.simibubi.create.api.connectivity.ConnectivityHandler.formMulti((ReactionTowerBlockEntity)level.getBlockEntity(corner));
        var owner=((ReactionTowerBlockEntity)level.getBlockEntity(corner.offset(1,0,1))).owner();
        load(owner,layers,catalyst);
        return owner;
    }
    /** The feed and product port on the west side of a tower's bottom layer. */
    public static IFluidHandler port(ReactionTowerBlockEntity owner){return owner.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,owner.getBlockPos().west(),Direction.WEST);}
    /** Kindles a blaze burner under the tower's bottom corner. */
    public static void heat(ReactionTowerBlockEntity owner){heat(owner,BlazeBurnerBlock.HeatLevel.KINDLED);}
    /** Ammonia synthesis gives only 20 % of its feed's former heat per mB, so its beds need the seething preheat (450 C) to keep the iron catalyst near its 430 C design point. */
    public static void heat(ReactionTowerBlockEntity owner,BlazeBurnerBlock.HeatLevel level){owner.getLevel().setBlockAndUpdate(owner.getBlockPos().offset(-1,-1,-1),AllBlocks.BLAZE_BURNER.get().defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL,level));}
    /** A well-filled loop reads high pressure, and a recipe that is limited by its equilibrium converts the whole of a batch only there: the gauge follows the gas the tower holds, so a product buffer of the recipe's own gas stands in for the rest of the loop. */
    public static final int LOOP_GAS=250000;
    public static void pressurise(ReactionTowerBlockEntity owner,FluidStack gas){ pressurise(owner,gas,2); }
    /** The same in the product buffer {@code slot} (2 or 3); a recipe with one product leaves slot 3 free for any gas. */
    public static void pressurise(ReactionTowerBlockEntity owner,FluidStack gas,int slot){
        var registries=owner.getLevel().registryAccess();var tag=owner.saveWithoutMetadata(registries);
        tag.put("TowerTank"+slot,gas.copyWithAmount(LOOP_GAS).save(registries));owner.loadWithComponents(tag,registries);
    }
    /** Nitrogen and hydrogen 1 : 3 as one gas mixture at 8 bar: every 1000 mB is one batch of ammonia synthesis. */
    public static FluidStack synthesisFeed(int amount){return nitrogenHydrogen(amount,3);}
    /** {@code amount} mB of nitrogen and hydrogen at 8 bar, {@code hydrogenParts} parts of hydrogen to one of nitrogen. */
    public static FluidStack nitrogenHydrogen(int amount,int hydrogenParts){
        int nitrogen=amount/(1+hydrogenParts);
        var contents=new net.createkombinat.mixture.MixtureContents(java.util.Map.of(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.NITROGEN_GAS.get()),nitrogen,
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get()),amount-nitrogen));
        return net.createkombinat.thermal.FluidState.with(net.createkombinat.mixture.MixtureHelper.createStack(contents,false),293.15,8e5);
    }
    /** Fits the given catalyst into each of the first layers. */
    static void load(ReactionTowerBlockEntity owner,int layers,ItemStack catalyst){if(!catalyst.isEmpty())for(int i=0;i<layers;i++)owner.insert(catalyst.copy());}

    @GameTest(template="test_fractionation")
    public static void placementSetsTheTowerFrontAndItsLeftSideLadder(GameTestHelper h) {
        build(h, 3);
        h.runAfterDelay(10, () -> {
            var owner = owner(h);
            h.assertTrue(owner != null, "The tower formed");
            var level = h.getLevel();
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            for (Direction front : Direction.Plane.HORIZONTAL) {
                player.setYRot(front.getOpposite().toYRot());
                var block = CETransport.REACTION_TOWER.get();
                block.setPlacedBy(level, owner.getBlockPos(), owner.getBlockState(), player, block.asItem().getDefaultInstance());
                var saved = owner.saveWithoutMetadata(level.registryAccess());
                owner.loadWithComponents(saved, level.registryAccess());
                h.assertTrue(owner.front() == front, "The placed front survives saving: " + front);
                for (int y = 0; y < 3; y++) for (Direction wall : Direction.Plane.HORIZONTAL) {
                    for (int along = -1; along <= 1; along++) {
                        var outside = owner.getBlockPos().above(y).relative(wall, 2).relative(wall.getClockWise(), along);
                        boolean ladder = wall == front.getClockWise() && along == 1;
                        h.assertTrue(ColumnLadder.isLadderAt(level, outside) == ladder, "Exactly the left edge of the left wall is climbable: " + front);
                        if (ladder) {
                            player.setPos(outside.getX() + .5, outside.getY(), outside.getZ() + .5);
                            h.assertTrue(player.onClimbable(), "The tower ladder is recognized by player movement");
                        }
                    }
                }
            }
            h.succeed();
        });
    }

    @GameTest(template="test_fractionation")
    public static void aThreeByThreeTowerFormsWithAShaftAndPortsOnItsOuterSides(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);
            h.assertTrue(owner!=null && owner.layers()==3,"Three 3x3 layers form a tower owned by the bottom centre");
            h.assertTrue(ReactionTowerBlock.mask(h.getBlockState(CENTRE))==0 && ReactionTowerBlock.mask(h.getBlockState(BASE))==(1|8) && ReactionTowerBlock.mask(h.getBlockState(BASE.offset(1,1,0)))==1,"Only the outer faces are walls, so the inside is hollow: "+ReactionTowerBlock.mask(h.getBlockState(CENTRE))+" "+ReactionTowerBlock.mask(h.getBlockState(BASE))+" "+ReactionTowerBlock.mask(h.getBlockState(BASE.offset(1,1,0))));
            h.assertTrue(h.getBlockState(BASE).getValue(com.simibubi.create.content.fluids.tank.FluidTankBlock.SHAPE)==com.simibubi.create.content.fluids.tank.FluidTankBlock.Shape.PLAIN,"The shell has no windows");
            h.assertTrue(fluid(h,BASE.offset(0,0,1),Direction.WEST)!=null && fluid(h,CENTRE,Direction.DOWN)!=null && fluid(h,BASE.offset(2,2,1),Direction.EAST)!=null,"The bottom layer's sides, the middle of the underside and the top layer's sides connect");
            h.assertTrue(fluid(h,BASE.offset(0,1,1),Direction.WEST)==null && fluid(h,BASE,Direction.DOWN)==null && fluid(h,BASE.offset(0,0,1),Direction.EAST)==null,"The middle layer, the rest of the underside and inner faces connect nothing");
            h.assertTrue(items(h,CENTRE.above(2),Direction.UP)!=null && items(h,CENTRE,Direction.UP)==null,"Catalysts go in through the top");
            owner.process(5);
            h.assertTrue(owner.status().equals("no_feed") && fluid(h,BASE.offset(0,0,1),Direction.WEST).fill(synthesisFeed(1000),SIMULATE)==0,"Without catalyst the tower takes only what needs none: "+owner.status());
            h.setBlock(BASE.offset(0,2,0),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            h.runAfterDelay(10,()->{h.assertTrue(owner(h)==null && fluid(h,BASE.offset(0,0,1),Direction.WEST)==null,"A broken tower closes its ports");h.succeed();});
        });
    }
    @GameTest(template="test_fractionation")
    public static void everyExteriorBottomFaceAcceptsMixedFreshAndReturnFeed(GameTestHelper h) {
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);
            load(owner,3,CEItems.IRON_CATALYST.toStack());
            int nitrogen=0, hydrogen=0;
            for (Direction side : Direction.Plane.HORIZONTAL) for (int along=-1;along<=1;along++) {
                var at=CENTRE.relative(side).relative(side.getClockWise(),along);
                var input=fluid(h,at,side);
                h.assertTrue(input!=null,"Every bottom exterior face is an inlet, including corners: "+at+" "+side);
                var fresh=synthesisFeed(1000);
                var returned=nitrogenHydrogen(1250,4);
                h.assertTrue(input.fill(fresh,SIMULATE)==1000 && owner.contents(0).getAmount()==nitrogen,"Simulation leaves the shared feed untouched");
                h.assertTrue(input.fill(fresh,EXECUTE)==1000,"Fresh mixed feed enters on "+side+" at "+at);
                var returnPort=fluid(h,CENTRE.relative(side.getOpposite()),side.getOpposite());
                h.assertTrue(returnPort.fill(returned,EXECUTE)==1250,"Hydrogen-rich return gas enters concurrently on the opposite wall");
                nitrogen+=500;hydrogen+=1500;
                h.assertTrue(owner.contents(0).getAmount()==nitrogen && owner.contents(1).getAmount()==hydrogen,"Both inlets fill the same feed buffers");
                h.assertTrue(fluid(h,at.above(),side)==null && fluid(h,at.above(2),side).fill(fresh,EXECUTE)==0,"Neither middle nor top admits feed");
                h.assertTrue(fluid(h,at,Direction.DOWN)==null && fluid(h,CENTRE,Direction.DOWN).fill(fresh,EXECUTE)==0,"The underside admits no feed");
            }
            var excess=fluid(h,CENTRE.west(),Direction.WEST).drain(Integer.MAX_VALUE,EXECUTE);
            h.assertTrue(excess.getAmount()==3000 && GasJunctionGameTests.amountOf(excess,CEFluids.HYDROGEN_GAS.get())==3000,"All the unused return hydrogen is recoverable");
            h.succeed();
        });
    }

    @GameTest(template="test_fractionation")
    public static void aCachedCornerPortAcceptsReturnGasAfterInitialization(GameTestHelper h) {
        var owner=tower(h.getLevel(),h.absolutePos(BASE),3,CEItems.IRON_CATALYST.toStack());
        var cached=fluid(h,BASE,Direction.NORTH);
        h.assertTrue(cached!=null,"The newly formed corner exposes its port before ticking");
        h.runAfterDelay(10,()->{
            h.assertTrue(cached.fill(nitrogenHydrogen(1250,4),EXECUTE)==1250,"A cached handler can still split returned gas after the owner initializes");
            h.assertTrue(owner.contents(0).getAmount()==250 && owner.contents(1).getAmount()==750,"Both reactants reached the shared buffers");
            h.assertTrue(fluid(h,BASE,Direction.WEST).drain(250,EXECUTE).getAmount()==250,"The other exterior face can recover the excess");
            h.succeed();
        });
    }

    @GameTest(template="test_fractionation")
    public static void aPipeRunningPastTheTowerAddsAndRemovesItsBranchWithFormation(GameTestHelper h) {
        build(h,2);
        var pipe=CENTRE.west(2);
        var state=AllBlocks.FLUID_PIPE.getDefaultState();
        for (Direction side : Direction.values()) state=state.setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side),side.getAxis()==Direction.Axis.Z);
        h.setBlock(pipe.north(),state);h.setBlock(pipe.south(),state);h.setBlock(pipe,state);
        var east=com.simibubi.create.content.fluids.pipes.FluidPipeBlock.EAST;
        h.runAfterDelay(10,()->{
            h.assertTrue(!h.getBlockState(pipe).getValue(east),"An incomplete tower does not add a branch to an existing pipe");
            for (int x=0;x<3;x++) for (int z=0;z<3;z++) h.setBlock(BASE.offset(x,2,z),CETransport.REACTION_TOWER.get());
        });
        h.runAfterDelay(25,()->{
            h.assertTrue(owner(h)!=null && h.getBlockState(pipe).getValue(east),"Formation causes the existing pipe to add the tower branch");
            h.setBlock(BASE.above(2),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(40,()->{
            h.assertTrue(owner(h)==null && !h.getBlockState(pipe).getValue(east),"Breaking the tower closes the existing pipe branch");
            h.succeed();
        });
    }

    @GameTest(template="test_fractionation",timeoutTicks=400)
    public static void pipesOnAllFourWallsFeedTheTowerAfterItForms(GameTestHelper h) {
        var sources=new java.util.ArrayList<com.simibubi.create.content.fluids.tank.FluidTankBlockEntity>();
        var starts=new java.util.ArrayList<Integer>();
        var motors=new java.util.ArrayList<com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity>();
        var mixture=net.createkombinat.mixture.MixtureHelper.merge(
            GasJunctionGameTests.gas(CEOstwaldFluids.NITRIC_OXIDE.get(),2000),GasJunctionGameTests.gas(CEFluids.OXYGEN_GAS.get(),1000),true);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var wall=CENTRE.relative(side).relative(side.getClockWise());
            var pipe=wall.relative(side);
            var pump=wall.relative(side,2);
            var source=wall.relative(side,3);
            h.setBlock(source,CETransport.IRON_TANK.get());
            var tank=(com.simibubi.create.content.fluids.tank.FluidTankBlockEntity)h.getBlockEntity(source);
            var feed=side==Direction.SOUTH ? net.createkombinat.mixture.MixtureHelper.merge(mixture,GasJunctionGameTests.gas(CEFluids.OXYGEN_GAS.get(),500),true) : mixture.copy();
            int filled=tank.getTankInventory().fill(feed,EXECUTE);
            h.assertTrue(filled>0,"The finite mixed gas source filled on "+side);
            sources.add(tank);starts.add(filled);
            var pipeState=CETransport.STAINLESS_PIPE.get().defaultBlockState();
            for (Direction face : Direction.values()) pipeState=pipeState.setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.PROPERTY_BY_DIRECTION.get(face),face.getAxis()==side.getAxis());
            h.setBlock(pipe,pipeState);
            var pumpBlock=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(CreateKombinat.location("stainless_steel_pump"));
            var facing=net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
            var axis=net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
            h.setBlock(pump,pumpBlock.defaultBlockState().setValue(facing,side.getOpposite()));
            h.setBlock(pump.above(),AllBlocks.COGWHEEL.getDefaultState().setValue(axis,side.getAxis()));
            var motor=pump.above().relative(side);
            h.setBlock(motor,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(facing,side.getOpposite()));
            var drive=(com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)h.getBlockEntity(motor);
            drive.generatedSpeed.setValue(0);motors.add(drive);
        }
        // Let Create discover the closed endpoints, then form the tower with the pipes already installed.
        h.runAfterDelay(10,()->build(h,3));
        h.runAfterDelay(25,()->{
            var owner=owner(h);
            h.assertTrue(owner!=null,"The tower formed beside existing pipes");
            for (var motor : motors) motor.generatedSpeed.setValue(16);
        });
        h.succeedWhen(()->{
            h.assertTrue(h.getTick()>=45,"Waiting for the formed tower and powered pipes");
            var owner=owner(h);
            h.assertTrue(owner!=null,"The tower still owns the shared inventory");
            int supplied=0;
            for (int i=0;i<sources.size();i++) {
                int moved=starts.get(i)-sources.get(i).getTankInventory().getFluidAmount();
                h.assertTrue(moved>0,"Each of the four independently pumped corner faces supplies fluid: "+i);
                supplied+=moved;
            }
            var through=net.createkombinat.mixture.GasPassThrough.of(owner).gas();
            h.assertTrue(owner.contents(0).getAmount()>0 && owner.contents(1).getAmount()>0,"Actual pipes deliver both reactants");
            h.assertTrue(Math.abs(owner.contents(0).getAmount()+owner.contents(1).getAmount()+through.getAmount()+owner.contents(2).getAmount()*1.5-supplied)<=1,"All gas withdrawn from the four sources is accounted for in the tower");
        });
    }

    @GameTest(template="test_fractionation")
    public static void oneKindOfCatalystGoesInFromTheBottomUp(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);
            owner.insert(new ItemStack(CEItems.OXIDATION_CATALYST.get()));
            h.assertTrue(owner.layer(0).catalystStack().is(CEItems.OXIDATION_CATALYST.get()) && !owner.canInsert(new ItemStack(CEItems.IRON_CATALYST.get())),"The lowest layer fills first and every tray holds the same catalyst");
            var top=items(h,CENTRE.above(2),Direction.UP);
            h.assertTrue(top.insertItem(1,new ItemStack(CEItems.OXIDATION_CATALYST.get()),false).isEmpty() && top.extractItem(1,1,false).isEmpty(),"A funnel adds catalyst and cannot take a working one out");
            h.assertTrue(owner.takeTop().is(CEItems.OXIDATION_CATALYST.get()) && owner.takeTop().is(CEItems.OXIDATION_CATALYST.get()) && owner.takeTop().isEmpty(),"The wrench takes only catalysts, highest first");
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void excessGasAndAmmoniaLeaveAtTheSameTemperature(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);load(owner,3,new ItemStack(CEItems.IRON_CATALYST.get()));
            var feed=fluid(h,BASE.offset(2,0,1),Direction.EAST);
            var product=fluid(h,BASE.offset(0,0,1),Direction.WEST);
            var charge=nitrogenHydrogen(1250,4);
            h.assertTrue(feed.fill(charge,EXECUTE)==1250,"Cold feed enters the unheated tower");
            var cold=product.drain(1000,EXECUTE);
            h.assertTrue(cold.getAmount()==250 && Math.abs(net.createkombinat.thermal.FluidState.kelvin(cold)-293.15)<.01,"No free heat without a burner");
            heat(h);
            h.assertTrue(feed.fill(charge,EXECUTE)==1250,"The same feed enters the heated tower");
            var bypass=product.drain(1000,SIMULATE);
            double target=FluidForm.HOT_AMMONIA.kelvin();
            h.assertTrue(bypass.getAmount()==250 && Math.abs(net.createkombinat.thermal.FluidState.kelvin(bypass)-target)<.01,"Excess gas between reaction steps is already hot");
            owner.process(100);
            var mixed=product.drain(Integer.MAX_VALUE,EXECUTE);
            h.assertTrue(mixed.getAmount()>250 && Math.abs(net.createkombinat.thermal.FluidState.kelvin(mixed)-target)<.01,"Mixed outlet stays at synthesis temperature");
            h.assertTrue(Math.abs(net.createkombinat.thermal.FluidState.kelvin(charge)-293.15)<.01,"The supply stack remains cold");
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void eachWorkingLayerRunsOneSynthesisBatchWhenHeated(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);load(owner,3,new ItemStack(CEItems.IRON_CATALYST.get()));
            var feed=fluid(h,BASE.offset(2,0,1),Direction.EAST);var product=fluid(h,BASE.offset(0,0,1),Direction.WEST);
            h.assertTrue(fluid(h,BASE.offset(2,2,1),Direction.EAST).fill(synthesisFeed(1000),SIMULATE)==0 && fluid(h,CENTRE,Direction.DOWN).fill(synthesisFeed(1000),SIMULATE)==0,"A reactor takes its feed only at the bottom layer's sides");
            h.assertTrue(feed.fill(synthesisFeed(3000),EXECUTE)==3000,"Three batches of feed fit");pressurise(owner,FluidForm.HOT_AMMONIA.stack(1));
            owner.process(100);h.assertTrue(owner.status().equals("heat") && owner.tank(0).getAmount()==750,"Without heat nothing reacts: "+owner.status());
            heat(h,BlazeBurnerBlock.HeatLevel.SEETHING);owner.process(5);h.assertTrue(owner.status().equals("running") && owner.tank(0).getAmount()<750 && owner.tank(0).getAmount()>0,"A batch converts over its cycle: "+owner.status()+" "+owner.tank(0).getAmount());
            owner.process(5);var made=product.drain(1000000,EXECUTE);
            h.assertTrue(owner.tank(0).isEmpty() && FluidForm.HOT_AMMONIA.matches(made) && made.getAmount()==LOOP_GAS+1500,"Three layers run three batches, drawn from another bottom side: "+made.getAmount());
            h.assertTrue(owner.layer(0).catalystStack().getDamageValue()==1 && owner.layer(2).catalystStack().getDamageValue()==1,"Each layer wears its own catalyst");
            feed.fill(synthesisFeed(1500),EXECUTE);pressurise(owner,FluidForm.HOT_AMMONIA.stack(1));owner.process(100);
            int wear=0;for(int layer=0;layer<3;layer++)wear+=owner.layer(layer).catalystStack().getDamageValue();
            // Conversion is continuous: one and a half batches of feed go straight through, and only the batch that completes wears a bed.
            h.assertTrue(owner.tank(0).isEmpty() && fluid(h,CENTRE,Direction.DOWN).drain(1000000,SIMULATE).getAmount()==LOOP_GAS+750 && wear==4,
                "One and a half batches convert continuously and the completed batch wears one more bed: "+owner.tank(0).getAmount()+" left, wear "+wear);
            owner.process(100);h.assertTrue(owner.status().equals("no_feed"),"With its feed used up the reactor waits: "+owner.status());
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void oxygenAloneNeverSelectsCarbonMonoxide(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);load(owner,1,new ItemStack(CEItems.OXIDATION_CATALYST.get()));
            var feed=fluid(h,BASE.offset(1,0,0),Direction.NORTH);
            var out=fluid(h,BASE.offset(1,0,2),Direction.SOUTH);
            h.assertTrue(feed.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(),625),EXECUTE)==625,"Oxygen can arrive first");
            owner.process(100);
            h.assertTrue(owner.recipe()==null && owner.shownRecipe()==null && owner.tank(1).getAmount()==625
                && owner.tank(2).isEmpty(),"Oxygen alone cannot identify or run a reaction");
            feed.fill(new FluidStack(CEFluids.AMMONIA_GAS.get(),100),EXECUTE);
            owner.process(100);
            h.assertTrue(FluidForm.HOT_NITRIC_OXIDE_MIXTURE.matches(out.drain(250,EXECUTE)),"Ammonia oxidation runs");
            owner.process(100);
            h.assertTrue(owner.recipe()==null && owner.shownRecipe()!=null && owner.shownRecipe().id().equals("oxidize_ammonia")
                && owner.tank(1).getAmount()==500 && owner.tank(2).isEmpty(),"Residual oxygen preserves the last real reaction");
            feed.fill(new FluidStack(net.createkombinat.registry.CEProcessFluids.CARBON_MONOXIDE.get(),1000),EXECUTE);
            owner.process(100);
            h.assertTrue(owner.tank(2).is(net.createkombinat.registry.CEProcessFluids.CARBON_DIOXIDE.get()),"Real CO still oxidises");
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void otherCatalystsRunTheirOwnTwoFeedReactions(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);load(owner,2,new ItemStack(CEItems.OXIDATION_CATALYST.get()));
            var feed=fluid(h,BASE.offset(1,0,0),Direction.NORTH);
            h.assertTrue(feed.fill(synthesisFeed(1000),SIMULATE)==0,"A feed the oxidation catalyst cannot use is refused");
            h.assertTrue(feed.fill(new FluidStack(CEFluids.AMMONIA_GAS.get(),200),EXECUTE)==200 && feed.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(),250),EXECUTE)==250,"Both feeds of the reaction share one port");
            owner.process(100);
            var made=fluid(h,BASE.offset(1,0,2),Direction.SOUTH).drain(1000000,EXECUTE);
            h.assertTrue(FluidForm.HOT_NITRIC_OXIDE_MIXTURE.matches(made) && made.getAmount()==500 && owner.tank(0).isEmpty() && owner.tank(1).isEmpty(),"Two trays oxidise two batches of ammonia: "+made.getAmount()+" "+owner.status());
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void aFullOutletStopsTheTowerWithoutUsingFeed(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            heat(h);var owner=owner(h);load(owner,3,new ItemStack(CEItems.IRON_CATALYST.get()));var feed=fluid(h,BASE.offset(2,0,1),Direction.EAST);
            for(int i=0;i<300 && !owner.status().equals("output");i++){feed.fill(synthesisFeed(30000-owner.tank(0).getAmount()-owner.tank(1).getAmount()),EXECUTE);owner.process(100);}
            int product=owner.tank(2).getAmount(),left=owner.tank(0).getAmount();owner.process(100);
            h.assertTrue(owner.status().equals("output") && left>=250 && owner.tank(0).getAmount()==left && owner.tank(2).getAmount()==product,"A full outlet keeps the feed: "+owner.status()+" "+left+" "+product);
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void aSpentCatalystStopsItsLayerAndComesOutThroughTheTop(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            heat(h);var owner=owner(h);var worn=new ItemStack(CEItems.IRON_CATALYST.get());worn.setDamageValue(worn.getMaxDamage()-1);load(owner,1,worn);
            fluid(h,BASE.offset(2,0,1),Direction.EAST).fill(synthesisFeed(2000),EXECUTE);
            pressurise(owner,FluidForm.HOT_AMMONIA.stack(1));
            // One hot bed runs faster than its recipe's own time, so the batch is taken in small steps: it ends within a step of the first batch.
            for(int i=0;i<800 && !owner.status().equals("catalyst");i++)owner.process(1);
            int left=owner.tank(0).getAmount();
            h.assertTrue(left>=200 && left<=250 && owner.status().equals("catalyst"),"The last batch spends the catalyst and the tower stops: "+owner.status()+" "+left);
            var spent=items(h,CENTRE.above(2),Direction.UP).extractItem(0,1,false);
            h.assertTrue(spent.is(CEItems.IRON_CATALYST.get()) && owner.layer(0).catalystStack().isEmpty(),"A funnel takes the spent catalyst out");
            h.assertTrue(worn.getMaxDamage()==CEItems.CATALYST_BATCHES && h.getLevel().getRecipeManager().byKey(CreateKombinat.location("iron_catalyst_regeneration")).isPresent() && !spent.isRepairable(),"A catalyst lasts "+CEItems.CATALYST_BATCHES+" batches and comes back with metal, not by joining two worn ones");
            var saved=owner.saveWithoutMetadata(h.getLevel().registryAccess());owner.loadWithComponents(saved,h.getLevel().registryAccess());
            h.assertTrue(owner.tank(0).getAmount()==left,"The feed survives a reload");
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void aFreshTowerHasATrayInEveryLayerAndNeverSeparatesGasFromLiquid(GameTestHelper h){
        build(h,6);
        h.runAfterDelay(10,()->{
            var owner=owner(h);var bottom=fluid(h,BASE.offset(0,0,1),Direction.WEST);
            h.assertTrue(owner.trayCounts()[0]==6 && owner.trayCounts()[1]==0,"Every layer has its tray and none holds a catalyst");
            bottom.fill(FluidForm.HOT_REACTOR_COOLANT.stack(12000),EXECUTE);
            owner.process(5);
            h.assertTrue(!owner.status().equals("running") && owner.tank(2).isEmpty() && owner.tank(3).isEmpty(),"The tower has no gas-liquid separator mode: "+owner.status());
            h.succeed();
        });
    }
    @GameTest(template="test_fractionation")
    public static void catalystGoesInOnlyThroughTheOpenHatchWhichStopsTheTower(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            var owner=owner(h);var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);var top=h.absolutePos(CENTRE.above(2));
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(top).add(0,.5,0),Direction.UP,top,false);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(CEItems.OXIDATION_CATALYST.get()));
            h.getLevel().getBlockState(top).useItemOn(player.getMainHandItem(),h.getLevel(),player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
            h.assertTrue(!owner.hatchOpen() && owner.layer(0).catalystStack().isEmpty() && player.getMainHandItem().getCount()==1,"A shut hatch keeps catalyst out");
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            var rim=new net.minecraft.world.phys.BlockHitResult(hit.getLocation().add(.46,0,.46),Direction.UP,top,false);
            var roof=h.getLevel().getBlockState(top);
            var outline=roof.getShape(h.getLevel(),top,net.minecraft.world.phys.shapes.CollisionContext.of(player));
            h.assertTrue(outline.max(Direction.Axis.Y)==1.5,"The handle is targetable above the hatch");
            var wheel=new net.minecraft.world.phys.BlockHitResult(top.getCenter().add(.4375,.9,0),Direction.EAST,top,false);
            for(int step=1;step<=8;step++){
                roof.useWithoutItem(h.getLevel(),player,rim);
                h.assertTrue(!owner.hatchOpen(),"Rim stays locked before the last turn");
                roof.useWithoutItem(h.getLevel(),player,wheel);
                h.assertTrue(owner.halfTurns()==step && !owner.hatchOpen(),"Each wheel click unlocks half a turn");
            }
            roof.useWithoutItem(h.getLevel(),player,wheel);
            h.assertTrue(!owner.hatchOpen(),"Holding the wheel cannot lift the hatch");
            roof.useWithoutItem(h.getLevel(),player,rim);
            h.assertTrue(owner.hatchOpen(),"The unlocked rim opens");
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(CEItems.OXIDATION_CATALYST.get()));
            h.getLevel().getBlockState(top).useItemOn(player.getMainHandItem(),h.getLevel(),player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
            h.assertTrue(owner.layer(0).catalystStack().is(CEItems.OXIDATION_CATALYST.get()) && player.getMainHandItem().isEmpty(),"Through the open hatch the catalyst drops onto the lowest layer");
            owner.takeTop();
            var feed=fluid(h,BASE.offset(2,0,1),Direction.EAST);
            h.assertTrue(feed.fill(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(),100),EXECUTE)==100 && feed.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(),50),EXECUTE)==50,"Trays without catalyst take the feed of a reaction that needs none");
            owner.process(200);
            h.assertTrue(owner.status().equals("hatch") && owner.tank(0).isEmpty(),"Nothing reacts while the hatch is open: "+owner.status());
            owner.toggleHatch();
            feed.fill(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(),100),EXECUTE);
            owner.process(200);
            h.assertTrue(!owner.hatchOpen() && owner.tank(0).isEmpty() && owner.pressure()<.102f,"A closed but loose hatch vents");
            player.setShiftKeyDown(true);
            for(int i=0;i<8;i++) roof.useWithoutItem(h.getLevel(),player,wheel);
            h.assertTrue(owner.halfTurns()==0,"Shift-use seals the hatch");
            feed.fill(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(),100),EXECUTE);
            feed.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(),50),EXECUTE);
            owner.process(200);
            h.assertTrue(owner.tank(0).isEmpty() && owner.tank(1).isEmpty() && fluid(h,CENTRE,Direction.DOWN).drain(1000,SIMULATE).is(CEOstwaldFluids.NITROGEN_DIOXIDE.get()),"Shut, the empty trays oxidise nitric oxide: "+owner.status()+" "+owner.tank(2).getFluid());
            feed.fill(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(),100),EXECUTE);owner.turnHandle(false);
            h.assertTrue(owner.tank(0).isEmpty() && owner.tank(2).isEmpty(),"Breaking the seal releases the gas");
            h.succeed();
        });
    }
    /** Runs the synthesis long enough for the gauges to settle, keeping the feed topped up and the product drawn off; returns the temperatures from the top layer down. */
    private static float[] settle(ReactionTowerBlockEntity owner,IFluidHandler feed,IFluidHandler product){
        for(int i=0;i<12;i++){feed.fill(synthesisFeed(Math.min(30000,384000-owner.tank(0).getAmount()-owner.tank(1).getAmount())),EXECUTE);owner.process(100);product.drain(1000000,EXECUTE);}
        return new float[]{owner.layerTemperature(2),owner.layerTemperature(1),owner.layerTemperature(0)};
    }
    @GameTest(template="test_fractionation")
    public static void theGaugesShowTheLoopPressureAndTheHeatMovingDownAsTheCatalystWears(GameTestHelper h){
        build(h,3);
        h.runAfterDelay(10,()->{
            heat(h);var owner=owner(h);load(owner,3,new ItemStack(CEItems.IRON_CATALYST.get()));
            var feed=fluid(h,BASE.offset(2,0,1),Direction.EAST);var product=fluid(h,BASE.offset(0,0,1),Direction.WEST);
            var fresh=settle(owner,feed,product);
            h.assertTrue(fresh[0]>fresh[1] && fresh[1]>fresh[2] && fresh[2]>=380,"Fresh catalyst runs hottest in the upper stage: "+java.util.Arrays.toString(fresh));
            feed.fill(synthesisFeed(ReactionTowerBlockEntity.VOLUME_PER_LAYER*64*3*4/5-owner.tank(0).getAmount()-owner.tank(1).getAmount()),EXECUTE);
            for(int i=0;i<6;i++)owner.process(5);
            h.assertTrue(owner.pressure()>=15 && owner.pressure()<=25,"A well-filled loop reads 15 to 25 MPa: "+owner.pressure());
            for(int i=0;i<3;i++)owner.takeTop();
            var worn=new ItemStack(CEItems.IRON_CATALYST.get());worn.setDamageValue(worn.getMaxDamage()/2);
            for(int i=0;i<3;i++)owner.insert(worn.copy());
            var aged=settle(owner,feed,product);
            h.assertTrue(aged[0]<fresh[0]-4 && aged[2]>fresh[2]+1 && aged[1]>fresh[1],"Worn catalyst leaves the upper stage cooler and heats the lower ones: "+java.util.Arrays.toString(fresh)+" -> "+java.util.Arrays.toString(aged));
            h.succeed();
        });
    }

    @GameTest(template="test_empty")
    public static void synthesisRecipesCarryTheirHeatOfReaction(GameTestHelper h){
        // The ammonia batch is 1000 mB (250 N2 + 750 H2) but converts 20 % of the N2 per pass: 50 mB N2. Heat units per batch (kJ) = moles of the key gas (mB at the gas mole basis) times the enthalpy of reaction per mole (J) over a thousand.
        double perMb=net.createkombinat.chemistry.Moles.PER_GAS_MILLIBUCKET/1000;
        var expected=java.util.Map.of("synthesize_ammonia",1000*perMb/20*92400,"synthesize_methanol",250*perMb*90600,"oxidize_carbon_monoxide",1000*perMb*283000,
            "water_gas_shift",250*perMb*41200,"iron_ft_synthesis",250*perMb*165000,"oxidize_sulfur_dioxide",100*perMb*98900);
        for(var entry:expected.entrySet()){
            var recipe=net.createkombinat.chemistry.ProcessRecipe.all().stream().filter(r->r.id().equals(entry.getKey())).findFirst().orElse(null);
            h.assertTrue(recipe!=null && Math.abs(recipe.reactionHeat()-entry.getValue())<=entry.getValue()*.01+1,entry.getKey()+" gives its enthalpy of reaction: "+(recipe==null ? "missing" : recipe.reactionHeat())+" vs "+entry.getValue());
        }
        h.assertTrue(net.createkombinat.chemistry.ProcessRecipe.all().stream().filter(r->r.id().equals("distill_crude")).allMatch(r->r.reactionHeat()==0),"A separation has no heat of reaction");
        h.succeed();
    }
}
