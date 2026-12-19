package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.item.SprayToolItem;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEPortableTools;
import net.createkombinat.registry.CESafety;
import net.createkombinat.safety.SprayEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class SprayToolGameTests {
    /** One spray from three blocks away, straight along +Z at the target's chest. */
    private static LivingEntity sprayAt(GameTestHelper h, SprayToolItem tool, FluidStack fluid, boolean burning) {
        var target = h.spawn(EntityType.IRON_GOLEM, new BlockPos(2, 2, 5));
        target.setNoAi(true);
        if (burning) target.igniteForSeconds(10);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 eye = h.absoluteVec(new Vec3(2.5, 3.2, 2.5));
        player.moveTo(eye.x, eye.y - player.getEyeHeight(), eye.z, 0, 15);
        SprayEffects.spray(h.getLevel(), player, new ItemStack(tool), fluid, tool);
        return target;
    }

    @GameTest(template = "test_reactor")
    public static void theExtinguisherPutsTheTargetOut(GameTestHelper h) {
        var target = sprayAt(h, CEPortableTools.FIRE_EXTINGUISHER.get(), new FluidStack(Fluids.WATER, 20), true);
        h.assertTrue(!target.isOnFire() && target.getHealth() == target.getMaxHealth(), "Water puts the fire out and does no harm");
        h.succeed();
    }
}
