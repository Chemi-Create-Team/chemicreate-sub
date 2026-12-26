package net.createkombinat.gametest;

import com.google.gson.JsonParser;
import java.util.HashMap;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ProcessPorts;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.chemistry.ChemicalReadout;
import net.createkombinat.chemistry.FluidChemicalRegistry;
import net.createkombinat.chemistry.FluidChemicalRegistry.ChemicalHazard;
import net.createkombinat.chemistry.FluidItemChemistry;
import net.createkombinat.event.ProcessPortInteraction;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEPetroFluids;
import net.createkombinat.registry.CEPortableTools;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChemicalUiGameTests {
    @GameTest(template = "test_fractionation")
    public static void everyRegisteredPlantFluidHasAChemicalLabel(GameTestHelper h) {
        for (var entry : BuiltInRegistries.FLUID.entrySet()) {
            var id = entry.getKey().location();
            if (id.getNamespace().equals(CreateKombinat.MOD_ID)) {
                var info = FluidChemicalRegistry.base(entry.getValue());
                h.assertTrue(info != null && !info.formula().isBlank() && !info.formula().matches(".*[A-Za-z)\\]][0-9].*"), "Chemical information is missing or not subscripted for " + id);
            }
        }
        for (var fuel : java.util.List.of(CEPetroFluids.CRUDE_OIL.get(), CEPetroFluids.DIESEL.get(), CEPetroFluids.GASOLINE.get()))
            h.assertTrue(FluidChemicalRegistry.base(fuel) != null, "Petrochemical fuels supplied by CDG have formulas");
        var acid = new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 1);
        var info = FluidChemicalRegistry.of(acid);
        h.assertTrue(info.formula().equals("H₂SO₄") && info.hazards().contains(ChemicalHazard.CORROSIVE), "Formula and in-game hazard are separate registered data");
        var bar = ChemicalReadout.heat(150, 773.15, 3000).getString();
        h.assertTrue(bar.contains("-123") && bar.contains("500") && bar.contains("2727") && bar.contains("…"), "The current temperature stays distinct from the valid range, and both are shown in degrees Celsius");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void registeredPlantFluidsAndTheirBucketsHaveMatchingStructureFormulas(GameTestHelper h) throws Exception {
        var models = new HashMap<ResourceLocation, String>();
        String file = "/data/" + CreateKombinat.MOD_ID + "/chemistry/molecule_structures.json";
        for (var text : net.createkombinat.ResourceStack.read(ChemicalUiGameTests.class, file)) {
            for (var element : JsonParser.parseString(text).getAsJsonArray()) {
                var row = element.getAsJsonArray();
                for (var id : row.get(1).getAsJsonArray()) {
                    models.put(ResourceLocation.parse(id.getAsString()), row.get(0).getAsString());
                }
            }
        }
        for (var entry : BuiltInRegistries.FLUID.entrySet()) {
            var id = entry.getKey().location();
            if (!id.getNamespace().equals(CreateKombinat.MOD_ID) || id.getPath().startsWith("flowing_")) continue;
            var fluid = new FluidStack(entry.getValue(), 1000);
            var info = FluidChemicalRegistry.base(fluid.getFluid());
            var canonical = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
            String formula = info.structureFormula();
            if (formula.isEmpty()) {
                h.assertTrue(!models.containsKey(canonical), "A variable composition has no single structure: " + id);
                continue;
            }
            h.assertTrue(formula.equals(models.get(canonical)), "Missing or mismatched structure after fluid unification: " + id);
            h.assertTrue(formula.equals(displayedFormula(FluidItemChemistry.formulaLines(fluid).getFirst()).getString()),
                "The fluid's tooltip and model use the same formula: " + id);
            var bucket = FluidUtil.getFilledBucket(fluid);
            if (bucket.isEmpty()) continue;
            h.assertTrue(formula.equals(displayedFormula(FluidItemChemistry.formulaLines(bucket).getFirst()).getString()),
                "The bucket and JEI fluid data use the same formula: " + id);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void fluidContainersExposeActualFormulasWithoutConsumingContents(GameTestHelper h) {
        h.assertTrue(FluidItemChemistry.formulaLines(Items.BUCKET.getDefaultInstance()).isEmpty()
            && displayedFormula(FluidItemChemistry.formulaLines(Items.WATER_BUCKET.getDefaultInstance()).getFirst()).getString().equals("H₂O")
            && displayedFormula(FluidItemChemistry.formulaLines(Items.LAVA_BUCKET.getDefaultInstance()).getFirst()).getContents()
                instanceof TranslatableContents unknown && unknown.getKey().endsWith(".variable_composition"),
            "An empty bucket has no formula, water has its formula, and lava has variable composition");
        var waterBottle = Items.POTION.getDefaultInstance();
        waterBottle.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
            new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.WATER));
        h.assertTrue(displayedFormula(FluidItemChemistry.formulaLines(waterBottle).getFirst()).getString().equals("H₂O")
            && displayedFormula(FluidItemChemistry.formulaLines(Items.HONEY_BOTTLE.getDefaultInstance()).getFirst()).getString().contains("C₆H₁₂O₆"),
            "Vanilla bottles also show their contents");
        h.succeed();
    }

    private static Component displayedFormula(Component line) {
        var arguments = ((TranslatableContents) line.getContents()).getArgs();
        return (Component) arguments[arguments.length - 1];
    }

    @GameTest(template = "test_fractionation")
    public static void aqueousSolutesAndDieselGeneratorCompositionUseFluidDefinitions(GameTestHelper h) {
        var brine = new FluidStack(CEChlorAlkali.BRINE.get(), 1000);
        var brineBucket = net.neoforged.neoforge.fluids.FluidUtil.getFilledBucket(brine);
        h.assertTrue(displayedFormula(FluidItemChemistry.formulaLines(brine).getFirst()).getString().equals("NaCl")
            && displayedFormula(FluidItemChemistry.formulaLines(brineBucket).getFirst()).getString().equals("NaCl"),
            "Both fluid ingredients and buckets identify the solute in brine");
        var liquor = new FluidStack(CEProcessFluids.AMMONIUM_CHLORIDE_LIQUOR.get(), 1000);
        h.assertTrue(displayedFormula(FluidItemChemistry.formulaLines(liquor).getFirst()).getString().equals("NH₄Cl")
            && FluidChemicalRegistry.base(liquor.getFluid()).formula().contains("H₂O"), "The full composition still includes the solvent");
        var biodiesel = BuiltInRegistries.FLUID.get(net.minecraft.resources.ResourceLocation.parse("createdieselgenerators:biodiesel"));
        var info = FluidChemicalRegistry.base(biodiesel);
        h.assertTrue(info != null && info.mixture() && info.formula().contains("RCOOCH₂CH₃")
            && info.compositionKey().equals("biodiesel"), "Diesel Generators biodiesel uses the fatty acid ethyl ester family in its ethanol recipe");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void manualInteractionLeavesDrainContentsIntact(GameTestHelper h) {
        var relative = new BlockPos(5, 4, 5);
        var pos = h.absolutePos(relative);
        h.setBlock(relative, CETransport.COVERED_STIRRED_TANK.get());
        var vessel = (StirredTankBlockEntity) h.getBlockEntity(relative);
        vessel.getTankInventory().setFluid(new FluidStack(Fluids.WATER, 700));
        h.assertTrue(ProcessPorts.at(vessel, Direction.DOWN) == ProcessPorts.Kind.DRAIN, "The down-facing physical port is identified as a drain");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, -.5, 0), Direction.DOWN, pos, false);
        var blocked = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        h.setBlock(relative.below(), Blocks.STONE);
        ProcessPortInteraction.use(blocked);
        h.assertTrue(!blocked.isCanceled() && vessel.getTankInventory().getFluidAmount() == 700, "A covered drain is never purged");
        h.setBlock(relative.below(), Blocks.AIR);
        var exposed = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        ProcessPortInteraction.use(exposed);
        h.assertTrue(!exposed.isCanceled() && vessel.getTankInventory().getFluidAmount() == 700, "An exposed drain keeps its liquid");
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, com.simibubi.create.AllItems.WRENCH.asStack());
        var wrench = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        ProcessPortInteraction.use(wrench);
        h.assertTrue(!wrench.isCanceled() && vessel.getTankInventory().getFluidAmount() == 700, "Wrench does not purge liquid");
        h.succeed();
    }
}
