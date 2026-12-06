package net.createplant.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Decorative placeholder: one cell of the direct contact cooler tower; its model draws a 3x3 ring around the cell and has no function yet. */
public final class DirectContactCoolerBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<DirectContactCoolerBlock> CODEC = simpleCodec(DirectContactCoolerBlock::new);
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);

    public enum Section implements StringRepresentable {
        BOTTOM, INLET, MIDDLE, TOP;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public DirectContactCoolerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(SECTION, Section.MIDDLE));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, SECTION); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
}
