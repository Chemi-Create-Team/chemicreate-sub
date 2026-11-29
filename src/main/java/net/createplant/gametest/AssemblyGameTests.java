package net.createplant.gametest;

import net.createplant.thermal.FluidForm;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import java.util.LinkedHashMap;
import net.createplant.CreatePlant;
import net.createplant.assembly.AssemblyPlan;
import net.createplant.block.FacilityConstructorBlock;
import net.createplant.block.entity.FacilityConstructorBlockEntity;
import net.createplant.inventory.FacilityConstructorMenu;
import net.createplant.registry.CEAssembly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public class AssemblyGameTests {
    public static FacilityConstructorBlockEntity constructor(GameTestHelper h, AssemblyPlan.Kind kind, BlockPos at, Direction facing) {
        h.setBlock(at, CEAssembly.CONSTRUCTOR.get().defaultBlockState().setValue(FacilityConstructorBlock.FACING, facing));
        var be = (FacilityConstructorBlockEntity) h.getBlockEntity(at);
        h.assertTrue(be.configure(kind.ordinal(), 0), "Facility selection is accepted while stopped");
        return be;
    }

    public static void build(GameTestHelper h, FacilityConstructorBlockEntity be) {
        for (var target : be.plan()) {
            h.getLevel().setBlock(target.pos(), target.state(), Block.UPDATE_CLIENTS);
            if (target.blockEntityData() != null)
                h.getLevel().getBlockEntity(target.pos()).loadWithComponents(target.blockEntityData().copy(), h.getLevel().registryAccess());
        }
    }

    @GameTest(template = "test_fusion", timeoutTicks = 100)
    public static void internalBlueprintCannotBeTakenAndSuppliesUseStandardSlots(GameTestHelper h) {
        var be = constructor(h, AssemblyPlan.available(AssemblyPlan.Kind.FUSION) ? AssemblyPlan.Kind.FUSION : AssemblyPlan.Kind.CLARIFIER, new BlockPos(5, 2, 5), Direction.SOUTH);
        be.tick();
        h.assertTrue(be.inventory.getStackInSlot(0).has(AllDataComponents.SCHEMATIC_ANCHOR), "Internal plan is anchored");
        h.assertTrue(be.state == SchematicannonBlockEntity.State.STOPPED && be.canConfigure() && be.flyingBlocks.isEmpty(), "An unfuelled constructor stays configurable and does not start itself");
        h.assertTrue(be.supplies().getSlots() == 3, "Only checklist input/output and fuel are exposed");
        h.assertTrue(be.supplies().insertItem(2, new ItemStack(Items.GUNPOWDER, 4), false).isEmpty(), "Standard item handler accepts gunpowder");
        be.tick();
        h.assertTrue(be.state == SchematicannonBlockEntity.State.STOPPED && be.inventory.getStackInSlot(4).getCount() == 4, "Viewing a plan does not consume fuel or begin construction");
        h.assertTrue(!be.supplies().insertItem(0, be.inventory.getStackInSlot(0).copy(), false).isEmpty(), "Blueprint cannot enter public slots");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(be.getBlockPos().getCenter());
        var menu = new FacilityConstructorMenu(1, player.getInventory(), be);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty() && menu.quickMoveStack(player, 0).isEmpty(), "Hidden blueprint cannot be picked up or shift-clicked");
        h.assertTrue(menu.clickMenuButton(player, 4) && be.kind() == AssemblyPlan.Kind.CASING_TANK, "Menu changes facility on the server");
        h.assertTrue(!menu.clickMenuButton(player, 99), "Unknown menu buttons do nothing");
        h.succeed();
    }

    @GameTest(template = "test_fusion", timeoutTicks = 100)
    public static void stoppedConstructorPrintsChecklistsTurnsAndHasAValidPonder(GameTestHelper h) throws Exception {
        var be = constructor(h, AssemblyPlan.available(AssemblyPlan.Kind.FUSION) ? AssemblyPlan.Kind.FUSION : AssemblyPlan.Kind.CLARIFIER, new BlockPos(5, 2, 5), Direction.SOUTH);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(be.getBlockPos().getCenter());
        var hit = new net.minecraft.world.phys.BlockHitResult(be.getBlockPos().getCenter(), Direction.UP, be.getBlockPos(), false);
        var context = new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        CEAssembly.CONSTRUCTOR.get().onWrenched(be.getBlockState(), context);
        h.assertTrue(be.facing() == Direction.WEST, "Wrench turns the plan by exactly 90 degrees");
        be.inventory.setStackInSlot(2, new ItemStack(Items.BOOK));
        for (int i = 0; i < 25; i++) be.tick();
        h.assertTrue(be.state == SchematicannonBlockEntity.State.STOPPED && be.inventory.getStackInSlot(2).isEmpty()
            && be.inventory.getStackInSlot(3).is(Items.WRITTEN_BOOK), "Checklist printing works while stopped without starting construction");
        h.assertTrue(be.supplies().extractItem(1, 1, false).is(Items.WRITTEN_BOOK), "Printed material lists can leave through the standard item handler");
        try (var stream = net.createplant.ResourceStack.open(AssemblyGameTests.class, "/assets/create_refinery_n_reactors/ponder/plant/facility_constructor.nbt")) {
            h.assertTrue(stream != null || !AssemblyPlan.available(AssemblyPlan.Kind.RBMK), "Facility Ponder ships its structure");
            if (stream != null) PlantTutorialGameTests.validateStructure(h, stream);
        }
        h.succeed();
    }

    public static void print(GameTestHelper h, FacilityConstructorBlockEntity be) {
        h.assertTrue(be.plan().stream().allMatch(t -> h.getLevel().isEmptyBlock(t.pos())), "The complete cannon fixture starts in clear space above the other parallel test structures");
        BlockPos chestPos = be.getBlockPos().west();
        h.getLevel().setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) h.getLevel().getBlockEntity(chestPos);
        BlockPos extraPos = be.getBlockPos().north();
        h.getLevel().setBlockAndUpdate(extraPos, Blocks.CHEST.defaultBlockState());
        var extra = (ChestBlockEntity) h.getLevel().getBlockEntity(extraPos);
        var required = new LinkedHashMap<Item, Integer>();
        for (var target : be.plan()) {
            h.getLevel().getChunkAt(target.pos());
            if (!target.state().isAir()) required.merge(target.state().getBlock().asItem(), 1, Integer::sum);
        }
        int slot = 0;
        for (var entry : required.entrySet()) {
            int remaining = entry.getValue();
            while (remaining > 0) {
                h.assertTrue(slot < chest.getContainerSize() + extra.getContainerSize(), "Fixture chests hold finite building materials");
                int count = Math.min(remaining, entry.getKey().getDefaultMaxStackSize());
                if (slot < chest.getContainerSize()) chest.setItem(slot, new ItemStack(entry.getKey(), count));
                else extra.setItem(slot - chest.getContainerSize(), new ItemStack(entry.getKey(), count));
                slot++;remaining -= count;
            }
        }
        be.inventory.setStackInSlot(4, new ItemStack(Items.GUNPOWDER, 64));
        be.findInventories();
        be.state = SchematicannonBlockEntity.State.RUNNING;
        // Advance the actual cannon ticks synchronously, including flying blocks, without changing global server configuration.
        int ticks = 0;
        while (ticks++ < 30_000 && (!be.statusMsg.equals("finished") || !be.flyingBlocks.isEmpty())) be.tick();
        h.assertTrue(be.statusMsg.equals("finished") && be.flyingBlocks.isEmpty(), "Cannon finishes the complete plan: " + be.statusMsg + " after " + ticks + " ticks");
        h.assertTrue(be.inventory.getStackInSlot(1).isEmpty(), "No free empty schematic is produced");
        h.assertTrue(be.inventory.getStackInSlot(4).getCount() < 64, "Construction consumes real gunpowder");
        for (int i = 0; i < chest.getContainerSize(); i++) h.assertTrue(chest.getItem(i).isEmpty(), "Exactly the supplied building materials were consumed");
        for (int i = 0; i < extra.getContainerSize(); i++) h.assertTrue(extra.getItem(i).isEmpty(), "The extra chest supplied the remaining building materials");
    }
}
