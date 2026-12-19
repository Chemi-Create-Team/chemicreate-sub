package net.createkombinat.item;

import net.createkombinat.registry.CEFluidBottles;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.Level;

/** A fluid bottle brewed with gunpowder, thrown like a splash potion. */
public final class SplashFluidBottleItem extends Item implements ProjectileItem {
    public SplashFluidBottleItem(Properties properties) { super(properties); }
    @Override public Component getName(ItemStack stack) {
        var fluid=FluidBottleHandler.contents(stack);
        return fluid.isEmpty() ? super.getName(stack) : Component.translatable(getDescriptionId()+".filled",fluid.getHoverName());
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        level.playSound(null,player.getX(),player.getY(),player.getZ(),SoundEvents.SPLASH_POTION_THROW,SoundSource.PLAYERS,.5F,.4F/(level.getRandom().nextFloat()*.4F+.8F));
        if(!level.isClientSide) {
            var bottle=new ThrownFluidBottle(level,player);
            bottle.setItem(stack);
            bottle.shootFromRotation(player,player.getXRot(),player.getYRot(),-20F,.5F,1F);
            level.addFreshEntity(bottle);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1,player);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
    }
    @Override public Projectile asProjectile(Level level,Position pos,ItemStack stack,Direction direction) {
        var bottle=new ThrownFluidBottle(CEFluidBottles.THROWN_FLUID_BOTTLE.get(),level);
        bottle.setPos(pos.x(),pos.y(),pos.z());
        bottle.setItem(stack.copyWithCount(1));
        return bottle;
    }
}
