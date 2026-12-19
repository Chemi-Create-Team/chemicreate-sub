package net.createkombinat.client;

import com.simibubi.create.content.schematics.cannon.SchematicannonMenu;
import com.simibubi.create.content.schematics.cannon.SchematicannonScreen;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.utility.CreateLang;
import net.minecraft.resources.ResourceLocation;
import net.createkombinat.CreateKombinat;
import net.createkombinat.assembly.AssemblyPlan;
import net.createkombinat.block.entity.FacilityConstructorBlockEntity;
import net.createkombinat.inventory.FacilityConstructorMenu;
import net.createkombinat.registry.CEAssembly;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = CreateKombinat.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class FacilityConstructorScreen extends SchematicannonScreen {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath("create", "textures/gui/schematics_2.png");
    private static final int BG_V = 77; // the 213x141 strip of Create's schematics_2.png that holds the schematicannon controls
    private final List<Button> kinds = new ArrayList<>();
    private final List<Button> sizes = new ArrayList<>();
    private final List<Button> diameterControls = new ArrayList<>();
    private final List<Button> heights = new ArrayList<>();

    public FacilityConstructorScreen(SchematicannonMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) { event.register(CEAssembly.MENU.get(), FacilityConstructorScreen::new); }
    private FacilityConstructorBlockEntity facility() { return ((FacilityConstructorMenu) menu).facility(); }
    private void select(int button) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button); }

    @Override protected void init() {
        super.init();
        leftPos -= 75;
        for (var child : children()) if (child instanceof AbstractWidget widget) widget.setX(widget.getX() - 75);
        kinds.clear();sizes.clear();heights.clear();diameterControls.clear();
        for (var kind : AssemblyPlan.Kind.values()) {
            kinds.add(addRenderableWidget(Button.builder(Component.translatable("facility.create_kombinat." + kind.id), button -> select(kind.ordinal()))
                .bounds(leftPos + 234, topPos + 22 + kind.ordinal() * 16, 140, 15).build()));
            kinds.getLast().visible = AssemblyPlan.available(kind);
        }
        for (int i = 0; i < AssemblyPlan.sizes(AssemblyPlan.Kind.COOLING_TOWER).size(); i++) {
            int index = i;
            sizes.add(addRenderableWidget(Button.builder(Component.literal(AssemblyPlan.sizes(AssemblyPlan.Kind.COOLING_TOWER).get(i).toString()), button -> select(10 + index))
                .bounds(leftPos + 234 + i * 28, topPos + 119, 26, 20).build()));
        }
        for (int i = 0; i < 2; i++) {
            int index = i;
            diameterControls.add(addRenderableWidget(Button.builder(Component.literal(i == 0 ? "−" : "+"), button -> select(30 + index))
                .bounds(leftPos + 234 + i * 112, topPos + 119, 28, 20).build()));
        }
        for (int i = 0; i < AssemblyPlan.CORE_HEIGHTS.size(); i++) {
            int index = i;
            heights.add(addRenderableWidget(Button.builder(Component.literal(AssemblyPlan.CORE_HEIGHTS.get(i).toString()), button -> select(20 + index))
                .bounds(leftPos + 234 + i * 72, topPos + 158, 68, 20).build()));
        }
    }

    @Override protected void containerTick() {
        super.containerTick();
        var be = facility();
        for (int i = 0; i < kinds.size(); i++) kinds.get(i).active = be.canConfigure() && i != be.kind().ordinal();
        for (int i = 0; i < sizes.size(); i++) {
            var options = AssemblyPlan.sizes(be.kind());
            var button = sizes.get(i);
            button.visible = !be.kind().isCircularTank() && i < options.size();
            if (button.visible) {
                int spacing = 140 / options.size();
                button.setX(leftPos + 234 + i * spacing);button.setWidth(spacing - 2);
                button.setMessage(Component.literal(options.get(i).toString()));
            }
            button.active = be.canConfigure() && i != be.sizeIndex();
        }
        for (int i = 0; i < diameterControls.size(); i++) {
            var button = diameterControls.get(i);
            button.visible = be.kind().isCircularTank();
            button.active = be.canConfigure() && (i == 0 ? be.sizeIndex() > 0 : be.sizeIndex() < AssemblyPlan.sizes(be.kind()).size() - 1);
        }
        for (int i = 0; i < heights.size(); i++) {
            heights.get(i).visible = be.kind().isCircularTank();
            heights.get(i).setMessage(Component.literal(be.kind().heights().get(i).toString()));
            heights.get(i).active = be.canConfigure() && i != be.heightIndex();
        }
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        var be = facility();
        int inventoryY = topPos + AllGuiTextures.SCHEMATICANNON_TOP.getHeight() + AllGuiTextures.SCHEMATICANNON_BOTTOM.getHeight() + 2;
        renderPlayerInventory(graphics, getLeftOfCentered(AllGuiTextures.PLAYER_INVENTORY.getWidth()), inventoryY);
        renderBackground(graphics);
        AllGuiTextures.SCHEMATIC_TITLE.render(graphics, leftPos, topPos - 2);
        renderPrintingProgress(graphics, leftPos, topPos, be.schematicProgress);
        renderFuelBar(graphics, leftPos, topPos, (float) be.remainingFuel / Math.max(1, be.getShotsPerGunpowder()));
        renderChecklistPrinterProgress(graphics, leftPos, topPos, be.bookPrintingProgress);
        graphics.drawString(font, title, leftPos + (213 - font.width(title)) / 2, topPos + 2, 0x505050, false);
        Component status = CreateLang.translateDirect("schematicannon.status." + be.statusMsg);
        graphics.drawString(font, status, leftPos + 103 - font.width(status) / 2, topPos + 53, 0xDDDFFF, false);
        if (be.missingItem != null) graphics.renderItem(be.missingItem, leftPos + 128, topPos + 49);
        int x = leftPos + 224, y = topPos;
        graphics.fill(x, y, x + 160, y + 218, 0xFF373532);
        graphics.fill(x + 1, y + 1, x + 159, y + 217, 0xFFDBD6C9);
        graphics.fill(x + 3, y + 3, x + 157, y + 215, 0xFFB8B4A8);
        graphics.drawString(font, Component.translatable("menu.create_kombinat.facility_constructor.facility"), x + 10, y + 10, 0x383830, false);
        String label = be.kind().isCircularTank() ? "basin_diameter" : "width";
        graphics.drawString(font, Component.translatable("menu.create_kombinat.facility_constructor." + label, be.selectedSize()), x + 10, y + 104, 0x383830, false);
        if (be.kind().isCircularTank()) {
            graphics.drawCenteredString(font, Component.literal(Integer.toString(be.selectedSize())), x + 80, y + 125, 0xFFFFFF);
            graphics.drawString(font, Component.translatable("menu.create_kombinat.facility_constructor.basin_height", be.planHeight()), x + 10, y + 145, 0x383830, false);
        }
        var dimensions = be.dimensions();
        graphics.drawString(font, Component.translatable("menu.create_kombinat.facility_constructor.dimensions", dimensions.width(), dimensions.depth(), dimensions.height()), x + 10, y + 187, 0x383830, false);
        graphics.drawString(font, Component.translatable("menu.create_kombinat.facility_constructor." + (be.canConfigure() ? "preview" : "stop_to_configure")), x + 10, y + 202, 0x383830, false);
    }

    /** Create's own control strip, with its two item-slot squares (x 9-36 and 165-197, y 45-87) replaced by its plain background dither. */
    private void renderBackground(GuiGraphics graphics) {
        blitStrip(graphics, 0, 0, 213, 45);
        blitStrip(graphics, 0, 45, 9, 42);
        blitStrip(graphics, 36, 45, 129, 42);
        blitStrip(graphics, 197, 45, 16, 42);
        blitStrip(graphics, 0, 87, 213, 54);
        for (int[] hole : new int[][] {{9, 36}, {165, 197}}) {
            graphics.enableScissor(leftPos + hole[0], topPos + 45, leftPos + hole[1], topPos + 87);
            for (int y = 44; y < 87; y += 4) for (int x = hole[0] - hole[0] % 4; x < hole[1]; x += 4)
                graphics.blit(BACKGROUND, leftPos + x, topPos + y, 4, 4, 40, BG_V + 45, 4, 4, 256, 256);
            graphics.disableScissor();
        }
    }

    private void blitStrip(GuiGraphics graphics, int x, int y, int w, int h) {
        graphics.blit(BACKGROUND, leftPos + x, topPos + y, w, h, x, BG_V + y, w, h, 256, 256);
    }

    @Override protected void renderBlueprintHighlight(GuiGraphics graphics, int x, int y) { }
    @Override public List<Rect2i> getExtraAreas() { return List.of(new Rect2i(leftPos + 224, topPos, 160, 218)); }
}
