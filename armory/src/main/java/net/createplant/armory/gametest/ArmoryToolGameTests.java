package net.createplant.armory.gametest;

import com.simibubi.create.content.fluids.spout.FillingBySpout;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import java.util.List;
import net.createplant.CreatePlant;
import net.createplant.armory.registry.CEArmory;
import net.createplant.chemistry.FluidItemChemistry;
import net.createplant.item.PortableToolFluidHandler;
import net.createplant.item.SprayToolItem;
import net.createplant.mixture.MixtureHelper;
import net.createplant.registry.CEChlorAlkali;
import net.createplant.registry.CEItems;
import net.createplant.registry.CEMixtures;
import net.createplant.registry.CEProcessFluids;
import net.createplant.registry.CESafety;
import net.createplant.registry.CESharedChemicals;
import net.createplant.safety.SprayEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.createplant.gametest.DownstreamMaterialsGameTests.basin;
import static net.createplant.gametest.DownstreamMaterialsGameTests.fill;
import static net.createplant.gametest.DownstreamMaterialsGameTests.insert;
import static net.createplant.gametest.DownstreamMaterialsGameTests.recipe;
import static net.createplant.gametest.DownstreamMaterialsGameTests.stack;
import static net.createplant.gametest.DownstreamMaterialsGameTests.take;
import static net.createplant.gametest.DownstreamMaterialsGameTests.tick;
import static net.createplant.gametest.DownstreamMaterialsGameTests.vessel;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public final class ArmoryToolGameTests {
    /** One spray from three blocks away, straight along +Z at the target's chest. */
    private static LivingEntity sprayAt(GameTestHelper h, SprayToolItem tool, FluidStack fluid, boolean burning) {
        var target = h.spawn(EntityType.IRON_GOLEM, new BlockPos(2, 2, 5));
        target.setNoAi(true);
        if (burning) target.igniteForSeconds(10);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 eye = h.absoluteVec(new Vec3(2.5, 3.2, 2.5));
        player.moveTo(eye.x, eye.y - player.getEyeHeight(), eye.z, 0, 15);
        SprayEffects.spray(h.getLevel(), player, new ItemStack(tool), fluid, tool);
        return target;
    }

    @GameTest(template = "test_reactor")
    public static void theFlameBurnsAndHitsForDoubleDamage(GameTestHelper h) {
        var target = sprayAt(h, CEArmory.FLAMETHROWER.get(), new FluidStack(Fluids.WATER, 20), false);
        h.assertTrue(target.isOnFire() && target.getMaxHealth() - target.getHealth() == 4, "The flame sets the target alight and deals 4: " + (target.getMaxHealth() - target.getHealth()));
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void acidHitsHardAndLeavesABurn(GameTestHelper h) {
        var target = sprayAt(h, CEArmory.CHEMICAL_SPRAYER.get(), new FluidStack(CEChlorAlkali.HYDROCHLORIC_ACID.get(), 20), false);
        h.assertTrue(target.getMaxHealth() - target.getHealth() == 8 && target.hasEffect(CESafety.ACID_BURN), "A direct hit of acid deals 8 and leaves a burn: " + (target.getMaxHealth() - target.getHealth()));
        float hit = target.getHealth();
        h.runAfterDelay(45, () -> {
            h.assertTrue(target.getHealth() < hit, "The burn keeps hurting after the spray");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void sprayerShowsActualMixtureConstituents(GameTestHelper h) {
        var sprayer = CEArmory.CHEMICAL_SPRAYER.toStack();
        var methanol = new FluidStack(CEProcessFluids.METHANOL.get(), 250);
        var mixture = MixtureHelper.merge(new FluidStack(Fluids.WATER, 750), methanol, false);
        var handler = sprayer.getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(handler.fill(mixture, EXECUTE) == 1000, "The sprayer holds both liquids");
        var before = handler.getFluidInTank(0);
        var contents = FluidItemChemistry.contents(sprayer);
        var lines = FluidItemChemistry.formulaLines(sprayer);
        var stored = FluidItemChemistry.storedFluids(sprayer);
        h.assertTrue(stored.size() == 1 && MixtureHelper.isMixture(stored.getFirst()), "The structure preview receives the original mixture");
        h.assertTrue(contents.size() == 2 && contents.getFirst().getAmount() == 750 && lines.size() == 2
            && displayedFormula(lines.getFirst()).getString().equals("H₂O") && displayedFormula(lines.getLast()).getString().equals("CH₃OH"),
            "The portable container shows every actual mixture constituent by amount");
        h.assertTrue(FluidStack.matches(handler.getFluidInTank(0), before), "Reading the tooltip preserves the stored mixture");
        h.succeed();
    }

    private static Component displayedFormula(Component line) {
        var arguments = ((TranslatableContents) line.getContents()).getArgs();
        return (Component) arguments[arguments.length - 1];
    }

    @GameTest(template = "test_fractionation")
    public static void sprayFiltersRejectInvalidJeiSamples(GameTestHelper h) {
        var sample = new FluidStack(CEMixtures.CHEMICAL_MIXTURE.get(), 1000);
        for (var tool : List.of(CEArmory.CHEMICAL_SPRAYER.get(), CEArmory.FLAMETHROWER.get()))
            h.assertTrue(!tool.accepts(sample), "Spray filters reject invalid JEI samples");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void phosphateBlendFillsAndTreatsCropsThroughTheNativeSpout(GameTestHelper h) {
        var basin = basin(h, new BlockPos(9, 3, 4));
        insert(h, basin.getInputInventory(), CEItems.PHOSPHATE_FERTILIZER.toStack());
        insert(h, basin.getInputInventory(), CESharedChemicals.BORAX.toStack());
        fill(h, basin.inputTank.getCapability(), stack(Fluids.WATER, 250));
        h.assertTrue(BasinRecipe.apply(basin, recipe(h, "mixing/phosphate_compound")), "The basin produces phosphate compound");
        var compound = take(h, basin.getOutputInventory(), CEItems.PHOSPHATE_COMPOUND.get(), 3);

        var vessel = vessel(h, new BlockPos(4, 3, 4));
        insert(h, vessel.itemPort(), compound.copyWithCount(1));
        insert(h, vessel.itemPort(), CEItems.UREA.toStack());
        insert(h, vessel.itemPort(), CEItems.POTASH.toStack());
        var port = vessel.port(Direction.NORTH);
        fill(h, port, stack(net.createplant.thermal.FluidForm.LIQUID_AMMONIA, 100));
        fill(h, port, stack(Fluids.WATER, 400));
        tick(vessel);
        var fertilizer = take(h, port, CEProcessFluids.LIQUID_FERTILIZER.get(), 500);
        var empty = CEArmory.CHEMICAL_SPRAYER.toStack();
        h.assertTrue(FillingBySpout.canItemBeFilled(h.getLevel(), empty), "Create's spout recognizes its fill capability");
        int needed = FillingBySpout.getRequiredAmountForItem(h.getLevel(), empty, fertilizer);
        h.assertTrue(needed == 500, "The spout can transfer the available partial fill, got " + needed);
        var filled = FillingBySpout.fillItem(h.getLevel(), needed, empty, fertilizer);
        h.assertTrue(PortableToolFluidHandler.contents(filled).getAmount() == 500, "Native filling retained the full batch");

        var center = new BlockPos(12, 3, 12);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                var pos = center.offset(x, 0, z);
                h.setBlock(pos.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                h.setBlock(pos, Blocks.WHEAT);
            }
        }
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, filled);
        var eye = Vec3.atCenterOf(h.absolutePos(center.north(4))).add(0, .6, 0);
        var target = Vec3.atBottomCenterOf(h.absolutePos(center)).add(0, .1, 0);
        var delta = target.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float) Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance()));
        player.moveTo(eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        var tool = (SprayToolItem) filled.getItem();
        tool.use(h.getLevel(), player, InteractionHand.MAIN_HAND);

        int duration = tool.getUseDuration(filled, player);
        h.setBlock(center.north(2), Blocks.STONE);
        h.setBlock(center.north(2).above(), Blocks.STONE);
        tool.onUseTick(h.getLevel(), player, filled, duration);
        h.assertTrue(PortableToolFluidHandler.contents(filled).getAmount() == 500, "A blocked spray charges nothing");
        h.setBlock(center.north(2), Blocks.AIR);
        h.setBlock(center.north(2).above(), Blocks.AIR);
        tool.onUseTick(h.getLevel(), player, filled, duration);
        h.assertTrue(PortableToolFluidHandler.contents(filled).getAmount() == 400,
            "A successful area application costs 100 mB");
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                h.assertTrue(h.getBlockState(center.offset(x, 0, z)).getValue(CropBlock.AGE) == 1, "All nine crops grow");
        tool.onUseTick(h.getLevel(), player, filled, duration);
        h.assertTrue(PortableToolFluidHandler.contents(filled).getAmount() == 400, "Retreating the same plot charges nothing");
        h.succeed();
    }
}
