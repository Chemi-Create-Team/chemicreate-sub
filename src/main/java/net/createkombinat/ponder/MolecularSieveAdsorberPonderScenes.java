package net.createkombinat.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.MolecularSieveAdsorberBlock;
import net.createkombinat.block.MolecularSieveAdsorberPartBlock;
import net.createkombinat.registry.CEAirSeparation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Two beds around a valve skid: wet air in at the top front, dry air out at the bottom front, regeneration gas in at the back, vent at the top. */
public final class MolecularSieveAdsorberPonderScenes {
    private static final String LANG = "ponder.create_kombinat.molecular_sieve_adsorber.";
    private MolecularSieveAdsorberPonderScenes() { }

    public static void adsorber(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("molecular_sieve_adsorber", PonderText.title(LANG + "title", "Molecular Sieve Adsorber"));
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        Direction facing = Direction.NORTH;
        BlockPos centre = util.grid().at(3, 3, 3), burner = centre.below(2);
        BlockPos top = centre.above(), bottom = centre.below(), bedA = MolecularSieveAdsorberBlock.cell(centre, facing, -1, 0), bedB = MolecularSieveAdsorberBlock.cell(centre, facing, 1, 0);
        scene.world().showSection(util.select().fromTo(bedA.below(2), bedA.above()), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(bedB.below(2), bedB.above()), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(burner, top), Direction.DOWN);
        scene.idle(10);
        text(scene, centre, 100, "beds");
        scene.overlay().showOutline(PonderPalette.GREEN, "wet", util.select().position(top), 90);
        text(scene, top, 110, "wet_in");
        scene.overlay().showOutline(PonderPalette.OUTPUT, "dry", util.select().position(bottom), 90);
        text(scene, bottom, 110, "dry_out");
        scene.overlay().showOutline(PonderPalette.BLUE, "bed_a", util.select().fromTo(bedA.below(), bedA.above()), 90);
        text(scene, bedA.above(), 100, "adsorb");
        scene.overlay().showOutline(PonderPalette.RED, "bed_b", util.select().fromTo(bedB.below(), bedB.above()), 90);
        scene.world().showSection(util.select().position(burner), Direction.UP);
        text(scene, burner, 110, "regenerate");
        scene.overlay().showOutline(PonderPalette.RED, "regen_in", util.select().position(centre), 90);
        text(scene, centre.relative(facing.getOpposite()), 110, "regen_in");
        scene.overlay().showOutline(PonderPalette.OUTPUT, "vent", util.select().position(top), 90);
        text(scene, top.above(), 100, "vent");
        scene.overlay().showOutline(PonderPalette.BLUE, "cool_a", util.select().fromTo(bedB.below(), bedB.above()), 90);
        text(scene, bedB.above(), 100, "swap");
        scene.overlay().showOutline(PonderPalette.RED, "breakthrough", util.select().fromTo(bedA.below(), bedA.above()), 90);
        text(scene, bedA.below(), 110, "breakthrough");
        scene.overlay().showControls(util.vector().topOf(centre), Pointing.DOWN, 80).withItem(AllBlocks.BLAZE_BURNER.asStack());
        scene.idle(80);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    private static void text(CreateSceneBuilder scene, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, Vec3.atCenterOf(target), LANG + key, ticks);
    }
}
