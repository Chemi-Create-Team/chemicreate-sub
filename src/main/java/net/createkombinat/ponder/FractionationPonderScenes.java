package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createkombinat.block.FractionatingColumnBlock;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

public final class FractionationPonderScenes {
    private static final BlockPos OWNER=new BlockPos(8,1,13);
    private FractionationPonderScenes() { }
    public static void column(SceneBuilder builder,SceneBuildingUtil util) {
        String recipe="distill_crude";int height=DistillationProfile.requiredHeight(recipe);
        var scene=begin(builder,"fractionating_column",height);
        PonderText.build(scene,util,8,1,13,8,height,13,Direction.DOWN);
        text(scene,util,OWNER,"fractionating_column.base");
        text(scene,util,OWNER.above(height/2),"fractionating_column.build");
        input(scene,util,height);text(scene,util,OWNER.east().above(2),"fractionating_column.feed");
        preview(scene,height,recipe,false);
        outputs(scene,util,recipe,height,1,2);
        text(scene,util,OWNER.above(height-2),"fractionating_column.light");
        outputs(scene,util,recipe,height,3,4);
        text(scene,util,OWNER.above(height/2),"fractionating_column.middle");
        outputs(scene,util,recipe,height,5,5);preview(scene,height,recipe,true);
        text(scene,util,OWNER,"fractionating_column.heavy");
        text(scene,util,OWNER,"fractionating_column.empty");
        goggles(scene,util,OWNER.above(height/2));text(scene,util,OWNER.above(height/2),"fractionating_column.observe");scene.idle(16);scene.markAsFinished();
    }
    public static void binary(SceneBuilder builder,SceneBuildingUtil util) {
        String recipe="separate_nitric_oxide";int height=DistillationProfile.requiredHeight(recipe);
        var scene=begin(builder,"fractionating_column_binary",height);
        PonderText.build(scene,util,8,1,13,8,height,13,Direction.DOWN);
        text(scene,util,OWNER,"fractionating_column_binary.build");
        input(scene,util,height);text(scene,util,OWNER.east().above(),"fractionating_column_binary.feed");
        preview(scene,height,recipe,false);outputs(scene,util,recipe,height,1,2);
        preview(scene,height,recipe,true);
        text(scene,util,OWNER.above(height-2),"fractionating_column_binary.outputs");
        text(scene,util,OWNER,"fractionating_column.empty");scene.idle(16);scene.markAsFinished();
    }

    /** A gas mixture split into its gases: the washed syngas, 40 % carbon monoxide and 60 % hydrogen, into one cut for each. */
    public static void mixture(SceneBuilder builder, SceneBuildingUtil util) {
        String recipe = "mixture:create_kombinat:carbon_monoxide*400,create_kombinat:hydrogen_gas*600";
        int height = DistillationProfile.requiredHeight(recipe);
        var scene = begin(builder, "fractionating_column_mixture", height);
        PonderText.build(scene, util, 8, 1, 13, 8, height, 13, Direction.DOWN);
        text(scene, util, OWNER, "fractionating_column_mixture.build");
        input(scene, util, height);
        text(scene, util, OWNER.east().above(), "fractionating_column_mixture.feed");
        preview(scene, height, recipe, false);
        outputs(scene, util, recipe, height, 1, DistillationProfile.fraction(recipe).outputs().size());
        preview(scene, height, recipe, true);
        text(scene, util, OWNER.above(height - 2), "fractionating_column_mixture.outputs");
        text(scene, util, OWNER, "fractionating_column.empty");
        scene.idle(16);scene.markAsFinished();
    }

    public static void synthetic(SceneBuilder builder, SceneBuildingUtil util) {
        String recipe = "distill_synthetic_crude";
        int height = DistillationProfile.requiredHeight(recipe);
        var scene = begin(builder, "synthetic_fractionation", height);
        PonderText.build(scene, util, 8, 1, 13, 8, height, 13, Direction.DOWN);
        input(scene, util, height);
        text(scene, util, OWNER.east().above(2), "synthetic_fractionation.feed");
        preview(scene, height, recipe, false);
        outputs(scene, util, recipe, height, 1, DistillationProfile.fraction(recipe).outputs().size());
        preview(scene, height, recipe, true);
        text(scene, util, OWNER.above(height - 2), "synthetic_fractionation.products");
        text(scene, util, OWNER, "synthetic_fractionation.uses");
        scene.idle(16);scene.markAsFinished();
    }
    public static void air(SceneBuilder builder,SceneBuildingUtil util) {
        int height=DistillationProfile.AIR_HEIGHT;
        var scene=begin(builder,"fractionating_column_air",height);
        PonderText.build(scene,util,8,1,13,8,height,13,Direction.DOWN);
        text(scene,util,OWNER.above(7),"fractionating_column_air.build");
        input(scene,util,height);text(scene,util,OWNER.east().above(2),"fractionating_column_air.feed");
        preview(scene,height,"air",false);
        for(int slot=3;slot>=1;slot--)for(int y=0;y<height;y++)if(DistillationProfile.outlet(y,height)==slot)output(scene,util,y,3-slot);
        preview(scene,height,"air",true);text(scene,util,OWNER.above(9),"fractionating_column_air.outputs");
        text(scene,util,OWNER.above(13),"fractionating_column.air_ports");
        goggles(scene,util,OWNER.above(7));text(scene,util,OWNER,"fractionating_column.empty");scene.idle(16);scene.markAsFinished();
    }
    /** Ponder's default camera (yaw 145) sees the north and west faces; yaw 55 looks from the north-east so the north face (outlets) and east face (feed) both face the viewer. */
    static void faceNorthEast(CreateSceneBuilder scene) { scene.addInstruction(s->s.getTransform().yRotation.startWithValue(55)); }
    private static CreateSceneBuilder begin(SceneBuilder builder,String id,int height) {
        var scene=new CreateSceneBuilder(builder);scene.title(id,PonderText.title("ponder.create_kombinat."+id+".title",id));
        // The furthest collector is four blocks north, plus two per additional cut.
        int cuts = switch (id) {
            case "fractionating_column_binary", "fractionating_column_mixture" -> 2;
            case "fractionating_column_air" -> 3;
            default -> 5;
        };
        int width = 3 + 2 * cuts;
        scene.configureBasePlate(10 - width / 2, 14 - width, width);
        scene.scaleSceneView(height > 10 ? .33f : .5f);
        scene.setSceneOffsetY(height > 10 ? -5 : -2);
        scene.showBasePlate();
        faceNorthEast(scene);
        return scene;
    }
    private static void input(CreateSceneBuilder scene,SceneBuildingUtil util,int height) {
        int y=1+DistillationProfile.feedLayer(height);
        PonderText.build(scene,util,9,y-1,13,12,y,13,Direction.WEST);
        scene.world().setKineticSpeed(util.select().fromTo(9,y-1,13,12,y,13),64);
        PonderText.arrow(scene, util.vector().centerOf(12, y, 13), util.vector().centerOf(8, y, 13), net.createmod.ponder.api.PonderPalette.INPUT);
    }
    private static void output(CreateSceneBuilder scene,SceneBuildingUtil util,int layer,int index) {
        int y=layer+1;
        PonderText.build(scene,util,8,y,9-2*index,9,y,12,Direction.SOUTH);
        scene.world().setKineticSpeed(util.select().fromTo(8,y,9-2*index,9,y,12),64);
        PonderText.arrow(scene, util.vector().centerOf(8, y, 13), util.vector().centerOf(8, y, 10-2*index), net.createmod.ponder.api.PonderPalette.OUTPUT);
    }
    /** The outlets of cuts {@code from..to} (1-based, top to bottom for a fraction) at their real layers; the pump rows keep one place per slot. */
    private static void outputs(CreateSceneBuilder scene,SceneBuildingUtil util,String recipe,int height,int from,int to) {
        int cuts=DistillationProfile.fraction(recipe).outputs().size();
        for(int slot=from;slot<=to;slot++)output(scene,util,DistillationProfile.fractionLayer(slot,height,cuts),slot-1);
    }
    private static void preview(CreateSceneBuilder scene,int height,String recipe,boolean stocked) {
        var fraction=DistillationProfile.fraction(recipe);int cuts=fraction==null ? 0 : fraction.outputs().size();
        for(int y=0;y<height;y++) {
            int slot=fraction==null ? DistillationProfile.outlet(y,height) : DistillationProfile.fractionSlot(y,height,cuts);
            scene.world().modifyBlock(OWNER.above(y),state->state.setValue(FractionatingColumnBlock.CUT,slot),false);
        }
        scene.world().modifyBlockEntity(OWNER,FractionatingColumnBlockEntity.class,be->{
            var lookup=be.getLevel().registryAccess();var tag=be.writeClient(new CompoundTag(),lookup);
            tag.putString("ActiveRecipe",recipe);tag.putBoolean("Valid",true);tag.putInt("Width",1);tag.putInt("Height",height);tag.putInt("Capacity",height*4000);
            int[] stocks=new int[6];
            if(stocked) {
                if(fraction==null){stocks[1]=840;stocks[2]=40;stocks[3]=3120;}
                else for(int i=0;i<cuts;i++)stocks[i+1]=4*fraction.outputs().get(i).getAmount();
            }
            tag.putIntArray("Stocks",stocks);tag.putString("Status",stocked ? "running" : "feed");be.readClient(tag,lookup);
        });
    }
    private static void goggles(CreateSceneBuilder scene,SceneBuildingUtil util,BlockPos target) {
        scene.overlay().showControls(util.vector().centerOf(target),Pointing.RIGHT,80).withItem(AllItems.GOGGLES.asStack());
    }
    private static void text(CreateSceneBuilder scene,SceneBuildingUtil util,BlockPos target,String key) {
        PonderText.caption(scene,util.vector().centerOf(target),"ponder.create_kombinat."+key,130);
    }
}
