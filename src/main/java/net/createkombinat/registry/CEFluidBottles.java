package net.createkombinat.registry;

import java.util.function.Supplier;
import com.simibubi.create.AllItems;
import net.createkombinat.CreateKombinat;
import net.createkombinat.item.FluidBottleHandler;
import net.createkombinat.item.FluidBottleItem;
import net.createkombinat.item.SplashFluidBottleItem;
import net.createkombinat.item.ThrownFluidBottle;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.brewing.IBrewingRecipe;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A glass bottle takes 250 mB of any fluid that has no bottle of its own, and gives it back as a glass bottle. */
public final class CEFluidBottles {
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,CreateKombinat.MOD_ID);
    public static final Supplier<DataComponentType<SimpleFluidContent>> CONTENTS=COMPONENTS.register("fluid_bottle_contents",()->DataComponentType.<SimpleFluidContent>builder()
        .persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());
    public static final DeferredItem<FluidBottleItem> FLUID_BOTTLE=ITEMS.register("fluid_bottle",()->new FluidBottleItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SplashFluidBottleItem> SPLASH_FLUID_BOTTLE=ITEMS.register("splash_fluid_bottle",()->new SplashFluidBottleItem(new Item.Properties().stacksTo(16)));
    private static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,CreateKombinat.MOD_ID);
    public static final Supplier<EntityType<ThrownFluidBottle>> THROWN_FLUID_BOTTLE=ENTITIES.register("splash_fluid_bottle",()->EntityType.Builder.<ThrownFluidBottle>of(ThrownFluidBottle::new,MobCategory.MISC)
        .sized(.25F,.25F).clientTrackingRange(4).updateInterval(10).build("splash_fluid_bottle"));

    private CEFluidBottles() { }
    public static void register(IEventBus bus) {
        ITEMS.register(bus);COMPONENTS.register(bus);ENTITIES.register(bus);
        bus.addListener(CEFluidBottles::capabilities);
        bus.addListener((FMLCommonSetupEvent event)->event.enqueueWork(()->DispenserBlock.registerProjectileBehavior(SPLASH_FLUID_BOTTLE.get())));
        NeoForge.EVENT_BUS.addListener(CEFluidBottles::brewing);
    }
    /** As with a potion, gunpowder in a brewing stand turns a fluid bottle into a splash one. */
    private static void brewing(RegisterBrewingRecipesEvent event) {
        event.getBuilder().addRecipe(new IBrewingRecipe() {
            @Override public boolean isInput(ItemStack input) { return input.is(FLUID_BOTTLE.get()); }
            @Override public boolean isIngredient(ItemStack ingredient) { return ingredient.is(Items.GUNPOWDER); }
            @Override public ItemStack getOutput(ItemStack input,ItemStack ingredient) {
                return isInput(input) && isIngredient(ingredient) ? input.transmuteCopy(SPLASH_FLUID_BOTTLE.get(),1) : ItemStack.EMPTY;
            }
        });
    }
    public static void display(CreativeModeTab.Output output) {
        for (var fluid : BuiltInRegistries.FLUID) {
            if (!fluid.isSource(fluid.defaultFluidState())) continue;
            var handler = new FluidBottleHandler(new ItemStack(Items.GLASS_BOTTLE));
            if (handler.fill(new FluidStack(fluid, FluidBottleHandler.CAPACITY), FluidAction.EXECUTE) == 0) continue;
            var bottle = handler.getContainer();
            output.accept(bottle);
            if (bottle.is(FLUID_BOTTLE.get()))
                output.accept(bottle.transmuteCopy(SPLASH_FLUID_BOTTLE.get(), 1));
        }
        output.accept(AllItems.BUILDERS_TEA.get());
        BuiltInRegistries.POTION.holders().forEach(potion -> {
            output.accept(PotionContents.createItemStack(Items.POTION, potion));
            output.accept(PotionContents.createItemStack(Items.SPLASH_POTION, potion));
        });
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM,(stack,context)->new FluidBottleHandler(stack),FLUID_BOTTLE.get(),Items.GLASS_BOTTLE);
    }
}
