package net.createkombinat.client;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ChemicalReadout;
import net.createkombinat.chemistry.FluidChemicalRegistry;
import net.createkombinat.chemistry.FluidItemChemistry;
import net.createkombinat.mixture.MixtureGoggleHelper;
import net.createkombinat.mixture.MixtureHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid = CreateKombinat.MOD_ID, value = Dist.CLIENT)
public final class FluidItemTooltips {
    private FluidItemTooltips() { }

    @SubscribeEvent
    public static void formulas(ItemTooltipEvent event) {
        var fluids = FluidItemChemistry.contents(event.getItemStack());
        var lines = new ArrayList<>(FluidItemChemistry.formulaLines(fluids));
        for (var fluid : fluids) lines.add(net.createkombinat.thermal.FluidState.describe(fluid));
        if (lines.isEmpty()) {
            var model = MoleculeStructures.forItem(event.getItemStack());
            if (model != null) lines.add(Component.translatable(ChemicalReadout.KEY + "item_formula", model.formula()).withStyle(ChatFormatting.AQUA));
        }
        if (!lines.isEmpty()) event.getToolTip().addAll(Math.min(1, event.getToolTip().size()), lines);
    }

    public static List<Component> describeFluid(FluidStack stack) {
        var fluid = FluidItemChemistry.normalize(stack);
        var lines = new ArrayList<>(FluidItemChemistry.formulaLines(fluid));
        if (fluid.isEmpty()) return lines;
        lines.add(net.createkombinat.thermal.FluidState.describe(fluid));
        if (MixtureHelper.isMixture(fluid)) {
            try { lines.addAll(MixtureGoggleHelper.describe(fluid)); }
            catch (IllegalArgumentException ignored) { }
            return lines;
        }
        var info = FluidChemicalRegistry.base(fluid.getFluid());
        if (info != null && info.aqueous()) lines.add(Component.translatable(ChemicalReadout.KEY + "composition", info.formula()).withStyle(ChatFormatting.GRAY));
        if (info != null && !info.compositionKey().isEmpty())
            lines.add(Component.translatable(ChemicalReadout.KEY + "composition." + info.compositionKey()).withStyle(ChatFormatting.GRAY));
        var model = info != null && !info.aqueous() ? MoleculeStructures.forFluid(fluid) : null;
        if (model != null && model.repeatUnit().isEmpty()) {
            var counts = new TreeMap<String, Integer>();
            for (var atom : model.spatial().atoms()) counts.merge(atom.element(), 1, Integer::sum);
            var elements = counts.entrySet().stream().map(entry -> entry.getKey() + " ×" + entry.getValue()).toList();
            lines.add(Component.translatable(ChemicalReadout.KEY + "composition", String.join(" · ", elements)).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
