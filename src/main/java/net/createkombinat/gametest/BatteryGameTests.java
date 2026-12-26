package net.createkombinat.gametest;

import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import net.minecraft.resources.ResourceLocation;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.content.fluids.spout.FillingBySpout;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.createkombinat.registry.CEBattery;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.registry.CESafety;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.registry.CEWorldFluids;
import net.createkombinat.safety.CorrosiveContact;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class BatteryGameTests {
    @GameTest(template = "test_petrochemical")
    public static void wireBatteryToHead(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        var owner = ElectrolysisCellGameTests.assemble(level, at, 1, Direction.NORTH);
        var battery = at.east(2);
        level.setBlockAndUpdate(battery, CEBattery.LEAD_ACID_TERMINAL.get().defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var spool = new ItemStack(CEEItems.COPPER_WIRE_SPOOL.get(), 3);
        player.setItemInHand(hand, spool);
        var wiring = InfrastructureSavedData.load(level);
        boolean enabled = owner.enabled();
        for (int pin = 0; pin < 2; pin++) {
            var source = new InWorldNode(pin, battery);
            var target = new InWorldNode(pin, at.above(2));
            for (int click = 0; click < 2; click++) {
                boolean head = click != pin;
                var pos = head ? at.above(2) : battery;
                var hit = new BlockHitResult((head ? target : source).getPosition(level), Direction.UP, pos, false);
                var result = level.getBlockState(pos).useItemOn(spool, level, player, hand, hit);
                if (head) h.assertTrue(result == net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION, "Skip plate lift");
                spool.useOn(new UseOnContext(player, hand, hit));
            }
            h.assertTrue(wiring.isConnected(source, target) && owner.enabled() == enabled, "Wire without moving plates");
        }
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void insertingAtFrontMovesTheWiredCell(GameTestHelper h) {
        var level = h.getLevel();
        var at = new BlockPos(2, 2, 2);
        var pos = h.absolutePos(at);
        h.setBlock(at.below(), Blocks.STONE);
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        h.setBlock(at, block.defaultBlockState());
        var bank = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
        bank.electrolyte(0).fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 500), IFluidHandler.FluidAction.EXECUTE);
        bank.supplied(0, 230, true, level.getGameTime());
        double charge = bank.charge(0);
        var source = pos.west();
        level.setBlockAndUpdate(source, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        block.ensureNodesExist(level, pos, level.getBlockState(pos));
        CEEBlocks.CREATIVE_BATTERY.get().ensureNodesExist(level, source, level.getBlockState(source));
        var wiring = InfrastructureSavedData.load(level);
        var copper = CEERegistries.WIRE_TYPE.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
        for (int i = 0; i < 2; i++) wiring.connect(new InWorldNode(1 - i, source), new InWorldNode(i, pos), copper);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var item = new ItemStack(CEBattery.LEAD_ACID_TERMINAL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(pos.below().getCenter().add(.25, .5, -.4), Direction.UP, pos.below(), false)));
        h.assertTrue(item.isEmpty() && charge > 0 && bank.charge(1) == charge && bank.charge(0) == 0, "Stored charge follows the moved cell");
        h.assertTrue(bank.electrolyte(0).getFluidAmount() == 500 && bank.electrolyte(1).getFluidAmount() == 500, "Acid follows the moved cell");
        for (int i = 0; i < 2; i++)
            h.assertTrue(wiring.isConnected(new InWorldNode(1 - i, source), new InWorldNode(i + 2, pos)), "Wire follows post " + i);
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void placementMatchesCeeAccumulator(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var support = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        var battery = CEBattery.LEAD_ACID_TERMINAL.get();
        var reference = CEEBlocks.ACCUMULATOR.get();
        for (Direction face : Direction.values()) {
            var pos = support.relative(face);
            for (int edge = 0; edge < 4; edge++) {
                for (int corner = 0; corner < 4; corner++) {
                    var expected = new java.util.ArrayList<java.util.Map<Integer, Vec3>>();
                    for (Block block : new Block[] {reference, battery}) {
                        for (int step = 0; step < 2; step++) {
                            double a = step == 0 ? new double[] {.1, .9, .5, .5}[edge] : (corner % 2 == 0 ? .1 : .9);
                            double b = step == 0 ? new double[] {.5, .5, .1, .9}[edge] : (corner < 2 ? .1 : .9);
                            Vec3 offset = switch (face.getAxis()) {
                                case X -> new Vec3(0, a - .5, b - .5);
                                case Y -> new Vec3(a - .5, 0, b - .5);
                                case Z -> new Vec3(a - .5, b - .5, 0);
                            };
                            var hit = support.getCenter().add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)).add(offset);
                            player.setItemInHand(hand, new ItemStack(block));
                            player.getItemInHand(hand).useOn(new UseOnContext(player, hand, new BlockHitResult(hit, face, support, false)));
                            var state = level.getBlockState(pos);
                            h.assertTrue(state.is(block), "Placement failed " + face + " " + block);
                            if (block == reference) {
                                expected.add(reference.getNodePositions(level, pos, state));
                            } else {
                                var actual = battery.getNodePositions(level, pos, state);
                                h.assertTrue(actual.size() == 2 + step * 2 && expected.get(step).size() == actual.size(), "Terminal count " + state);
                                for (int n = 0; n < actual.size(); n++)
                                    h.assertTrue(actual.get(n).distanceToSqr(expected.get(step).get(n)) < 1e-8,
                                        "CEE mismatch " + face + " " + edge + " " + corner + " " + n + " " + state + " " + actual.get(n) + " vs " + expected.get(step).get(n));
                            }
                        }
                        level.removeBlock(pos, false);
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 120)
    public static void twoBatteriesKeepTheirElectrolyteAndDropSeparately(GameTestHelper h) {
        h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var dry = new ItemStack(CEBattery.EMPTY_LEAD_ACID_BATTERY.get());
        player.setItemInHand(hand, dry);
        dry.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(0, .5, 0), Direction.UP, pos.below(), false)));
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        h.assertTrue(dry.getCount() == 1 && level.isEmptyBlock(pos) && dry.isBarVisible() && dry.getBarWidth() == 7, "Unfinished cell shows progress and cannot be placed");
        var completed = new ItemStack(block);
        h.assertTrue(!completed.isBarVisible(), "Completed cell has no assembly bar");
        player.setItemInHand(hand, completed);
        completed.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(0, .5, 0), Direction.UP, pos.below(), false)));
        var first = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
        first.electrolyte().drain(500, IFluidHandler.FluidAction.EXECUTE);
        player.setItemInHand(hand, dry);
        dry.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(-.25, .5, .4), Direction.UP, pos.below(), false)));
        h.assertTrue(dry.getCount() == 1 && !level.getBlockState(pos).getValue(BatteryTerminalBlock.DOUBLE), "Unfinished cell cannot join a bank");
        var filled = new ItemStack(block);
        player.setItemInHand(hand, filled);
        filled.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(-.25, .5, .4), Direction.UP, pos.below(), false)));
        h.assertTrue(filled.isEmpty() && level.getBlockState(pos).getValue(BatteryTerminalBlock.DOUBLE), "A second click adds one cell");
        h.assertTrue(!level.getBlockState(pos).getValue(BatteryTerminalBlock.SECOND_REVERSED), "Base click preserves the original parallel orientation");
        h.runAfterDelay(50, () -> {
            var bank = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
            var state = level.getBlockState(pos);
            h.assertTrue(block.getNodePositions(level, pos, state).size() == 4, "Four terminals per pair");
            h.assertTrue(bank.electrolyte(0).isEmpty() && bank.electrolyte(1).getFluidAmount() == 500, "Only the creative cell is filled");
            long time = level.getGameTime();
            h.assertTrue(!bank.ready(0, time) && bank.ready(1, time), "Readiness is independent");
            bank.supplied(1, 230, true, time);
            h.assertTrue(bank.charge(0) == 0 && bank.charge(1) > 0, "Only the wired cell charges");
            var saved = bank.saveCustomOnly(level.registryAccess());
            bank.electrolyte(1).drain(500, IFluidHandler.FluidAction.EXECUTE);
            bank.loadCustomOnly(saved, level.registryAccess());
            h.assertTrue(bank.electrolyte(0).isEmpty() && bank.electrolyte(1).getFluidAmount() == 500, "Pair survives reload");
            var drops = Block.getDrops(state, level, pos, bank);
            h.assertTrue(drops.stream().mapToInt(ItemStack::getCount).sum() == 2, "Recover both batteries");
            double charge = bank.charge(1);
            var dryDrop = drops.get(0);
            var wetDrop = drops.get(1);
            h.assertTrue(dryDrop.is(block.asItem()) && wetDrop.is(block.asItem()), "Recovered batteries remain completed");
            level.removeBlock(pos, false);
            player.setItemInHand(hand, wetDrop);
            wetDrop.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(0, .5, 0), Direction.UP, pos.below(), false)));
            player.setItemInHand(hand, dryDrop);
            dryDrop.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(-.25, .5, .4), Direction.UP, pos.below(), false)));
            bank = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
            h.assertTrue(bank.cellCount() == 2 && bank.charge(0) == charge && bank.charge(1) == 0, "Charge follows the recovered battery");
            h.assertTrue(bank.electrolyte(0).getFluidAmount() == 500 && bank.electrolyte(1).isEmpty(), "Replacing in reverse order keeps each fill");
            var port = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pos, Direction.WEST);
            h.assertTrue(port != null && port.getTanks() == 2, "Shared pipe sees both cells");
            bank.electrolyte(0).drain(500, IFluidHandler.FluidAction.EXECUTE);
            for (int i = 0; i < 2; i++) {
                var feed = new FluidStack(net.createkombinat.registry.CEMetals.DILUTE_SULFURIC_ACID.get(), 500);
                h.assertTrue(port.fill(feed, IFluidHandler.FluidAction.EXECUTE) == 500, "Pipe can fill cell " + i);
            }
            h.assertTrue(bank.ready(0, time) && bank.ready(1, time), "Both cells can run");
            h.succeed();
        });
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void secondBatteryPlacementReversesOnlyItsOwnTerminals(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        h.setBlock(at.below(), Blocks.STONE);
        var pos = h.absolutePos(at);
        var level = h.getLevel();
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(Direction.SOUTH.toYRot());
        var hand = InteractionHand.MAIN_HAND;
        var firstItem = new ItemStack(block);
        player.setItemInHand(hand, firstItem);
        firstItem.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(0, .5, 0), Direction.UP, pos.below(), false)));
        var single = level.getBlockState(pos);
        h.assertTrue(firstItem.isEmpty() && single.is(block) && single.getValue(BatteryTerminalBlock.FACING) == Direction.NORTH, "Place the first north-facing cell");
        h.assertTrue(!single.getValue(BatteryTerminalBlock.SECOND_REVERSED), "Single and legacy states default to parallel");
        var first = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
        var sourceAt = new BlockPos(1, 2, 2);
        h.setBlock(sourceAt, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        block.ensureNodesExist(level, pos, single);
        var source = h.absolutePos(sourceAt);
        CEEBlocks.CREATIVE_BATTERY.get().ensureNodesExist(level, source, level.getBlockState(source));
        var wiring = InfrastructureSavedData.load(level);
        var copper = CEERegistries.WIRE_TYPE.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));

        var positive = new InWorldNode(0, pos);
        var negative = new InWorldNode(1, pos);
        var secondPositive = new InWorldNode(2, pos);
        var secondNegative = new InWorldNode(3, pos);
        wiring.connect(new InWorldNode(1, source), positive, copper);
        wiring.connect(new InWorldNode(0, source), negative, copper);
        h.assertTrue(wiring.isConnected(new InWorldNode(1, source), positive)
            && wiring.isConnected(new InWorldNode(0, source), negative), "Wire both posts before placing the second cell");
        var secondItem = new ItemStack(CEBattery.LEAD_ACID_TERMINAL.get());
        player.setItemInHand(hand, secondItem);
        secondItem.useOn(new UseOnContext(player, hand, new BlockHitResult(pos.below().getCenter().add(.25, .5, .4), Direction.UP, pos.below(), false)));

        var doubled = level.getBlockState(pos);
        h.assertTrue(secondItem.isEmpty() && doubled.getValue(BatteryTerminalBlock.DOUBLE)
            && doubled.getValue(BatteryTerminalBlock.SECOND_REVERSED), "Click the exposed support to place an opposite-polarity second cell");
        h.assertTrue(doubled.getValue(BatteryTerminalBlock.FACING) == Direction.NORTH && level.getBlockEntity(pos) == first, "First orientation and block entity survive");
        h.assertTrue(first.electrolyte(0).getFluidAmount() == 500 && first.electrolyte(1).getFluidAmount() == 500, "Each cell keeps its own electrolyte");

        var saved = NbtUtils.writeBlockState(doubled);
        var lookup = level.holderLookup(Registries.BLOCK);
        h.assertTrue(NbtUtils.readBlockState(lookup, saved) == doubled, "Reversed state survives saving and loading");
        saved.getCompound("Properties").remove("second_reversed");
        var legacy = NbtUtils.readBlockState(lookup, saved);
        h.assertTrue(legacy == doubled.setValue(BatteryTerminalBlock.SECOND_REVERSED, false), "Older double states keep their original polarity");

        var expected = new Vec3[] {new Vec3(4, 11, 4), new Vec3(12, 11, 4), new Vec3(12, 11, 12), new Vec3(4, 11, 12)};
        for (int i = 0; i < expected.length; i++) {
            var local = expected[i].scale(1 / 16d);
            h.assertTrue(block.getNodePosition(level, pos, doubled, i).distanceToSqr(local) < 1e-8, "Reversed terminal " + i + " is at its model post");
            h.assertTrue(block.getNodePositions(level, pos, doubled).get(i).distanceToSqr(local) < 1e-8, "Terminal map matches individual post " + i);
            var rotated = doubled.rotate(Rotation.CLOCKWISE_90);
            var rotatedLocal = new Vec3(1 - local.z, local.y, local.x);
            h.assertTrue(rotated.getValue(BatteryTerminalBlock.SECOND_REVERSED)
                && block.getNodePosition(level, pos, rotated, i).distanceToSqr(rotatedLocal) < 1e-8, "Rotation preserves individual polarity " + i);
        }
        h.assertTrue(wiring.isConnected(new InWorldNode(1, source), positive)
            && wiring.isConnected(new InWorldNode(0, source), negative), "Both existing wires remain attached to their original terminal IDs");

        var spool = new ItemStack(CEEItems.COPPER_WIRE_SPOOL.get(), 2);
        player.setItemInHand(hand, spool);
        for (var node : new InWorldNode[] {negative, secondPositive}) {
            spool.useOn(new UseOnContext(player, hand, new BlockHitResult(node.getPosition(level), Direction.UP, pos, false)));
        }
        h.assertTrue(wiring.isConnected(negative, secondPositive) && !wiring.isConnected(negative, secondNegative)
            && spool.getCount() == 1, "The wire spool attaches to the reversed positive post");
        var drops = Block.getDrops(doubled, level, pos, first);
        h.assertTrue(drops.stream().mapToInt(ItemStack::getCount).sum() == 2, "Reversed pair still drops two separate cells");
        level.removeBlock(pos, false);
        h.assertTrue(level.getBlockEntity(pos) == null, "Breaking the reversed pair removes its shared block entity");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void wireSpoolConnectsDifferentCellsOnTheSameBlock(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        h.setBlock(at, block.defaultBlockState().setValue(BatteryTerminalBlock.DOUBLE, true));
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        var state = level.getBlockState(pos);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var spool = new ItemStack(CEEItems.COPPER_WIRE_SPOOL.get(), 2);
        player.setItemInHand(hand, spool);
        var first = new InWorldNode(1, pos);
        var second = new InWorldNode(2, pos);
        var sameCell = new InWorldNode(0, pos);
        for (var node : new InWorldNode[] {first, sameCell, second}) {
            var hit = new BlockHitResult(node.getPosition(level), Direction.UP, pos, false);
            spool.useOn(new UseOnContext(player, hand, hit));
        }
        var infrastructure = InfrastructureSavedData.load(level);
        h.assertTrue(!infrastructure.isConnected(first, sameCell), "A cell cannot short its own posts");
        h.assertTrue(infrastructure.isConnected(first, second), "Normal spool clicks link the two cells");
        h.assertTrue(spool.getCount() == 1, "Exactly one wire was consumed");
        h.assertTrue(!block.canSelfConnect(level, pos, state.setValue(BatteryTerminalBlock.DOUBLE, false), 1, 2), "Single cell cannot self-connect");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void acidBucketFillsTwoCellsWithoutSpillingOrDuplicating(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        h.setBlock(at, block);
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.MAIN_HAND;
        var acid = new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 1000);
        var bucket = CEWorldFluids.bucket(acid);
        h.assertTrue(!bucket.isEmpty(), "Dilute sulfuric acid has a bucket");
        player.setItemInHand(hand, bucket);
        var hit = new BlockHitResult(pos.getCenter(), Direction.UP, pos, false);
        var bank = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
        level.getBlockState(pos).useItemOn(bucket, level, player, hand, hit);
        h.assertTrue(bank.electrolyte().isEmpty() && FluidUtil.getFluidContained(player.getItemInHand(hand)).orElseThrow().getAmount() == 1000,
            "A fixed-volume bucket cannot silently lose its remaining 500 mB");
        level.setBlock(pos, block.defaultBlockState().setValue(BatteryTerminalBlock.DOUBLE, true), Block.UPDATE_ALL);
        h.assertTrue(level.getBlockState(pos).useItemOn(bucket, level, player, hand, hit).consumesAction(), "Click injects acid through the block");
        h.assertTrue(bank.electrolyte(0).getFluidAmount() == 500 && bank.electrolyte(1).getFluidAmount() == 500,
            "One bucket fills exactly two cells");
        h.assertTrue(FluidUtil.getFluidContained(player.getItemInHand(hand)).orElse(FluidStack.EMPTY).isEmpty(), "The bucket is empty after injection");
        player.setItemInHand(hand, CEWorldFluids.bucket(acid));
        level.getBlockState(pos).useItemOn(player.getItemInHand(hand), level, player, hand, hit);
        h.assertTrue(FluidUtil.getFluidContained(player.getItemInHand(hand)).orElseThrow().getAmount() == 1000, "A full battery rejects another bucket");
        player.setItemInHand(hand, new ItemStack(Items.WATER_BUCKET));
        level.getBlockState(pos).useItemOn(player.getItemInHand(hand), level, player, hand, hit);
        h.assertTrue(player.getItemInHand(hand).is(Items.WATER_BUCKET), "Wrong fluid is not consumed");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void twoAcidBottlesFillOneBattery(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        h.setBlock(at, CEBattery.LEAD_ACID_TERMINAL.get());
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(pos.getCenter(), Direction.UP, pos, false);
        var bank = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
        for (int i = 1; i <= 2; i++) {
            var bottle = new net.createkombinat.item.FluidBottleHandler(new ItemStack(Items.GLASS_BOTTLE));
            bottle.fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 250), IFluidHandler.FluidAction.EXECUTE);
            player.setItemInHand(InteractionHand.MAIN_HAND, bottle.getContainer());
            level.getBlockState(pos).useItemOn(bottle.getContainer(), level, player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE) && bank.electrolyte().getFluidAmount() == 250 * i, "Each click transfers a bottle and returns the glass bottle");
        }
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void spoutFillsNewBatteryAndProtectsRecoveredCellData(GameTestHelper h) {
        var level = h.getLevel();
        var dry = new ItemStack(CEBattery.EMPTY_LEAD_ACID_BATTERY.get());
        var acid = new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 1000);
        h.assertTrue(FillingBySpout.getRequiredAmountForItem(level, dry, acid) == 500, "Create spout requests exactly 500 mB");
        var recovered = dry.copy();
        var data = new net.minecraft.nbt.CompoundTag();
        data.putDouble("Charge", 100);
        data.putInt("Casings", 1);
        BlockItem.setBlockEntityData(recovered, CEBattery.TERMINAL_ENTITY.get(), data);
        h.assertTrue(!FillingBySpout.canItemBeFilled(level, recovered), "A recipe must not erase recovered charge data");
        var result = FillingBySpout.fillItem(level, 500, dry, acid);
        h.assertTrue(dry.isEmpty() && acid.getAmount() == 500 && result.is(CEBattery.LEAD_ACID_TERMINAL.get().asItem()), "Spout consumes one item and 500 mB");
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, result);
        result.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(pos.below().getCenter().add(0, .5, 0), Direction.UP, pos.below(), false)));
        var bank = (BatteryTerminalBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(bank != null && bank.electrolyte().getFluidAmount() == 500 && bank.charge() == 0, "Spout-filled cell places with its electrolyte and zero charge");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void legacyChargeIsCappedWithoutCreatingEnergy(GameTestHelper h) {
        var pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, CEBattery.LEAD_ACID_TERMINAL.get().defaultBlockState().setValue(BatteryTerminalBlock.DOUBLE, true));
        var bank = (BatteryTerminalBlockEntity) h.getBlockEntity(pos);
        var legacy = new net.minecraft.nbt.CompoundTag();
        legacy.putInt("Casings", 24);
        legacy.putDouble("Charge", 1_200_000);
        bank.loadCell(0, legacy);
        legacy.putDouble("Charge", 28_300);
        bank.loadCell(1, legacy);
        h.assertTrue(bank.charge(0) == 800_000 && bank.emf(0) == 200, "Old larger bank retains at most the new capacity");
        h.assertTrue(bank.charge(1) == 28_300, "Absolute joules, not the old charge fraction, survive");
        bank.loadCell(0, new net.minecraft.nbt.CompoundTag());
        h.assertTrue(bank.charge(0) == 0 && bank.charge(1) == 28_300, "An empty cell loads without altering its neighbour");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void batteryGogglesShowOnlyEnergyAndCharge(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        h.setBlock(at, block.defaultBlockState());
        var bank = (BatteryTerminalBlockEntity) h.getBlockEntity(at);
        var acid = new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 500);
        long time = h.getLevel().getGameTime();

        h.assertTrue(bank.status().equals("electrolyte"), "Missing electrolyte");
        h.assertTrue(bank.capacityJoules() == 800_000 && bank.charge() == 0, "New lead-acid cell starts empty with 800 kJ capacity");
        assertBatteryGoggles(h, bank, null, 0);
        bank.electrolyte().fill(acid, IFluidHandler.FluidAction.EXECUTE);
        bank.supplied(0, false, time);
        h.assertTrue(bank.status().equals("unwired"), "Disconnected cell");
        assertBatteryGoggles(h, bank, null, 0);
        bank.supplied(230, true, time);
        h.assertTrue(bank.status().equals("charging") && bank.charge() > 0 && bank.charge() < bank.capacityJoules(), "Charging cell");
        assertBatteryGoggles(h, bank, null, bank.charge());

        var saved = bank.saveCell(0);
        saved.putDouble("Charge", bank.capacityJoules());
        bank.loadCell(0, saved);
        bank.supplied(230, true, time);
        bank.supplied(0, false, time + 1);
        h.assertTrue(bank.status().equals("full"), "Full-charge pause");
        assertBatteryGoggles(h, bank, null, 800_000);
        bank.supplied(0, false, time + 20);
        h.assertTrue(bank.status().equals("unwired"), "Disconnected after the pause");
        assertBatteryGoggles(h, bank, null, 800_000);
        bank.supplied(100, true, time + 20);
        h.assertTrue(bank.status().equals("discharging") && bank.charge() < bank.capacityJoules(), "Discharging cell");
        assertBatteryGoggles(h, bank, null, bank.charge());
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void batteryGogglesSelectTheViewedCell(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        var first = new net.minecraft.nbt.CompoundTag();
        first.putDouble("Charge", 200_000);
        var second = new net.minecraft.nbt.CompoundTag();
        second.putDouble("Charge", 600_000);
        for (Direction mount : Direction.values()) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (boolean reversed : new boolean[] {false, true}) {
                    var state = block.defaultBlockState().setValue(BatteryTerminalBlock.DOUBLE, true)
                        .setValue(BatteryTerminalBlock.MOUNT, mount).setValue(BatteryTerminalBlock.FACING, facing)
                        .setValue(BatteryTerminalBlock.SECOND_REVERSED, reversed);
                    h.setBlock(at, state);
                    var bank = (BatteryTerminalBlockEntity) h.getBlockEntity(at);
                    bank.loadCell(0, first);
                    bank.loadCell(1, second);
                    assertBatteryGoggles(h, bank, null, 200_000);
                    for (int node = 0; node < 4; node++) {
                        Vec3 location = Vec3.atLowerCornerOf(pos).add(block.getNodePosition(level, pos, state, node));
                        assertBatteryGoggles(h, bank, new BlockHitResult(location, mount, pos, false), node < 2 ? 200_000 : 600_000);
                    }
                }
            }
        }
        h.succeed();
    }

    private static void assertBatteryGoggles(GameTestHelper h, BatteryTerminalBlockEntity bank, BlockHitResult hit, double charge) {
        var expected = new BatteryTerminalBlockEntity.GoggleReading(charge, charge / 800_000 * 100);
        var reading = bank.goggleReading(hit);
        h.assertTrue(reading.equals(expected), "Expected battery goggle reading " + expected + ", got " + reading);
    }

    @GameTest(template = "test_empty", timeoutTicks = 160)
    public static void standaloneCellChargesAndDischargesInTheCircuit(GameTestHelper h) {
        exerciseCircuit(h, false);
    }

    @GameTest(template = "test_empty", timeoutTicks = 160)
    public static void independentCellsChargeAndDischargeInTheCircuit(GameTestHelper h) {
        exerciseCircuit(h, true);
    }

    private static void exerciseCircuit(GameTestHelper h, boolean paired) {
        var at = new BlockPos(2, 2, 2);
        var block = CEBattery.LEAD_ACID_TERMINAL.get();
        h.setBlock(at, block.defaultBlockState().setValue(BatteryTerminalBlock.DOUBLE, paired));
        var bank = (BatteryTerminalBlockEntity) h.getBlockEntity(at);
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        var sourceAt = new BlockPos(1, 2, 2);
        var secondAt = new BlockPos(3, 2, 2);
        h.setBlock(sourceAt, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        if (paired) h.setBlock(secondAt, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
        for (int i = 0; i < bank.cellCount(); i++) {
            bank.electrolyte(i).fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 500), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bank.capacityJoules(i) == 800_000 && bank.ohms(i) == 5 && bank.charge(i) == 0, "Each cell has fixed capacity and starts uncharged");
        }
        h.runAfterDelay(5, () -> {
            block.ensureNodesExist(level, pos, level.getBlockState(pos));
            connectCell(h, sourceAt, pos, 0, 230);
            if (paired) connectCell(h, secondAt, pos, 1, 250);
        });
        h.runAfterDelay(65, () -> {
            h.assertTrue(bank.charge(0) > 0 && bank.watts(0) < 0 && bank.status(0).equals("charging"), "Cell 1 actually charges through CEE");
            if (paired) h.assertTrue(bank.charge(1) > 0 && bank.watts(1) < 0 && bank.status(1).equals("charging"), "Cell 2 charges through its own wires");
            double firstCharge = bank.charge(0);
            double secondCharge = bank.charge(1);
            var source = DevicesSavedData.load(level).getDevice(h.absolutePos(sourceAt), CreativeBatteryDevice.class);
            source.voltage = 100;
            h.runAfterDelay(40, () -> {
                h.assertTrue(bank.charge(0) < firstCharge && bank.watts(0) > 0 && bank.status(0).equals("discharging"), "Cell 1 supplies the lower-voltage circuit");
                if (paired) h.assertTrue(bank.charge(1) > secondCharge && bank.watts(1) < 0, "Cell 2 continues charging independently");
                h.succeed();
            });
        });
    }

    private static void connectCell(GameTestHelper h, BlockPos relativeSource, BlockPos battery, int cell, double volts) {
        var level = h.getLevel();
        var source = h.absolutePos(relativeSource);
        CEEBlocks.CREATIVE_BATTERY.get().ensureNodesExist(level, source, level.getBlockState(source));
        var device = DevicesSavedData.load(level).getDevice(source, CreativeBatteryDevice.class);
        h.assertTrue(device != null, "The creative source is registered with CEE");
        device.voltage = volts;
        device.acFrequency = 0;
        var copper = CEERegistries.WIRE_TYPE.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
        var wiring = InfrastructureSavedData.load(level);
        // CEE creative battery node 1 is positive, while the lead-acid cell's even node is positive.
        wiring.connect(new InWorldNode(1, source), new InWorldNode(2 * cell, battery), copper);
        wiring.connect(new InWorldNode(0, source), new InWorldNode(2 * cell + 1, battery), copper);
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void aBankJoinsTheCircuitOnlyWithAFullElectrolyte(GameTestHelper h) {
        var terminal = new BlockPos(2, 2, 2);
        h.setBlock(terminal, CEBattery.LEAD_ACID_TERMINAL.get());
        h.runAfterDelay(60, () -> {
            var bank = (BatteryTerminalBlockEntity) h.getBlockEntity(terminal);
            h.assertTrue(bank.capacityJoules() == 800_000, "A standalone cell has 800 kJ capacity");
            h.assertTrue(!bank.ready(h.getLevel().getGameTime()), "An empty bank is not in the circuit");
            var acid = net.createkombinat.registry.CEMetals.DILUTE_SULFURIC_ACID.get();
            var execute = IFluidHandler.FluidAction.EXECUTE;
            var tank = bank.electrolyte();
            h.assertTrue(tank.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 500), execute) == 0, "Reject water even when empty");
            h.assertTrue(tank.fill(new FluidStack(acid, 499), execute) == 499 && !bank.ready(h.getLevel().getGameTime()), "499 mB cannot power the bank");
            h.assertTrue(tank.fill(new FluidStack(acid, 1000), execute) == 1 && tank.getCapacity() == 500, "Only 500 mB per bank");
            h.assertTrue(bank.ready(h.getLevel().getGameTime()), "A full bank is in the circuit");
            h.assertTrue(bank.emf() == 0 && bank.ohms() == 5, "An empty charge gives no voltage and the cell has 5 ohms internal resistance");
            var registries = h.getLevel().registryAccess();
            var saved = bank.saveCustomOnly(registries);
            tank.drain(500, execute);
            h.assertTrue(tank.isEmpty() && !bank.ready(h.getLevel().getGameTime()), "Draining disables the bank");
            bank.loadCustomOnly(saved, registries);
            h.assertTrue(tank.getFluidAmount() == 500 && bank.ready(h.getLevel().getGameTime()), "Full bank survives reload");
            tank.setCapacity(2000);
            tank.fill(new FluidStack(acid, 1500), execute);
            bank.loadCustomOnly(bank.saveCustomOnly(registries), registries);
            h.assertTrue(tank.drain(1500, execute).getAmount() == 1500 && tank.getCapacity() == 500, "Recover legacy surplus once");
            h.succeed();
        });
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void acidInAVesselBurnsUntilDeathAndMilkDoesNotCureIt(GameTestHelper h) {
        var mob = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(2.5, 2, 2.5));
        CorrosiveContact.soak(mob, new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000));
        h.assertTrue(!mob.hasEffect(CESafety.ACID_BURN), "Water does not burn");
        CorrosiveContact.soak(mob, new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 1000));
        var burn = mob.getEffect(CESafety.ACID_BURN);
        h.assertTrue(burn != null && burn.isInfiniteDuration(), "Acid gives an effect that never runs out");
        mob.removeEffectsCuredBy(EffectCures.MILK);
        h.assertTrue(mob.hasEffect(CESafety.ACID_BURN), "Milk does not cure it");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void leadDirectSmeltingRequiresCrushedLead(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        h.assertTrue(manager.byKey(CreateKombinat.location("pressure_reaction/galena_direct_smelting")).isPresent(), "Missing direct lead recipe");
        for (String path : java.util.List.of("pressure_reaction/lead_sinter_reduction", "mixing/cement_clinker",
                "mixing/cement_clinker_with_sludge", "crushing/ground_clinker"))
            h.assertTrue(manager.byKey(CreateKombinat.location(path)).isEmpty(), "Retired recipe " + path);
        var galena = CreateKombinat.location("raw_lead");
        h.assertTrue(manager.getRecipes().stream().noneMatch(holder -> holder.value() instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe cooking
            && cooking.getIngredients().stream().anyMatch(ingredient -> java.util.Arrays.stream(ingredient.getItems()).anyMatch(stack -> galena.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))))),
            "Galena has no furnace shortcut to lead");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void leadAlsoComesFromLeachingClarifyingAndElectrowinning(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (String id : new String[] {"pressure_reaction/lead_leaching", "clarifying/lead"})
            h.assertTrue(manager.byKey(net.minecraft.resources.ResourceLocation.parse(CreateKombinat.MOD_ID + ":" + id)).isPresent(), "Missing recipe " + id);
        var process = net.createkombinat.chemistry.ElectrolysisProcess.of(new FluidStack(net.createkombinat.registry.CEMetals.LEAD_CHLORIDE_SOLUTION.get(), 1000));
        h.assertTrue(process != null && process.metal() == net.createkombinat.registry.CEMetals.LEAD_NUGGET.get() && process.metalAmount() == 27
            && process.recovered() == net.createkombinat.registry.CEChlorAlkali.HYDROCHLORIC_ACID.get() && process.recoveredAmount() == 250,
            "The cell turns the lead solution into 27 nuggets and gives the hydrochloric acid back");
        h.assertTrue(net.createkombinat.registry.CEWetProcessing.slurry(net.createkombinat.registry.CEWetProcessing.SLURRIES.get("lead_leach_slurry").get()), "The lead slurry is a clarifier slurry");
        h.succeed();
    }
}
