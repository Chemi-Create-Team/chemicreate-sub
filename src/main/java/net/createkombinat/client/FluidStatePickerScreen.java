package net.createkombinat.client;

import net.createkombinat.CreateKombinat;
import net.createkombinat.item.StatefulBuckets;
import net.createkombinat.item.FluidBottleHandler;
import net.createkombinat.registry.CEFluidBottles;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.createkombinat.registry.CEWorldFluids;
import net.createkombinat.thermal.FluidState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.lwjgl.glfw.GLFW;

/** Creative-only picker: one container per substance, with its temperature and pressure chosen here. 2026-11-24 user-designated exception to the no-custom-GUI rule. */
public final class FluidStatePickerScreen extends Screen {
    public static final String TEXT = "gui." + CreateKombinat.MOD_ID + ".fluid_state.";
    private static final int SLIDER_WIDTH = 244;
    private static final double MAX_KELVIN = 1500, KEY_STEP = .01;
    private final CreativeModeInventoryScreen parent;
    private final Runnable restoreCatalogue;
    private final ItemStack bucket;
    private final FluidStack nominal;
    private double kelvin, pascal;
    private ItemStack preview;
    private Component phase;

    private FluidStatePickerScreen(CreativeModeInventoryScreen parent, ItemStack bucket, FluidStack contents, Runnable restoreCatalogue) {
        super(Component.translatable(TEXT + "title"));
        this.parent = parent;
        this.restoreCatalogue = restoreCatalogue;
        this.bucket = bucket;
        nominal = contents;
        kelvin = FluidState.kelvin(contents);
        pascal = FluidState.pascal(contents);
        updatePreview();
    }

    public static boolean canConfigure(ItemStack stack) {
        return contents(stack) != null;
    }

    private static FluidStack contents(ItemStack stack) {
        if (stack.is(CEFluidBottles.FLUID_BOTTLE.get())) {
            var fluid = FluidBottleHandler.contents(stack);
            return fluid.isEmpty() || net.createkombinat.mixture.MixtureHelper.isMixture(fluid) || net.createkombinat.thermal.TwoPhase.is(fluid) ? null : fluid;
        }
        if (!(stack.getItem() instanceof BucketItem item) || item.content == Fluids.EMPTY
            || item != Items.WATER_BUCKET && item != com.jesz.createdieselgenerators.CDGFluids.CRUDE_OIL.getBucket().get()
                && !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(CreateKombinat.MOD_ID)) return null;
        var contents = StatefulBuckets.contents(stack, item.content);
        return net.createkombinat.mixture.MixtureHelper.isMixture(contents) || net.createkombinat.thermal.TwoPhase.is(contents) ? null : contents;
    }

    public static boolean open(CreativeModeInventoryScreen screen, ItemStack stack, Runnable restoreCatalogue) {
        var contents = contents(stack);
        if (contents == null) return false;
        Minecraft.getInstance().setScreen(new FluidStatePickerScreen(screen, stack, contents, restoreCatalogue));
        return true;
    }

    @Override protected void init() {
        int x = width / 2 - SLIDER_WIDTH / 2, y = height / 2 - 40;
        addRenderableWidget(new StateSlider(x, y, true));
        addRenderableWidget(new StateSlider(x, y + 24, false));
        addRenderableWidget(Button.builder(Component.translatable(TEXT + "give"), button -> give()).bounds(x, y + 78, 120, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose()).bounds(x + 124, y + 78, 120, 20).build());
    }

    private void updatePreview() {
        var fluid = FluidState.with(nominal, kelvin, pascal);
        preview = bucket.copyWithCount(1);
        if (preview.is(CEFluidBottles.FLUID_BOTTLE.get())) {
            preview.set(CEFluidBottles.CONTENTS.get(), SimpleFluidContent.copyOf(fluid));
        } else {
            preview.remove(CEWorldFluids.BUCKET_CONTENTS.get());
            StatefulBuckets.write(fluid, preview);
        }
        phase = Component.translatable(TEXT + "phase", FluidState.phaseName(fluid));
    }

    private void give() {
        onClose();
        if (minecraft.screen == parent) parent.getMenu().setCarried(preview.copy());
    }

    @Override public void onClose() {
        minecraft.setScreen(parent);
        if (minecraft.screen == parent) restoreCatalogue.run();
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = width / 2;
        int y = height / 2 - 40;
        graphics.drawCenteredString(font, title, x, y - 28, 0xFFFFFFFF);
        graphics.drawCenteredString(font, nominal.getHoverName(), x, y - 16, 0xFFFFD27F);
        int phaseLeft = x - (font.width(phase) + 22) / 2;
        graphics.renderItem(preview, phaseLeft, y + 50);
        graphics.drawString(font, phase, phaseLeft + 22, y + 54, 0xFFFFFFFF);
    }

    @Override public boolean isPauseScreen() { return false; }

    /** Temperature is linear from the lowest kelvin to MAX_KELVIN, pressure logarithmic over the whole range, both in whole units. */
    public static double kelvinAt(double value) { return Math.round(FluidState.MIN_K + value * (MAX_KELVIN - FluidState.MIN_K)); }

    public static double pascalAt(double value) { return Math.round(FluidState.MIN_PA * Math.pow(FluidState.MAX_PA / FluidState.MIN_PA, value)); }

    public static double valueOfKelvin(double kelvin) { return Mth.clamp((kelvin - FluidState.MIN_K) / (MAX_KELVIN - FluidState.MIN_K), 0, 1); }

    public static double valueOfPascal(double pascal) { return Mth.clamp(Math.log(pascal / FluidState.MIN_PA) / Math.log(FluidState.MAX_PA / FluidState.MIN_PA), 0, 1); }

    private final class StateSlider extends AbstractSliderButton {
        private final boolean heat;

        StateSlider(int x, int y, boolean heat) {
            super(x, y, SLIDER_WIDTH, 20, Component.empty(), heat ? valueOfKelvin(kelvin) : valueOfPascal(pascal));
            this.heat = heat;
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(Component.translatable(TEXT + (heat ? "temperature" : "pressure"),
                heat ? FluidState.temperatureText(kelvinAt(value)) : FluidState.pressureText(pascalAt(value))));
        }

        @Override protected void applyValue() {
            if (heat) kelvin = kelvinAt(value);
            else pascal = pascalAt(value);
            updatePreview();
        }

        @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
            if (key != GLFW.GLFW_KEY_LEFT && key != GLFW.GLFW_KEY_RIGHT) return super.keyPressed(key, scanCode, modifiers);
            value = Mth.clamp(value + (key == GLFW.GLFW_KEY_LEFT ? -KEY_STEP : KEY_STEP), 0, 1);
            applyValue();
            updateMessage();
            return true;
        }
    }
}
