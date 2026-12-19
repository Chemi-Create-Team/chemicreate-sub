package net.createkombinat.client;

import net.createkombinat.CreateKombinat;
import net.createkombinat.item.StatefulBuckets;
import net.createkombinat.thermal.FluidState;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid=CreateKombinat.MOD_ID,value=Dist.CLIENT)
public final class FluidStateVisuals {
    public static final ResourceLocation VAPOUR=CreateKombinat.location("block/fluid_state/vapour");
    public static final ModelResourceLocation LIQUID_BUCKET=ModelResourceLocation.standalone(CreateKombinat.location("item/state_liquid_bucket"));
    public static final ModelResourceLocation GAS_BUCKET=ModelResourceLocation.standalone(CreateKombinat.location("item/state_gas_bucket"));
    public static final ModelResourceLocation STAINLESS_BUCKET=ModelResourceLocation.standalone(CreateKombinat.location("item/state_stainless_bucket"));

    private FluidStateVisuals() { }

    public static int tint(FluidStack stack,int original) {
        if(stack.isEmpty())return original;
        double kelvin=FluidState.kelvin(stack);
        boolean gas=FluidState.gas(stack);
        int rgb=original&0xFFFFFF;
        if(gas && stack.is(net.minecraft.world.level.material.Fluids.WATER))rgb=0xEEF4FF;
        if(kelvin>FluidState.AMBIENT_K+5)rgb=blend(rgb,0xFF5841,.76*Math.sqrt(Math.min(1,(kelvin-FluidState.AMBIENT_K-5)/775)));
        if(kelvin<FluidState.AMBIENT_K-5)rgb=blend(rgb,0xF1F9FF,.84*Math.sqrt(Math.min(1,(FluidState.AMBIENT_K-5-kelvin)/(FluidState.AMBIENT_K-5-FluidState.MIN_K))));
        return (gas ? 140 : original>>>24)<<24 | rgb;
    }

    private static int blend(int a,int b,double fraction) {
        int rgb=0;
        for(int shift=0;shift<24;shift+=8) {
            int x=(a>>shift)&255,y=(b>>shift)&255;
            rgb|=(int)Math.round(x+(y-x)*fraction)<<shift;
        }
        return rgb;
    }

    public static ResourceLocation texture(FluidStack stack,ResourceLocation fallback) {
        return FluidState.gas(stack) ? VAPOUR : fallback;
    }

    public static int luminosity(FluidStack stack,int original) {
        return stack.isEmpty() ? original : Math.max(original,(int)((FluidState.kelvin(stack)-573.15)/62.5));
    }

    public static boolean hasRenderingExtension(FluidStack stack) {
        var fluid=stack.getFluid();
        return net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid).getNamespace().equals(CreateKombinat.MOD_ID)
            && !(fluid instanceof net.createkombinat.mixture.MixtureFluid);
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(LIQUID_BUCKET);
        event.register(GAS_BUCKET);
        event.register(STAINLESS_BUCKET);
    }

    @SubscribeEvent
    public static void renderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(net.createkombinat.registry.CEFluidBottles.THROWN_FLUID_BOTTLE.get(),net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
    }

    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Item event) {
        var buckets=net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(item->item instanceof BucketItem bucket
            && (item==net.minecraft.world.item.Items.WATER_BUCKET || net.createkombinat.thermal.FluidIdentity.controlled(bucket.content))).toArray(net.minecraft.world.item.Item[]::new);
        event.register((item,index)->index==1 ? bucketTint(item) : -1,buckets);
        event.register((item,index)->index==0 ? bottleTint(item) : -1,net.createkombinat.registry.CEFluidBottles.FLUID_BOTTLE.get(),net.createkombinat.registry.CEFluidBottles.SPLASH_FLUID_BOTTLE.get());
    }

    /** The fill layer's colour of a filled bucket. */
    public static int bucketTint(net.minecraft.world.item.ItemStack item) {
        if(!(item.getItem() instanceof BucketItem bucket))return -1;
        return fluidTint(StatefulBuckets.contents(item,bucket.content));
    }

    /** The colour a fluid is drawn with in a container's fill layer. */
    public static int fluidTint(FluidStack fluid) {
        if(fluid.isEmpty())return -1;
        var extensions=IClientFluidTypeExtensions.of(fluid.getFluid());
        int base=extensions.getTintColor(fluid);
        return (hasRenderingExtension(fluid) ? base : tint(fluid,base))|0xFF000000;
    }

    /** A fluid bottle's fill; like a stainless bucket, a liquid drawn by its texture alone takes its block's map colour. */
    public static int bottleTint(net.minecraft.world.item.ItemStack item) {
        var fluid=net.createkombinat.item.FluidBottleHandler.contents(item);
        int tint=fluidTint(fluid);
        if(fluid.isEmpty() || (tint&0xFFFFFF)!=0xFFFFFF)return tint;
        var color=fluid.getFluid().defaultFluidState().createLegacyBlock().getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,net.minecraft.core.BlockPos.ZERO);
        return color==net.minecraft.world.level.material.MapColor.NONE ? tint : color.col|0xFF000000;
    }

    /** A stainless bucket's fill; a liquid drawn by its texture alone, such as lava, has no tint and takes its block's map colour. */
    public static int stainlessBucketTint(net.minecraft.world.item.ItemStack item) {
        int tint=bucketTint(item);
        if((tint&0xFFFFFF)!=0xFFFFFF || !(item.getItem() instanceof BucketItem bucket))return tint;
        var color=bucket.content.defaultFluidState().createLegacyBlock().getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,net.minecraft.core.BlockPos.ZERO);
        return color==net.minecraft.world.level.material.MapColor.NONE ? tint : color.col|0xFF000000;
    }
}
