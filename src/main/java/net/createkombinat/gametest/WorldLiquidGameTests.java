package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.WorldLiquidBlock;
import net.createkombinat.item.ProcessBucketItem;
import net.createkombinat.item.StainlessBuckets;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEPetroFluids;
import net.createkombinat.registry.CEWorldFluids;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class WorldLiquidGameTests {
    @GameTest(template = "test_empty")
    public static void gunpowderBrewsASplashFluidBottleThatSplashesAcidOnThoseNearby(GameTestHelper h) {
        var level = h.getLevel();
        var acid = new FluidStack(net.createkombinat.registry.CESharedChemicals.SULFURIC_ACID.get(), 250);
        var bottle = new ItemStack(net.createkombinat.registry.CEFluidBottles.FLUID_BOTTLE.get());
        bottle.set(net.createkombinat.registry.CEFluidBottles.CONTENTS.get(), net.neoforged.neoforge.fluids.SimpleFluidContent.copyOf(acid));
        var gunpowder = new ItemStack(Items.GUNPOWDER);
        var brewing = level.potionBrewing();
        h.assertTrue(brewing.isInput(bottle) && brewing.isIngredient(gunpowder) && brewing.hasMix(bottle, gunpowder), "A fluid bottle and gunpowder brew in a brewing stand");
        var splash = brewing.mix(gunpowder, bottle);
        h.assertTrue(splash.is(net.createkombinat.registry.CEFluidBottles.SPLASH_FLUID_BOTTLE.get())
            && net.createkombinat.item.FluidBottleHandler.contents(splash).is(acid.getFluid()), "Brewing keeps the acid in the splash bottle: " + splash);
        var pig = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 2, 1));
        var far = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 2, 1).east(8).south(0));
        float health = pig.getHealth(), farHealth = far.getHealth();
        net.createkombinat.item.ThrownFluidBottle.splash(level, pig.position(), net.createkombinat.item.FluidBottleHandler.contents(splash));
        h.assertTrue(pig.getHealth() < health && far.getHealth() == farHealth, "The acid burns the pig it lands on and not one eight blocks away: " + pig.getHealth() + " " + far.getHealth());
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aDispenserThrowsASplashFluidBottle(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(1, 2, 1));
        var splash = new ItemStack(net.createkombinat.registry.CEFluidBottles.SPLASH_FLUID_BOTTLE.get(), 2);
        var dispenser = dispenser(h, pos, splash);
        activate(h, pos);
        h.assertTrue(dispenser.getItem(0).getCount() == 1 && !h.getLevel().getEntitiesOfClass(net.createkombinat.item.ThrownFluidBottle.class, new AABB(pos).inflate(3)).isEmpty(),
            "A dispenser throws a splash fluid bottle like a splash potion");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aGlassBottleTakesKombinatFluidFromASpoutAndAnItemDrainEmptiesIt(GameTestHelper h) {
        var level = h.getLevel();
        var acid = new FluidStack(net.createkombinat.registry.CESharedChemicals.SULFURIC_ACID.get(), 1000);
        var bottles = new ItemStack(Items.GLASS_BOTTLE, 3);
        h.assertTrue(com.simibubi.create.content.fluids.transfer.GenericItemFilling.canItemBeFilled(level, bottles)
            && com.simibubi.create.content.fluids.transfer.GenericItemFilling.getRequiredAmountForItem(level, bottles, acid) == 250, "A spout fills a glass bottle with 250 mB of acid");
        var filled = com.simibubi.create.content.fluids.transfer.GenericItemFilling.fillItem(level, 250, bottles, acid);
        var inside = net.createkombinat.item.FluidBottleHandler.contents(filled);
        h.assertTrue(filled.is(net.createkombinat.registry.CEFluidBottles.FLUID_BOTTLE.get()) && inside.is(acid.getFluid()) && inside.getAmount() == 250
            && bottles.getCount() == 2 && acid.getAmount() == 750, "The spout gives one bottle of acid: " + filled + " " + inside);
        h.assertTrue(filled.getHoverName().getString().contains(acid.getHoverName().getString()), "The bottle is named after its fluid: " + filled.getHoverName().getString());
        var water = com.simibubi.create.content.fluids.transfer.GenericItemFilling.fillItem(level, 250, new ItemStack(Items.GLASS_BOTTLE), new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 250));
        h.assertTrue(water.is(Items.POTION) && water.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
            net.minecraft.world.item.alchemy.PotionContents.EMPTY).is(net.minecraft.world.item.alchemy.Potions.WATER),
            "Water still fills a vanilla water bottle: " + water);
        h.assertTrue(com.simibubi.create.content.fluids.transfer.GenericItemEmptying.canItemBeEmptied(level, filled), "An item drain empties the bottle");
        var emptied = com.simibubi.create.content.fluids.transfer.GenericItemEmptying.emptyItem(level, filled.copy(), false);
        h.assertTrue(emptied.getFirst().is(acid.getFluid()) && emptied.getFirst().getAmount() == 250 && emptied.getSecond().is(Items.GLASS_BOTTLE),
            "Emptying gives the acid and the glass bottle back: " + emptied.getFirst() + " " + emptied.getSecond());
        var tank = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(4000);
        tank.fill(new FluidStack(CEPetroFluids.CRUDE_OIL.get(), 1000), EXECUTE);
        h.assertTrue(com.simibubi.create.content.fluids.transfer.GenericItemFilling.getRequiredAmountForItem(level, bottles, tank.getFluid()) == -1,
            "The spout rejects external crude oil");
        var external = FluidUtil.tryFillContainer(new ItemStack(Items.GLASS_BOTTLE), tank, 1000, null, true);
        h.assertTrue(!external.isSuccess() && tank.getFluidAmount() == 1000, "External crude oil stays in the tank");
        tank.setFluid(new FluidStack(acid.getFluid(), 1000));
        h.assertTrue(!FluidUtil.tryFillContainer(new ItemStack(Items.GLASS_BOTTLE), tank, 249, null, true).isSuccess()
            && tank.getFluidAmount() == 1000, "A partial bottle cannot be filled");
        var scooped = FluidUtil.tryFillContainer(new ItemStack(Items.GLASS_BOTTLE), tank, 1000, null, true);
        h.assertTrue(scooped.isSuccess() && net.createkombinat.item.FluidBottleHandler.contents(scooped.getResult()).getAmount() == 250 && tank.getFluidAmount() == 750,
            "A glass bottle scoops 250 mB from a tank");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void everyRegisteredLiquidHasAPlaceableFullBucket(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(2, 3, 2));
        for (var entry : CEWorldFluids.entries()) {
            if (entry.bucket() == null) continue;
            FluidStack fluid = new FluidStack(entry.fluid().get(), 1000);
            h.assertTrue(!FluidHazards.of(fluid).gas(), entry.name() + " is a liquid");
            ItemStack bucket = FluidUtil.getFilledBucket(fluid);
            h.assertTrue(bucket.getItem() instanceof ProcessBucketItem, entry.name() + " has a process bucket");
            h.assertTrue(FluidUtil.getFluidContained(bucket).orElse(FluidStack.EMPTY).getAmount() == 1000,
                entry.name() + " exposes a full standard bucket capability");
            ProcessBucketItem item = (ProcessBucketItem) bucket.getItem();
            h.assertTrue(item.emptyContents(null, h.getLevel(), pos, null, bucket), entry.name() + " can be placed");
            h.assertTrue(h.getLevel().getFluidState(pos).isSource() && h.getLevel().getFluidState(pos).getType().isSame(fluid.getFluid()),
                entry.name() + " places its own liquid source");
            h.assertTrue(!fluid.getFluidType().canConvertToSource(fluid), entry.name() + " cannot form free sources");
            h.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void stainlessAndIronBucketsKeepTheirOwnMetalAndThermalContents(GameTestHelper h) {
        FluidStack acid = FluidThermal.at(new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 1000), 343.15);
        var iron = FluidUtil.getFluidHandler(new ItemStack(Items.BUCKET)).orElseThrow();
        var stainless = FluidUtil.getFluidHandler(CEWorldFluids.STAINLESS_BUCKET.toStack()).orElseThrow();
        h.assertTrue(iron.fill(acid, SIMULATE) == 0 && iron.fill(acid, EXECUTE) == 0,
            "Iron cannot become a free stainless bucket through an automatic fluid handler");
        h.assertTrue(stainless.fill(acid, SIMULATE) == 1000 && stainless.getFluidInTank(0).isEmpty(), "Simulation leaves the stainless bucket empty");
        h.assertTrue(stainless.fill(acid, EXECUTE) == 1000, "A stainless bucket accepts corrosive liquid");
        var filled = FluidUtil.getFluidHandler(stainless.getContainer()).orElseThrow();
        FluidStack drained = filled.drain(1000, EXECUTE);
        h.assertTrue(FluidStack.isSameFluidSameComponents(drained, acid)
            && filled.getContainer().is(CEWorldFluids.STAINLESS_BUCKET.get()), "Emptying returns the stainless and preserves heat");
        h.assertTrue(stainless.getContainer().getCraftingRemainingItem().is(CEWorldFluids.STAINLESS_BUCKET.get()),
            "Crafting also returns the stainless container");
        var brine = new FluidStack(CEChlorAlkali.BRINE.get(), 1000);
        for (var shell : new ItemStack[]{new ItemStack(Items.BUCKET), CEWorldFluids.STAINLESS_BUCKET.toStack()}) {
            var bucket = FluidUtil.getFluidHandler(shell).orElseThrow();
            h.assertTrue(bucket.fill(brine, EXECUTE) == 1000, "Both bucket materials accept brine");
            var full = FluidUtil.getFluidHandler(bucket.getContainer()).orElseThrow();
            h.assertTrue(full.drain(1000, EXECUTE).is(CEChlorAlkali.BRINE.get()) && full.getContainer().is(shell.getItem()),
                "Draining brine returns the original bucket material");
        }
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void stainlessBucketsHoldWhatAStirredTankHoldsAndStayStainless(GameTestHelper h) {
        var empty = FluidUtil.getFluidHandler(CEWorldFluids.STAINLESS_BUCKET.toStack()).orElseThrow();
        var acid = FluidState.with(new FluidStack(CEChlorAlkali.HYDROCHLORIC_ACID.get(), 1000), 293, 3e6);
        var steam = FluidState.with(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000), 14, 4);
        h.assertTrue(empty.fill(acid, SIMULATE) == 0 && empty.fill(steam, SIMULATE) == 0,
            "Overpressure liquids and gases that a stirred tank is not rated for do not go in");
        var containers = new ItemStack(CEWorldFluids.STAINLESS_BUCKET.get(), 2);
        h.assertTrue(com.simibubi.create.content.fluids.transfer.GenericItemFilling.getRequiredAmountForItem(h.getLevel(),containers,acid)==-1
            && containers.getCount()==2 && acid.getAmount()==1000,"Create filling skips an acid the stainless bucket cannot take");
        var sulfate = new FluidStack(net.createkombinat.registry.CEMetals.IRON_SULFATE_SOLUTION.get(), 1000);
        h.assertTrue(com.simibubi.create.content.fluids.transfer.GenericItemFilling.getRequiredAmountForItem(h.getLevel(),containers,sulfate)==1000,
            "Create filling accepts iron sulfate in a stainless bucket");
        h.assertTrue(com.simibubi.create.content.fluids.transfer.GenericItemFilling.getRequiredAmountForItem(h.getLevel(),containers,
            new FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000))==1000,"Create filling accepts a whole bucket for a compatible fluid");
        FluidStack base = FluidThermal.at(new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 1000), 343.15);
        h.assertTrue(empty.fill(base, SIMULATE) == 1000 && empty.getContainer().is(CEWorldFluids.STAINLESS_BUCKET.get()), "Simulation leaves the bucket empty");
        h.assertTrue(empty.fill(base, EXECUTE) == 1000 && StainlessBuckets.marked(empty.getContainer()), "A base fills it as the liquid's bucket, marked stainless");
        h.assertTrue(empty.getContainer().getCraftingRemainingItem().is(CEWorldFluids.STAINLESS_BUCKET.get()), "Crafting returns the stainless bucket");
        var filled = FluidUtil.getFluidHandler(empty.getContainer()).orElseThrow();
        h.assertTrue(FluidStack.isSameFluidSameComponents(filled.drain(1000, EXECUTE), base)
            && filled.getContainer().is(CEWorldFluids.STAINLESS_BUCKET.get()), "Emptying gives back the stainless bucket and the liquid's heat");

        var water = FluidUtil.getFluidHandler(CEWorldFluids.STAINLESS_BUCKET.toStack()).orElseThrow();
        h.assertTrue(water.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000), EXECUTE) == 1000
            && water.getContainer().is(Items.WATER_BUCKET) && StainlessBuckets.marked(water.getContainer()), "Water fills it as a marked water bucket");
        h.assertTrue(water.getContainer().getCraftingRemainingItem().is(CEWorldFluids.STAINLESS_BUCKET.get()), "A vanilla bucket crafts back to stainless");
        var vanilla = FluidUtil.getFluidHandler(water.getContainer()).orElseThrow();
        h.assertTrue(vanilla.drain(1000, EXECUTE).getAmount() == 1000 && vanilla.getContainer().is(CEWorldFluids.STAINLESS_BUCKET.get()),
            "Vanilla's own bucket handler empties it back into stainless");
        h.assertTrue(net.minecraft.world.item.BucketItem.getEmptySuccessItem(water.getContainer(), h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL)).is(CEWorldFluids.STAINLESS_BUCKET.get()),
            "Pouring it into the world leaves the stainless bucket");
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void unrepresentableStateCannotBePlacedAndDefaultStateCanBePickedUp(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(2, 3, 2));
        var acid=new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(),1000);
        var hot=CEWorldFluids.bucket(FluidState.with(acid,9,4));
        h.assertTrue(!((ProcessBucketItem)hot.getItem()).emptyContents(null,h.getLevel(),pos,null,hot) && h.getLevel().getFluidState(pos).isEmpty(),
            "A placed source cannot discard a nondefault temperature");
        ItemStack filled = CEWorldFluids.bucket(acid);
        ((ProcessBucketItem) filled.getItem()).emptyContents(null, h.getLevel(), pos, null, filled);
        var block = (WorldLiquidBlock) h.getLevel().getBlockState(pos).getBlock();
        h.assertTrue(block.pickupBlock(null, h.getLevel(), pos, h.getLevel().getBlockState(pos)).isEmpty(),
            "A plain bucket cannot recover a corrosive source, including a dispenser");
        ItemStack recovered = block.pickupStainless(h.getLevel(), pos, h.getLevel().getBlockState(pos));
        FluidStack pickedAcid = FluidUtil.getFluidContained(recovered).orElseThrow();
        h.assertTrue(Math.abs(FluidState.kelvin(pickedAcid)-FluidState.nominalKelvin(pickedAcid.getFluid()))<.5,
            "A stainless bucket assigns the nominal fluid temperature to a world source");
        FluidStack oil = FluidThermal.at(new FluidStack(CEPetroFluids.NAPHTHA.get(), 1000), 321.15);
        ItemStack oilBucket = CEWorldFluids.bucket(oil);
        ((ProcessBucketItem) oilBucket.getItem()).emptyContents(null, h.getLevel(), pos, null, oilBucket);
        block = (WorldLiquidBlock) h.getLevel().getBlockState(pos).getBlock();
        recovered = block.pickupBlock(null, h.getLevel(), pos, h.getLevel().getBlockState(pos));
        FluidStack pickedOil = FluidUtil.getFluidContained(recovered).orElseThrow();
        h.assertTrue(Math.abs(FluidState.kelvin(pickedOil)-FluidState.nominalKelvin(pickedOil.getFluid()))<.5,
            "Placed oil is recovered at its default temperature");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 100)
    public static void placedLiquidSpreadsWithoutCreatingMoreSourceBlocks(GameTestHelper h) {
        BlockPos center = h.absolutePos(new BlockPos(4, 4, 4));
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            h.getLevel().setBlockAndUpdate(center.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y <= 2; y++) h.getLevel().setBlockAndUpdate(center.offset(x, y, z),
                Math.abs(x) == 3 || Math.abs(z) == 3 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        h.getLevel().setBlockAndUpdate(center.west(), CEChlorAlkali.CAUSTIC_SODA.get().defaultFluidState().createLegacyBlock());
        h.getLevel().setBlockAndUpdate(center.east(), CEChlorAlkali.CAUSTIC_SODA.get().defaultFluidState().createLegacyBlock());
        h.runAfterDelay(35, () -> {
            var flowed = h.getLevel().getFluidState(center);
            h.assertTrue(!flowed.isEmpty() && !flowed.isSource(), "The liquid flows between two sources without making a third: " + flowed);
            h.succeed();
        });
    }

    @GameTest(template = "test_empty")
    public static void bucketComponentsSurviveItemSaveAndNetworkRoundTrips(GameTestHelper h) {
        FluidStack fluid = FluidThermal.at(new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 1000), 343.15);
        ItemStack original = CEWorldFluids.bucket(fluid);
        CompoundTag saved = (CompoundTag) original.save(h.getLevel().registryAccess());
        ItemStack restored = ItemStack.parseOptional(h.getLevel().registryAccess(), saved);
        h.assertTrue(ItemStack.isSameItemSameComponents(original, restored), "Saving restores the immutable bucket contents exactly");
        var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            ItemStack.STREAM_CODEC.encode(buffer, restored);
            ItemStack transmitted = ItemStack.STREAM_CODEC.decode(buffer);
            h.assertTrue(ItemStack.isSameItemSameComponents(original, transmitted), "Network encoding preserves bucket component equality");
            h.assertTrue(original.get(CEWorldFluids.BUCKET_CONTENTS.get()).hashCode()
                == transmitted.get(CEWorldFluids.BUCKET_CONTENTS.get()).hashCode(), "Equal contents have equal hashes");
            FluidStack copy = FluidUtil.getFluidContained(transmitted).orElseThrow();
            copy.shrink(500);
            h.assertTrue(FluidUtil.getFluidContained(transmitted).orElseThrow().getAmount() == 1000,
                "A mutable fluid copy cannot alter the stored component");
        } finally {
            buffer.release();
        }
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void realDispensersKeepContainerMetalsAndUseLocalPickupTemperature(GameTestHelper h) {
        BlockPos waterPos = h.absolutePos(new BlockPos(3, 4, 3));
        var water = dispenser(h, waterPos, new ItemStack(Items.BUCKET));
        h.getLevel().setBlockAndUpdate(waterPos.east(), Blocks.WATER.defaultBlockState());
        activate(h, waterPos);
        h.assertTrue(water.getItem(0).is(Items.WATER_BUCKET) && h.getLevel().getFluidState(waterPos.east()).isEmpty(),
            "A plain water source still uses the original dispenser behavior");

        BlockPos acidPos = waterPos.south(4);
        var acidDispenser = dispenser(h, acidPos, CEWorldFluids.STAINLESS_BUCKET.toStack());
        h.getLevel().setBlockAndUpdate(acidPos.east(), CEChlorAlkali.CAUSTIC_SODA.get().defaultFluidState().createLegacyBlock());
        activate(h, acidPos);
        FluidStack picked = FluidUtil.getFluidContained(acidDispenser.getItem(0)).orElseThrow();
        h.assertTrue(picked.is(CEChlorAlkali.CAUSTIC_SODA.get())
            && Math.abs(FluidState.kelvin(picked)-FluidState.nominalKelvin(picked.getFluid()))<.5,
            "The stainless dispenser recovers an acid source at the nominal fluid temperature");

        BlockPos pourPos = waterPos.south(8);
        var poured = dispenser(h, pourPos,
            CEWorldFluids.bucket(FluidThermal.at(new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 1000), 363.15)));
        activate(h, pourPos);
        h.assertTrue(poured.getItem(0).is(CEWorldFluids.STAINLESS_BUCKET.get())
            && h.getLevel().getFluidState(pourPos.east()).isSource(), "Pouring retains the stainless container and places one source");
        activate(h, pourPos);
        FluidStack recovered = FluidUtil.getFluidContained(poured.getItem(0)).orElseThrow();
        h.assertTrue(h.getLevel().getFluidState(pourPos.east()).isEmpty()
            && Math.abs(FluidState.kelvin(recovered)-FluidState.nominalKelvin(recovered.getFluid()))<.5,
            "Dispensing and recovering default-state liquid consumes the world source");

        BlockPos wrongPos = waterPos.south(12);
        var iron = dispenser(h, wrongPos, new ItemStack(Items.BUCKET));
        h.getLevel().setBlockAndUpdate(wrongPos.east(), CEChlorAlkali.CAUSTIC_SODA.get().defaultFluidState().createLegacyBlock());
        activate(h, wrongPos);
        int dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(wrongPos).inflate(2)).stream()
            .filter(item -> item.getItem().is(Items.BUCKET)).mapToInt(item -> item.getItem().getCount()).sum();
        h.assertTrue(iron.isEmpty() && dropped == 1 && h.getLevel().getFluidState(wrongPos.east()).isSource(),
            "A wrong iron bucket is ejected once without extracting acid or creating stainless");

        BlockPos stainlessPos = waterPos.south(16);
        var stainless = dispenser(h, stainlessPos, CEWorldFluids.STAINLESS_BUCKET.toStack());
        h.getLevel().setBlockAndUpdate(stainlessPos.east(), CEChlorAlkali.CAUSTIC_SODA.get().defaultFluidState().createLegacyBlock());
        activate(h, stainlessPos);
        h.assertTrue(StainlessBuckets.marked(stainless.getItem(0)) && FluidUtil.getFluidContained(stainless.getItem(0)).orElseThrow().is(CEChlorAlkali.CAUSTIC_SODA.get())
            && h.getLevel().getFluidState(stainlessPos.east()).isEmpty(), "A stainless bucket in a dispenser takes up a base it holds");
        activate(h, stainlessPos);
        h.assertTrue(stainless.getItem(0).is(CEWorldFluids.STAINLESS_BUCKET.get()) && h.getLevel().getFluidState(stainlessPos.east()).isSource(),
            "Pouring it again leaves the stainless bucket");
        h.getLevel().setBlockAndUpdate(stainlessPos.east(), Blocks.AIR.defaultBlockState());
        stainless.setItem(0, StainlessBuckets.mark(new ItemStack(Items.WATER_BUCKET)));
        activate(h, stainlessPos);
        h.assertTrue(stainless.getItem(0).is(CEWorldFluids.STAINLESS_BUCKET.get()) && h.getLevel().getFluidState(stainlessPos.east()).isSource(),
            "Vanilla's water bucket dispensed from stainless leaves the stainless bucket");
        h.succeed();
    }

    private static DispenserBlockEntity dispenser(GameTestHelper h, BlockPos pos, ItemStack stack) {
        h.getLevel().setBlockAndUpdate(pos, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        h.getLevel().setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos.east().below(), Blocks.STONE.defaultBlockState());
        var dispenser = (DispenserBlockEntity) h.getLevel().getBlockEntity(pos);
        dispenser.setItem(0, stack);
        return dispenser;
    }

    private static void activate(GameTestHelper h, BlockPos pos) {
        h.getLevel().getBlockState(pos).tick(h.getLevel(), pos, h.getLevel().getRandom());
    }
}
