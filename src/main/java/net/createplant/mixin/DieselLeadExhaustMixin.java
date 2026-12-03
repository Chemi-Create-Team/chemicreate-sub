package net.createplant.mixin;

import com.jesz.createdieselgenerators.content.diesel_engine.IEngine;
import com.jesz.createdieselgenerators.content.diesel_engine.huge.HugeDieselEngineBlockEntity;
import com.jesz.createdieselgenerators.content.diesel_engine.modular.ModularDieselEngineBlockEntity;
import com.jesz.createdieselgenerators.content.diesel_engine.normal.DieselEngineBlockEntity;
import net.createplant.safety.LeadPoisoning;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every CDG diesel engine burning leaded gasoline lets out lead exhaust. */
@Mixin(value={DieselEngineBlockEntity.class,ModularDieselEngineBlockEntity.class,HugeDieselEngineBlockEntity.class},remap=false)
public abstract class DieselLeadExhaustMixin {
    @Unique private int createPlant$lastLeaded;

    @Inject(method="tick",at=@At("TAIL"))
    private void createPlant$exhaust(CallbackInfo ci){
        BlockEntity engine=(BlockEntity)(Object)this;
        if(engine.getLevel()==null||engine.getLevel().isClientSide||engine.getLevel().getGameTime()%40!=0) return;
        createPlant$lastLeaded=LeadPoisoning.exhaust(engine,((IEngine)this).getTank(),createPlant$lastLeaded);
    }
}
