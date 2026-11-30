package net.createplant.client;

import com.simibubi.create.foundation.block.connected.CTModel;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import com.simibubi.create.foundation.block.connected.CTType;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;
import net.createplant.CreatePlant;
import net.createplant.block.CoolerRadiatorBlock;
import net.createplant.block.ForcedDraftCoolerBlock;
import net.createplant.block.ForcedDraftCoolerPartBlock;
import net.createplant.registry.CEForcedDraftCooler;
import net.createplant.registry.CEProcessBlocks;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Connected inspection windows for wet radiators and panels for dry tube banks. */
public final class FinFanModels {
    /** A 3x3 sheet: the tile is picked from which neighbours belong to the same fan section. */
    private static final CTType SECTION = new CTType() {
        private final ResourceLocation id = CreatePlant.location("fin_fan_section");
        @Override public ResourceLocation getId() { return id; }
        @Override public int getSheetSize() { return 3; }
        @Override public ConnectedTextureBehaviour.ContextRequirement getContextRequirement() {
            return ConnectedTextureBehaviour.ContextRequirement.builder().axisAligned().build();
        }
        @Override public int getTextureIndex(ConnectedTextureBehaviour.CTContext context) {
            int column = context.left ? context.right ? 1 : 2 : 0;
            int row = context.up ? context.down ? 1 : 2 : 0;
            return row * 3 + column;
        }
    };
    private static final CTSpriteShiftEntry[] PANELS = {shift("radiator_fin_panel"), shift("radiator_side_panel"), shift("radiator_end_panel"), shift("wet_window"),
        CTSpriteShifter.getCT(SECTION, CreatePlant.location("block/forced_draft_cooler/header"), CreatePlant.location("block/forced_draft_cooler/header_connected"))};

    private FinFanModels() { }

    /** Sprite shifts must be registered before the block atlas is stitched. */
    public static void init() { }

    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var behaviour = new Behaviour();
        for (var state : CEProcessBlocks.COOLER_RADIATOR.get().getStateDefinition().getPossibleStates()) {
            if (state.getValue(CoolerRadiatorBlock.SECTION) != CoolerRadiatorBlock.Section.NONE)
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (location, model) -> new CTModel(model, behaviour));
        }
        var cooler = new ForcedDraftPanels();
        for (var state : CEForcedDraftCooler.PART.get().getStateDefinition().getPossibleStates()) {
            if (state.getValue(ForcedDraftCoolerPartBlock.LAYER) >= 2)
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (location, model) -> new CTModel(model, cooler));
        }
    }

    private static CTSpriteShiftEntry shift(String name) {
        return CTSpriteShifter.getCT(SECTION, CreatePlant.location("block/fin_fan/" + name), CreatePlant.location("block/fin_fan/" + name + "_connected"));
    }

    private abstract static class Panels extends ConnectedTextureBehaviour {
        @Override public CTSpriteShiftEntry getShift(BlockState state, Direction direction, TextureAtlasSprite sprite) {
            for (var panel : PANELS) {
                if (panel.getOriginal() == sprite)
                    return panel;
            }
            return null;
        }

        @Override public CTType getDataType(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction direction) {
            return direction.getAxis().isHorizontal() ? SECTION : null;
        }
    }

    /** Tube-bank and header panels span the full bank even across an intermediate slice. */
    private static final class ForcedDraftPanels extends Panels {
        @Override public CTContext buildContext(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction face, ContextRequirement requirement) {
            var context = new CTContext();
            if (!face.getAxis().isHorizontal()) return context;
            int layer = state.getValue(ForcedDraftCoolerPartBlock.LAYER);
            context.up = layer == 2;
            context.down = layer == 3;
            var outward = state.getValue(ForcedDraftCoolerBlock.FACING);
            var section = state.getValue(ForcedDraftCoolerBlock.SECTION);
            var column = state.getValue(ForcedDraftCoolerPartBlock.COLUMN);
            boolean along = face.getAxis() != outward.getAxis();
            boolean before = along ? section == ForcedDraftCoolerBlock.Section.MIDDLE || section == ForcedDraftCoolerBlock.Section.REAR
                : column != ForcedDraftCoolerPartBlock.Column.LEFT;
            boolean after = along ? section == ForcedDraftCoolerBlock.Section.MIDDLE || section == ForcedDraftCoolerBlock.Section.FRONT
                : column != ForcedDraftCoolerPartBlock.Column.RIGHT;
            Direction forwardOnPanel = along ? outward.getOpposite() : outward.getClockWise();
            boolean forwardIsRight = face.getCounterClockWise() == forwardOnPanel;
            context.left = forwardIsRight ? before : after;
            context.right = forwardIsRight ? after : before;
            return context;
        }
    }

    private static final class Behaviour extends Panels {
        // The back of each window faces a neighbouring interior block. It needs
        // the same connected sheet even when quads toward that neighbour are culled.
        @Override public boolean buildContextForOccludedDirections() { return true; }

        @Override public CTContext buildContext(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction face, ContextRequirement requirement) {
            var context = new CTContext();
            if (!face.getAxis().isHorizontal()) return context;
            var section = state.getValue(CoolerRadiatorBlock.SECTION);
            var right = face.getCounterClockWise();
            // Find the shaft in the same tier. Only the immediate 3×3 neighbourhood
            // is needed, including when the fan above is outside the render section.
            var cursor = new BlockPos.MutableBlockPos();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                cursor.setWithOffset(pos, dx, 0, dz);
                var neighbour = level.getBlockState(cursor);
                if (!neighbour.is(CEProcessBlocks.COOLER_RADIATOR.get()) || !neighbour.getValue(CoolerRadiatorBlock.DRIVE)
                    || neighbour.getValue(CoolerRadiatorBlock.SECTION) != section) continue;
                int column = -dx * right.getStepX() - dz * right.getStepZ();
                context.left = column > -1;
                context.right = column < 1;
                context.up = section != CoolerRadiatorBlock.Section.TOP;
                context.down = section != CoolerRadiatorBlock.Section.BOTTOM;
                return context;
            }
            return context;
        }
    }
}
