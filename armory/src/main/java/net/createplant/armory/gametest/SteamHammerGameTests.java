package net.createplant.armory.gametest;

import net.createplant.armory.registry.CEArmory;
import net.createplant.thermal.FluidForm;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.createplant.CreatePlant;
import net.createplant.armory.item.SteamHammerAction;
import net.createplant.armory.item.SteamHammerItem;
import net.createplant.registry.CEPortableTools;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SteamHammerGameTests {
    private SteamHammerGameTests() { }

    private static final class Fighter extends FakePlayer {
        Fighter(ServerLevel level) { super(level, new GameProfile(UUID.randomUUID(), "steam_hammer_test")); }
        @Override public float getAttackStrengthScale(float adjust) { return 1; }
        void raiseGuard() { for (int tick = 0; tick < 5; tick++) updateUsingItem(getUseItem()); }
    }

    private static Fighter fighter(GameTestHelper h, int steam) {
        var player = new Fighter(h.getLevel());
        var eye = h.absoluteVec(new Vec3(2.5, 3.2, 2.5));
        player.moveTo(eye.x, eye.y - player.getEyeHeight(), eye.z, 0, 0);
        var hammer = CEArmory.STEAM_HAMMER.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        if (steam > 0) h.assertTrue(FluidUtil.getFluidHandler(hammer).orElseThrow().fill(FluidForm.STEAM.stack(steam), EXECUTE) == steam,
            "The hammer uses the normal portable steam capability");
        return player;
    }

    @GameTest(template = "test_reactor")
    public static void poweredSwingSpendsOneDoseAndHitsAfterTheBoost(GameTestHelper h) {
        var player = fighter(h, 2 * SteamHammerItem.STEAM_PER_SWING);
        h.assertTrue(player.getMainHandItem().getAttributeModifiers().modifiers().stream().anyMatch(entry ->
            entry.attribute().equals(Attributes.ATTACK_DAMAGE) && entry.slot().test(EquipmentSlot.MAINHAND) && entry.modifier().amount() == 44),
            "The hammer adds 44 damage to the player's base point in the main hand");
        var tank = FluidUtil.getFluidHandler(player.getMainHandItem()).orElseThrow();
        h.assertTrue(tank.fill(new FluidStack(Fluids.WATER, 500), EXECUTE) == 0, "The hammer rejects liquid water");
        var target = h.spawn(EntityType.IRON_GOLEM, new BlockPos(2, 2, 4));
        target.setNoAi(true);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        double originalSpeed = target.getAttributeValue(Attributes.MOVEMENT_SPEED), startZ = target.getZ();
        SteamHammerAction.SWING.handle(player);
        SteamHammerAction.SWING.handle(player);
        h.assertTrue(player.swinging && player.getDeltaMovement().z > .7 && tank.getFluidInTank(0).getAmount() == SteamHammerItem.STEAM_PER_SWING && target.getHealth() == 100,
            "One steam dose starts a forward boost and a wind-up before damage");
        h.runAfterDelay(7, () -> {
            h.assertTrue(target.getHealth() == 55 && (target.getZ() > startZ || target.getDeltaMovement().z > 0)
                && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !target.hasEffect(MobEffects.MOVEMENT_SPEED)
                && target.hasEffect(CEPortableTools.DAZED) && target.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0,
                "The blow deals 45 damage, knocks back and dazes the target with Slowness active: health=" + target.getHealth()
                    + ", displacement=" + (target.getZ() - startZ) + ", velocity=" + target.getDeltaMovement() + ", effects=" + target.getActiveEffects());
        });
        h.runAfterDelay(24, () -> {
            h.assertTrue(!target.hasEffect(CEPortableTools.DAZED) && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                && Math.abs(target.getAttributeValue(Attributes.MOVEMENT_SPEED) / originalSpeed - .25) < .0001,
                "The target moves at a quarter of its original speed after the stun wears off");
        });
        h.runAfterDelay(89, () -> {
            h.assertTrue(!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.getAttributeValue(Attributes.MOVEMENT_SPEED) == originalSpeed,
                "The target recovers its original movement speed after Slowness expires");
            h.succeed();
        });
    }

    @GameTest(template = "test_reactor")
    public static void dryDazedAndObstructedSwingsCannotHit(GameTestHelper h) {
        var player = fighter(h, 0);
        var target = h.spawn(EntityType.IRON_GOLEM, new BlockPos(2, 2, 4));
        target.setNoAi(true);
        SteamHammerAction.SWING.handle(player);
        h.assertTrue(!player.swinging && player.getDeltaMovement().lengthSqr() == 0, "An empty hammer does not boost or swing");
        var tank = FluidUtil.getFluidHandler(player.getMainHandItem()).orElseThrow();
        tank.fill(FluidForm.STEAM.stack(SteamHammerItem.STEAM_PER_SWING), EXECUTE);
        player.addEffect(new MobEffectInstance(CEPortableTools.DAZED, 14));
        SteamHammerAction.SWING.handle(player);
        h.assertTrue(!player.swinging && tank.getFluidInTank(0).getAmount() == SteamHammerItem.STEAM_PER_SWING, "A stunned player cannot swing the hammer");
        player.removeEffect(CEPortableTools.DAZED);
        h.setBlock(new BlockPos(2, 3, 3), Blocks.STONE);
        SteamHammerAction.SWING.handle(player);
        h.runAfterDelay(7, () -> {
            h.assertTrue(target.getHealth() == 100 && !target.hasEffect(CEPortableTools.DAZED) && tank.getFluidInTank(0).isEmpty(),
                "A solid wall stops the blow and effects while the swing still uses its charge");
            h.succeed();
        });
    }

    @GameTest(template = "test_reactor")
    public static void raisedGuardBlocksFrontDamageAndConsumesNoSteam(GameTestHelper h) {
        var player = fighter(h, SteamHammerItem.STEAM_PER_SWING);
        var hammer = player.getMainHandItem();
        hammer.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        player.raiseGuard();
        h.assertTrue(player.isBlocking(), "Right-click starts native shield-equivalent guarding");
        SteamHammerAction.SWING.handle(player);
        h.assertTrue(!player.swinging && FluidUtil.getFluidHandler(hammer).orElseThrow().getFluidInTank(0).getAmount() == SteamHammerItem.STEAM_PER_SWING,
            "A raised guard prevents attacking and consumes no charge");

        var defender = h.spawn(EntityType.IRON_GOLEM, new BlockPos(4, 2, 2));
        var attacker = h.spawn(EntityType.IRON_GOLEM, new BlockPos(4, 2, 5));
        defender.setNoAi(true);
        attacker.setNoAi(true);
        defender.setYRot(0);
        defender.setItemInHand(InteractionHand.MAIN_HAND, hammer.copy());
        defender.startUsingItem(InteractionHand.MAIN_HAND);
        h.runAfterDelay(7, () -> {
            var damage = h.getLevel().damageSources().mobAttack(attacker);
            h.assertTrue(defender.isBlocking() && !defender.hurt(damage, 4) && defender.getHealth() == 100,
                "A raised guard blocks real frontal damage");
            defender.stopUsingItem();
            defender.invulnerableTime = 0;
            h.assertTrue(defender.hurt(damage, 4) && defender.getHealth() == 96, "Releasing use lowers the guard");
            h.succeed();
        });
    }
}
