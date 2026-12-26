package net.createkombinat.narrow;

import java.util.Map;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

public class NarrowItem extends BlockItem {
    private final boolean pump;
    private final NarrowMaterial material;

    public NarrowItem(boolean pump) {
        this(pump, NarrowMaterial.STEEL);
    }

    NarrowItem(boolean pump, NarrowMaterial material) {
        super(NarrowRegistry.BLOCK.get(), new Properties());
        this.pump = pump;
        this.material = material;
    }

    @Override public String getDescriptionId() {
        return "item." + CreateKombinat.MOD_ID + (pump ? (material == NarrowMaterial.GLASS ? ".glass_narrow_pump" : ".narrow_pump") : switch (material) {
            case STEEL -> ".narrow_pipe";
            case GLASS -> ".glass_narrow_pipe";
        });
    }

    @Override public void registerBlocks(Map<Block, Item> map, Item item) {
        if (!pump && material == NarrowMaterial.STEEL) super.registerBlocks(map, item);
    }

    private static boolean outward(BlockPos pos, Vec3 location, Direction face) {
        double coordinate = face.getAxis().choose(location.x - pos.getX(), location.y - pos.getY(), location.z - pos.getZ());
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? coordinate >= .999 : coordinate <= .001;
    }

    static Direction.Axis placementAxis(BlockPlaceContext context) {
        Direction.Axis face = context.getClickedFace().getAxis();
        if (context.getLevel().getBlockEntity(context.getClickedPos().relative(context.getClickedFace().getOpposite())) instanceof NarrowBE source) {
            int lane = NarrowBlock.targeted(source,context.getClickLocation());
            if (lane>=0 && !extension(source,lane,context.getClickedFace(),context.getClickLocation())
                && parallelPlacement(context)) return straightAxis(source,lane,face);
            if (lane>=0 && extension(source,lane,context.getClickedFace(),context.getClickLocation()))
                return endAxis(context);
            return face;
        }
        return face == Direction.Axis.Y && context.getPlayer() != null ? context.getNearestLookingDirection().getAxis() : face;
    }

    private static Direction.Axis endAxis(UseOnContext context) {
        if (context.getPlayer()==null || parallelPlacement(context)) return context.getClickedFace().getAxis();
        return Direction.orderedByNearest(context.getPlayer())[0].getAxis();
    }

    private static boolean parallelPlacement(UseOnContext context) {
        return context.getItemInHand().getItem() instanceof NarrowItem item && item.pump
            || context.getPlayer()!=null && context.getPlayer().isShiftKeyDown();
    }

    private static Direction.Axis straightAxis(NarrowBE source, int lane, Direction.Axis fallback) {
        for (Direction.Axis candidate : Direction.Axis.values())
            if (source.mask(lane)==NarrowBE.straight(candidate)) return candidate;
        return fallback;
    }

    private static boolean extension(NarrowBE source, int lane, Direction face, Vec3 location) {
        BlockPos pos = source.getBlockPos();
        int axisBit = NarrowBE.axisBit(face.getAxis());
        double local = face.getAxis().choose(location.x-pos.getX(),location.y-pos.getY(),location.z-pos.getZ());
        double center = (source.corner(lane) & axisBit)==0 ? .25 : .75;
        double end = center + face.getAxisDirection().getStep()*source.length(lane,face)/16.0;
        return NarrowFlow.open(source,lane,face) && Math.abs(local-end)<.002;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        Direction face = context.getClickedFace();
        Vec3 location = context.getClickLocation();
        BlockPos target = clicked.relative(face);
        int corner = NarrowBlock.hitCorner(target, location);
        Direction.Axis axis = placementAxis(new BlockPlaceContext(context));

        if (level.getBlockEntity(clicked) instanceof NarrowBE source) {
            int lane = NarrowBlock.targeted(source, location);
            if (lane >= 0) {
                int c = source.corner(lane);
                int axisBit = NarrowBE.axisBit(face.getAxis());
                boolean extension = extension(source,lane,face,location);
                axis = extension ? endAxis(context) : !parallelPlacement(context) ? face.getAxis() : straightAxis(source,lane,axis);
                boolean across = extension ? source.boundary(lane,face) : NarrowBE.outer(c,face);
                target = across ? clicked.relative(face) : clicked;
                corner = c ^ axisBit;
                if (!extension && across) {
                    // The side of an outer cell can also be used to place in the adjacent block.
                    corner = NarrowBlock.hitCorner(target,location);
                }
            } else {
                target = clicked;
                corner = NarrowBlock.hitCorner(target, location);
            }
        }

        if (level.getBlockEntity(target) instanceof NarrowBE be) {
            return addLane(context, be, corner, NarrowBE.straight(axis));
        }
        return super.useOn(context);
    }

    private static Direction turn(UseOnContext context, int mask) {
        if (context.getPlayer()==null || parallelPlacement(context)) return null;
        Direction look = Direction.orderedByNearest(context.getPlayer())[0];
        return look.getAxis()!=context.getClickedFace().getAxis() && mask==NarrowBE.straight(look.getAxis()) ? look : null;
    }

    private InteractionResult addLane(UseOnContext context, NarrowBE be, int corner, int mask) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos pos = be.getBlockPos();
        ItemStack stack = context.getItemInHand();
        if (player != null && (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.getClickedFace(), stack)))
            return InteractionResult.FAIL;

        int slot = freeSlot(be, corner, mask);
        if (slot < 0) return InteractionResult.FAIL;
        if (!level.isClientSide) {
            if (!be.install(slot, corner, mask, pump, material, turn(context,mask))) return InteractionResult.FAIL;
            be.restoreContents(slot, stack);
            if (player == null || !player.isCreative()) stack.shrink(1);
        }
        SoundType sound = be.getBlockState().getSoundType(level, pos, player);
        level.playSound(player, pos, getPlaceSound(be.getBlockState(), level, pos, player),
            SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * .8f);
        level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, be.getBlockState()));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private int freeSlot(NarrowBE be, int corner, int mask) {
        Direction.Axis axis = Direction.Axis.Z;
        for (Direction.Axis candidate : Direction.Axis.values()) {
            if (mask == NarrowBE.straight(candidate)) axis = candidate;
        }
        int preferred = switch (axis) {
            case X -> (corner >> 1) & 3;
            case Y -> (corner & 1) | ((corner >> 1) & 2);
            case Z -> corner & 3;
        };
        if (be.canInstall(preferred, corner, mask, pump)) return preferred;
        for (int i = 0; i < NarrowBE.CELLS; i++) {
            if (be.canInstall(i, corner, mask, pump)) return i;
        }
        return -1;
    }

    @Override public InteractionResult place(BlockPlaceContext context) {
        ItemStack original = context.getItemInHand().copy();
        BlockPos pos = context.getClickedPos();
        Direction.Axis axis = placementAxis(context);
        int corner = NarrowBlock.hitCorner(pos, context.getClickLocation());
        InteractionResult result = super.place(context);
        if (result.consumesAction() && context.getLevel().getBlockEntity(pos) instanceof NarrowBE be) {
            int mask = NarrowBE.straight(axis);
            int slot = freeSlot(be, corner, mask);
            if (slot >= 0 && be.install(slot, corner, mask, pump, material, turn(context,mask))) be.restoreContents(slot, original);
        }
        return result;
    }
}
