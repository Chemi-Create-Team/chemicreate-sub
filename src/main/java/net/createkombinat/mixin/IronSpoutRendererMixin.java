package net.createkombinat.mixin;

import com.simibubi.create.content.fluids.spout.SpoutRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createkombinat.client.IronSpoutModels;
import net.createkombinat.registry.CETransport;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = SpoutRenderer.class, remap = false)
public class IronSpoutRendererMixin {
    @ModifyArg(method = "renderSafe", index = 0, at = @At(value = "INVOKE",
        target = "Lnet/createmod/catnip/render/CachedBuffers;partial(Ldev/engine_room/flywheel/lib/model/baked/PartialModel;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/createmod/catnip/render/SuperByteBuffer;"))
    private PartialModel kombinat$nozzle(PartialModel part, BlockState state) {
        return state.is(CETransport.IRON_SPOUT.get()) ? IronSpoutModels.iron(part) : part;
    }
}
