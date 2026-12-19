package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.cloud.GasClouds;
import net.createkombinat.registry.CEPressureInfrastructure;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.safety.CorrosiveContact;
import net.createkombinat.safety.LeadPoisoning;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class LeadToxicityGameTests {
    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void tetraethylLeadContactPoisonsAndWithersUnlessSuited(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var tel = CEProcessFluids.TETRAETHYL_LEAD.get().defaultFluidState();
        var bare = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2.05, 2.5));
        var soaked = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2.05, 2.5));
        var suited = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2.05, 2.5));
        suited.setItemSlot(EquipmentSlot.HEAD, new ItemStack(CEPressureInfrastructure.HELMET.get()));
        suited.setItemSlot(EquipmentSlot.CHEST, new ItemStack(CEPressureInfrastructure.CHEST.get()));
        suited.setItemSlot(EquipmentSlot.LEGS, new ItemStack(CEPressureInfrastructure.LEGS.get()));
        suited.setItemSlot(EquipmentSlot.FEET, new ItemStack(CEPressureInfrastructure.BOOTS.get()));
        bare.tickCount = (20 - bare.getId() % 20) % 20;
        suited.tickCount = (20 - suited.getId() % 20) % 20;
        CorrosiveContact.touch(level, pos, bare, tel);
        CorrosiveContact.touch(level, pos, suited, tel);
        CorrosiveContact.soak(soaked, new FluidStack(CEProcessFluids.TETRAETHYL_LEAD.get(), 1000));
        for (var mob : new net.minecraft.world.entity.LivingEntity[]{bare, soaked})
            helper.assertTrue(mob.hasEffect(MobEffects.POISON) && mob.hasEffect(MobEffects.WITHER), "Touching or soaking in tetraethyl lead poisons and withers");
        helper.assertTrue(suited.getActiveEffects().isEmpty(), "A full hazard suit keeps lead out");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void exhaustPoisonsWithoutWitheringAndOnlyLeadCounts(GameTestHelper helper) {
        var mob = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2.05, 2.5));
        LeadPoisoning.expose(mob, 0);
        helper.assertTrue(mob.hasEffect(MobEffects.POISON) && !mob.hasEffect(MobEffects.WITHER), "Exhaust poisons but does not wither");
        helper.assertTrue(LeadPoisoning.lead(new FluidStack(CEProcessFluids.LEADED_GASOLINE.get(), 1))
                && LeadPoisoning.lead(new FluidStack(CEProcessFluids.LEAD_EXHAUST.get(), 1))
                && !LeadPoisoning.lead(new FluidStack(CEProcessFluids.SYNTHETIC_GASOLINE.get(), 1)),
            "Only the lead fluids are lead fluids");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void aDrainingLeadedGasolineTankReleasesLeadExhaust(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, Blocks.CHEST);
        var engine = helper.getBlockEntity(pos);
        var tank = new FluidTank(1000);
        tank.fill(new FluidStack(CEProcessFluids.LEADED_GASOLINE.get(), 500), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        int last = LeadPoisoning.exhaust(engine, tank, 0);
        helper.assertTrue(last == 500 && GasClouds.in(helper.getLevel(), new AABB(helper.absolutePos(pos).above())).isEmpty(), "A filling tank is not burning");
        tank.drain(100, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        LeadPoisoning.exhaust(engine, tank, last);
        helper.assertTrue(!GasClouds.in(helper.getLevel(), new AABB(helper.absolutePos(pos).above())).isEmpty(), "A draining tank releases a lead exhaust cloud");
        helper.succeed();
    }
}
