package net.createplant.client;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.createplant.CreatePlant;
import net.createplant.block.entity.ProductionMonitor;
import net.createplant.block.entity.StirredTankBlockEntity;
import net.createplant.chemistry.FluidChemicalRegistry;
import net.createplant.mixture.MixtureHelper;
import net.createplant.thermal.FluidState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The engineer goggles' layout (docs/goggle-tooltip.md): line one says "running" or "stopped: the first thing to fix", then the stock in one
 * place, the environment and the equipment. Formulas stand alone until Shift, which also shows exact millibuckets and the structure size.
 */
public final class GoggleSpec {
    private static final String K = "goggle_spec." + CreatePlant.MOD_ID + ".";
    private static final int LISTED = 5;
    /** Create's goggle icon takes the first four columns (the mixin adds them to the first line); the spec's two-space steps come after them. */
    private static final String INDENT = "      ";

    private GoggleSpec() { }

    // ---- numbers and names ---------------------------------------------------------------------------------------------------------

    /** 0-999 mB as they are, 1,000-9,999 mB in buckets to one decimal without a trailing .0, from 10,000 mB whole buckets with commas; Shift gives mB. */
    public static String amount(long mb, boolean shift) {
        if (shift || mb < 1000) return String.format(Locale.ROOT, "%,d mB", mb);
        return bucketsOf(mb) + " B";
    }

    private static String bucketsOf(long mb) {
        if (mb >= 10_000) return String.format(Locale.ROOT, "%,d", Math.round(mb / 1000d));
        var text = String.format(Locale.ROOT, "%.1f", mb / 1000d);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /** One decimal; a trace under 0.1% is "&lt;0.1%" rather than "0.0%". */
    public static String percent(long part, long total) {
        double share = total <= 0 ? 0 : part * 100d / total;
        return part > 0 && share < 0.05 ? "<0.1%" : String.format(Locale.ROOT, "%.1f%%", share);
    }

    /** The formula alone, or the name with the formula in brackets under Shift. */
    public static String name(FluidStack fluid, boolean shift) {
        var info = FluidChemicalRegistry.of(fluid);
        var formula = info == null || info.formula().equals("…") ? "" : info.formula();
        if (formula.isEmpty()) return fluid.getHoverName().getString();
        return shift ? fluid.getHoverName().getString() + " (" + formula + ")" : formula;
    }

    private static MutableComponent label(String text) { return Component.literal(text).withStyle(ChatFormatting.GRAY); }

    private static MutableComponent white(String text) { return Component.literal(text).withStyle(ChatFormatting.WHITE); }

    private static MutableComponent line(String label, MutableComponent... values) {
        var line = Component.literal(INDENT).append(label(label + ": "));
        for (var value : values) line.append(value);
        return line;
    }

    private static MutableComponent bar() { return label(" | "); }

    // ---- the stock -----------------------------------------------------------------------------------------------------------------

    /** "Stock: 8 / 144 B (H2SO4)"; under Shift in mB with the fluid listed below; a mixture lists its components by share. */
    public static void stock(List<Component> lines, List<FluidStack> parts, long capacity, boolean shift) {
        stock(lines, parts, capacity, shift, false);
    }

    private static void stock(List<Component> lines, List<FluidStack> parts, long capacity, boolean shift, boolean all) {
        var present = parts.stream().filter(part -> !part.isEmpty()).toList();
        long total = present.stream().mapToLong(FluidStack::getAmount).sum();
        var title = Component.translatable(K + "stock").getString();
        var head = (lines.isEmpty() ? Component.empty().append(label(title + ": ")) : line(title)).append(count(total, capacity, shift || all));
        var merged = merge(present, all);
        if (merged.size() == 1 && !shift && !all) head.append(label(" (")).append(white(name(merged.getFirst(), false))).append(label(")"));
        lines.add(head);
        if (total <= 0 || merged.size() == 1 && !shift && !all) return;
        int shown = shift || all ? merged.size() : Math.min(LISTED, merged.size());
        for (int i = 0; i < shown; i++) {
            var part = merged.get(i);
            var row = Component.literal(INDENT + "  ").append(white(name(part, shift || all)));
            if (all && FluidState.gas(part)) row.append(label(" [")).append(FluidState.phaseName(part).copy().withStyle(ChatFormatting.GRAY)).append(label("]"));
            row.append(label(": "));
            if (shift || all) row.append(white(amount(part.getAmount(), true)));
            if (shift || !all) row.append(label(shift ? " (" + percent(part.getAmount(), total) + ")" : percent(part.getAmount(), total)));
            lines.add(row);
        }
        if (shown < merged.size()) lines.add(Component.literal(INDENT + "  ").append(Component.translatable(K + "more", merged.size() - shown)).withStyle(ChatFormatting.DARK_GRAY));
    }

    /** The fluids of the parts with a mixture opened into its components, those of one fluid (and phase, when {@code all}) added up, the largest first. */
    private static List<FluidStack> merge(List<FluidStack> present, boolean all) {
        var components = new ArrayList<FluidStack>();
        for (var part : present) {
            if (MixtureHelper.composite(part)) components.addAll(MixtureHelper.components(part));
            else components.add(part);
        }
        var merged = new ArrayList<FluidStack>();
        for (var part : components) {
            boolean gas = all && FluidState.gas(part);
            var same = merged.stream().filter(seen -> seen.getFluid().isSame(part.getFluid()) && (!all || FluidState.gas(seen) == gas)).findFirst();
            if (same.isPresent()) same.get().grow(part.getAmount());
            else merged.add(part.copy());
        }
        merged.sort(Comparator.comparingInt(FluidStack::getAmount).reversed());
        return merged;
    }

    /** The amount over the capacity, both in the same unit: buckets from a bucket of content, else mB; Shift always gives mB. */
    private static MutableComponent count(long amount, long capacity, boolean shift) {
        if (capacity <= 0) return white(amount(amount, shift));
        if (shift) return white(amount(amount, true)).append(label(" / " + amount(capacity, true)));
        if (amount < 1000) return white(String.format(Locale.ROOT, "%,d", amount)).append(label(String.format(Locale.ROOT, " / %,d mB", capacity)));
        return white(bucketsOf(amount)).append(label(" / " + bucketsOf(capacity) + " B"));
    }

    /** "Running" for a machine that is mid-process, or null. */
    public static Component running(net.minecraft.world.level.block.entity.BlockEntity owner) {
        boolean running = owner instanceof net.createplant.block.entity.ReactionTowerBlockEntity tower ? tower.status().equals("running")
            : owner instanceof net.createplant.block.entity.ReactorMachineBlockEntity machine && machine.formed() && machine.running();
        return running ? Component.translatable(K + "running").withStyle(ChatFormatting.GREEN) : null;
    }

    /** A storage-only tank or a gas store: the stock and nothing about reactions. */
    public static void storage(List<Component> lines, List<FluidStack> parts, long capacity, boolean shift) {
        lines.clear();
        stock(lines, parts, capacity, shift);
    }

    // ---- status words ---------------------------------------------------------------------------------------------------------

    private enum Reason { HATCH, DRAIN, MAINTENANCE, OUTPUT, FEED, RECIPE, POWER, HEAT, PRESSURE, OTHER }

    /** The kind of stop a machine's status word means; anything else is shown with its own text. */
    private static Reason classify(String status) {
        return switch (status) {
            case "fouled", "blocked", "frozen" -> Reason.MAINTENANCE;
            case "hatch", "lid" -> Reason.HATCH;
            case "output", "gas_output", "gas_full", "products_full" -> Reason.OUTPUT;
            case "feed", "no_feed", "idle", "input" -> Reason.FEED;
            case "materials", "mixed" -> Reason.RECIPE;
            case "speed", "no_speed", "power", "no_power", "energy" -> Reason.POWER;
            case "heat", "heat_required", "preheat" -> Reason.HEAT;
            case "pressure" -> Reason.PRESSURE;
            default -> Reason.OTHER;
        };
    }

    /** A machine status's own text under the first key that has a translation, else the word itself with its underscores opened. */
    private static Component statusText(String status, String... prefixes) {
        for (var prefix : prefixes) if (Language.getInstance().has(prefix + status)) return Component.translatable(prefix + status);
        return Component.literal(status.replace('_', ' '));
    }

    private static boolean heated(StirredTankBlockEntity vessel) { return vessel.currentBurnerHeat().isAtLeast(BlazeBurnerBlock.HeatLevel.KINDLED); }

    private static MutableComponent reasonText(Reason reason, Component other, boolean superheat) {
        return switch (reason) {
            case POWER -> Component.translatable(K + "reason.power", 32);
            case HEAT -> Component.translatable(K + "reason.heat", Component.translatable(K + "temperature." + (superheat ? "superheated" : "hot")));
            case PRESSURE -> Component.translatable(K + "reason.pressure", Component.translatable(K + "pressure.high"));
            case OTHER -> other.copy();
            default -> Component.translatable(K + "reason." + reason.name().toLowerCase(Locale.ROOT));
        };
    }

    /** Line one, and under it the target reaction of a stopped machine that has one. */
    private static void header(List<Component> lines, Component equation, int percent, Reason reason, Component other, boolean superheat) {
        if (reason == null) {
            var head = Component.translatable(K + "running").withStyle(ChatFormatting.GREEN);
            if (equation != null) head.append(label(": ")).append(equation.copy().withStyle(ChatFormatting.WHITE));
            if (percent >= 0) head.append(label(" (" + percent + "%)"));
            lines.add(head);
            return;
        }
        lines.add(Component.translatable(K + "stopped").withStyle(ChatFormatting.GOLD).append(label(": ")).append(reasonText(reason, other, superheat).withStyle(ChatFormatting.GOLD)));
        if (equation != null) lines.add(line(Component.translatable(K + "target").getString(), equation.copy().withStyle(ChatFormatting.WHITE)));
    }

    /** "A + B → C + D" from the formulas of fluid stacks. */
    public static Component equation(List<FluidStack> in, List<FluidStack> out) {
        return Component.literal(String.join(" + ", in.stream().map(GoggleSpec::formula).toList()) + " → " + String.join(" + ", out.stream().map(GoggleSpec::formula).toList()));
    }

    static String formula(FluidStack fluid) {
        var info = FluidChemicalRegistry.of(fluid);
        return info == null || info.formula().equals("…") ? fluid.getHoverName().getString() : info.formula();
    }

    // ---- the unified readout -------------------------------------------------------------------------------------------------------

    /** A machine that gives the goggles one readout; every cell of its multiblock answers with its controller's (see {@link #source}). */
    public interface Source { Readout readout(); }

    /** The shared status words: what a machine is doing, in one vocabulary and colour. */
    private enum State {
        RUNNING("running", ChatFormatting.GREEN), WAITING("waiting", ChatFormatting.YELLOW), STOPPED("stopped", ChatFormatting.GOLD);
        private final String key;
        private final ChatFormatting colour;
        State(String key, ChatFormatting colour) { this.key = key; this.colour = colour; }
    }

    /** One tank in its fixed place: its parts (all listed when {@code all}), its capacity in mB (0 = unbounded) and the fluid it is meant for while it is empty. */
    public record Slot(Component label, List<FluidStack> parts, long capacity, FluidStack hint, boolean all) {
        public static Slot of(Component label, FluidStack fluid, long capacity, FluidStack hint) { return new Slot(label, List.of(fluid), capacity, hint, false); }
    }

    /**
     * What every machine reports: status (a machine's status word, classified into the shared states) and the process under way; the tanks; the measured
     * temperature and absolute pressure in kelvin and pascal (NaN when the machine has none) with the range its process needs; the equipment; and the machine whose
     * production meter gives the throughput and the hint. A value a machine does not have is shown as "--", never left out.
     */
    public record Readout(boolean running, String status, Component statusText, boolean superheat, Component process, int percent, List<Slot> tanks, List<Component> items,
        double kelvin, double pascal, Component needKelvin, Component needPascal, Component equipment, Component structure, BlockEntity meter) { }

    /** The readout source for an owner, or null when the owner gives none (a plain storage vessel, a heat exchanger, a pipe...). */
    public static Source source(BlockEntity owner) {
        if (owner instanceof net.createplant.block.entity.ColumnRingBlockEntity ring && ring.storey() != null) owner = ring.storey();
        if (owner instanceof net.createplant.block.entity.StackedReactorBlockEntity stack && stack.bottomStorey() != null) owner = stack.bottomStorey();
        if (owner instanceof net.createplant.block.entity.ReactorMachineBlockEntity machine && (machine.exchanger() != null
            || machine.module() == net.createplant.chemistry.ReactorModule.PREHEATER || machine.horizontal() || plain(machine))) return null;
        return owner instanceof Source source ? source : null;
    }

    private static boolean plain(net.createplant.block.entity.ReactorMachineBlockEntity machine) {
        return machine instanceof StirredTankBlockEntity vessel && vessel.module() == net.createplant.chemistry.ReactorModule.NONE && !vessel.running() && !vessel.status().equals("heat");
    }

    /** The same lines whatever the state: status, process, one line per tank, conditions, equipment, throughput and hint. */
    public static void render(List<Component> lines, Readout readout, boolean shift) {
        lines.clear();
        var reason = readout.running() ? null : classify(readout.status());
        var state = readout.running() ? State.RUNNING : reason == Reason.FEED ? State.WAITING : State.STOPPED;
        var head = Component.translatable(K + state.key).withStyle(state.colour);
        if (reason != null) head.append(label(": ")).append(reasonText(reason, readout.statusText(), readout.superheat()).withStyle(state.colour));
        lines.add(head);
        var process = line(Component.translatable(K + "process").getString(), readout.process() == null ? dash() : readout.process().copy().withStyle(ChatFormatting.WHITE));
        if (readout.running() && readout.percent() >= 0) process.append(label(" (" + readout.percent() + "%)"));
        lines.add(process);
        for (var slot : readout.tanks()) slot(lines, slot, shift);
        if (readout.items() != null) {
            var items = line(Component.translatable(K + "items").getString());
            if (readout.items().isEmpty()) items.append(dash());
            for (int i = 0; i < readout.items().size(); i++) items.append(i == 0 ? Component.empty() : label(" · ")).append(readout.items().get(i));
            lines.add(items);
        }
        lines.add(line(Component.translatable(K + "conditions").getString(), measured(readout.kelvin(), FluidState.temperatureText(readout.kelvin()), readout.needKelvin()), bar(),
            measured(readout.pascal(), FluidState.pressureText(readout.pascal()), readout.needPascal())));
        var equipment = line(Component.translatable(K + "equipment").getString(), readout.equipment() == null ? dash() : readout.equipment().copy());
        if (shift && readout.structure() != null) equipment.append(bar()).append(readout.structure().copy().withStyle(ChatFormatting.WHITE));
        lines.add(equipment);
        var meter = ProductionMonitor.of(readout.meter());
        var rates = line(Component.translatable(K + "throughput").getString());
        boolean any = false;
        if (meter != null) for (var output : ProductionMonitor.Output.values()) {
            var rate = meter.read(output);
            if (rate == null) continue;
            rates.append(any ? label(" · ") : Component.empty()).append(Component.translatable(K + "rate." + output.name().toLowerCase(Locale.ROOT),
                rate.current() < 0 ? Component.translatable("production." + CreatePlant.MOD_ID + ".measuring") : Component.literal(rateText(rate.current())), rateText(rate.maximum())).withStyle(ChatFormatting.WHITE));
            any = true;
        }
        lines.add(any ? rates : rates.append(dash()));
        var hint = line(Component.translatable(K + "hint").getString());
        lines.add(meter == null || meter.limit().isEmpty() ? hint.append(dash()) : hint.append(Component.translatable("production." + CreatePlant.MOD_ID + ".limit." + meter.limit()).withStyle(ChatFormatting.WHITE)));
    }

    private static MutableComponent dash() { return white("--"); }

    private static String rateText(double value) { return String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", ""); }

    /** A measured value with the range its process needs in brackets, or "--". */
    private static MutableComponent measured(double value, Component text, Component need) {
        if (Double.isNaN(value)) return dash();
        var shown = Component.empty().append(text.copy().withStyle(ChatFormatting.WHITE));
        return need == null ? shown : shown.append(label(" ")).append(need.copy().withStyle(ChatFormatting.GRAY));
    }

    /** One tank's line: the amount and capacity in the same unit, then what it holds; a mixture's parts under Shift. */
    private static void slot(List<Component> lines, Slot slot, boolean shift) {
        var present = slot.parts().stream().filter(part -> !part.isEmpty()).toList();
        long total = present.stream().mapToLong(FluidStack::getAmount).sum();
        var merged = merge(present, slot.all());
        var head = Component.literal(INDENT).append(slot.label().copy().withStyle(ChatFormatting.GRAY)).append(label(": ")).append(count(total, slot.capacity(), shift || slot.all()));
        if (!shift && !slot.all()) {
            var names = merged.isEmpty() ? (slot.hint().isEmpty() ? null : label(name(slot.hint(), false)))
                : white(String.join(" + ", merged.stream().limit(3).map(part -> name(part, false)).toList()) + (merged.size() > 3 ? " …" : ""));
            if (names != null) head.append(label(" (")).append(names).append(label(")"));
        }
        lines.add(head);
        if (total <= 0 || !shift && !slot.all()) return;
        for (var part : merged) {
            var row = Component.literal(INDENT + "  ").append(white(name(part, true)));
            if (slot.all() && FluidState.gas(part)) row.append(label(" [")).append(FluidState.phaseName(part).copy().withStyle(ChatFormatting.GRAY)).append(label("]"));
            lines.add(row.append(label(": ")).append(white(amount(part.getAmount(), true))).append(shift && !slot.all() ? label(" (" + percent(part.getAmount(), total) + ")") : Component.empty()));
        }
    }

    private static Slot slot(String key, FluidStack fluid, long capacity) { return Slot.of(Component.translatable(K + "slot." + key), fluid, capacity, FluidStack.EMPTY); }

    private static Slot slot(String key, int number, FluidStack fluid, long capacity, FluidStack hint) { return Slot.of(Component.translatable(K + "slot." + key, number), fluid, capacity, hint); }

    private static Component hatch(boolean problem, String key) { return Component.translatable(K + "hatch." + key).withStyle(problem ? ChatFormatting.GOLD : ChatFormatting.WHITE); }

    private static MutableComponent joined(Component first, Component second) { return Component.empty().append(first).append(label(" · ")).append(second); }

    private static MutableComponent drive(net.createplant.block.entity.ReactorMachineBlockEntity machine, Reason reason) {
        return Component.translatable(K + "drive", Math.round(Math.abs(machine.rotationSpeed()))).withStyle(reason == Reason.POWER ? ChatFormatting.GOLD : ChatFormatting.WHITE);
    }

    public static Readout tower(net.createplant.block.entity.ReactionTowerBlockEntity tower) {
        var status = tower.status();
        var recipe = tower.shownRecipe();
        boolean running = status.equals("running");
        var reason = running ? Reason.OTHER : classify(status);
        var tanks = new ArrayList<Slot>();
        for (int bank = 0; bank < 4; bank++) tanks.add(slot(bank < 2 ? "in" : "out", bank % 2 + 1, tower.contents(bank), tower.contentsCapacity(bank), tower.expected(bank)));
        var heater = Component.translatable(K + "heater", FluidState.temperatureText(tower.heaterKelvin()).getString()).withStyle(reason == Reason.HEAT ? ChatFormatting.GOLD : ChatFormatting.WHITE);
        if (recipe != null && recipe.requiredHeat() != com.simibubi.create.content.processing.recipe.HeatCondition.NONE)
            heater.append(label(" ")).append(Component.translatable(K + "need.min", FluidState.temperatureText(recipe.requiredHeat() == com.simibubi.create.content.processing.recipe.HeatCondition.SUPERHEATED ? 1073.15 : 573.15).getString()));
        int[] trays = tower.trayCounts();
        MutableComponent equipment = heater;
        if (trays[0] > 0) equipment = joined(heater, Component.translatable(K + "catalyst", trays[1], trays[0], trays[2]).withStyle(status.equals("catalyst") ? ChatFormatting.GOLD : ChatFormatting.WHITE));
        return new Readout(running, status, statusText(status, "reaction_tower." + CreatePlant.MOD_ID + ".status.", "reactor." + CreatePlant.MOD_ID + ".status."),
            recipe != null && recipe.requiredHeat() == com.simibubi.create.content.processing.recipe.HeatCondition.SUPERHEATED, recipe == null ? null : equation(recipe.inputs(), recipe.outputs()),
            tower.cycleTicks() > 0 ? Math.round(tower.progress() * 100f / tower.cycleTicks()) : -1, tanks, null, tower.getCurrentTemperature() + 273.15, tower.pressure() * 1e6, null, null,
            equipment, Component.translatable(K + "storeys", tower.layers()), tower);
    }

    public static Readout reactor(net.createplant.block.entity.ReactorMachineBlockEntity machine) {
        if (machine instanceof StirredTankBlockEntity vessel) return vessel(vessel);
        boolean running = machine.formed() && machine.running();
        var reason = running ? Reason.OTHER : classify(machine.status());
        var tanks = new ArrayList<Slot>();
        for (int slot = 0; slot < machine.displayedFluidSlots(); slot++) tanks.add(slot("tank", slot + 1, machine.displayedFluid(slot), machine.getDisplayedCapacity(slot), FluidStack.EMPTY));
        return new Readout(running, machine.status(), statusText(machine.status(), "reactor." + CreatePlant.MOD_ID + ".status.", "reaction_tower." + CreatePlant.MOD_ID + ".status."), false,
            machine.batchEmpty() ? null : machine.reactionLabel(), Math.round(machine.progress() * 100 / Math.max(1, machine.cycleTicks())), tanks, null, Double.NaN, Double.NaN, null, null,
            drive(machine, reason), Component.translatable(K + "storeys", machine.sections()), machine);
    }

    private static Readout vessel(StirredTankBlockEntity vessel) {
        boolean running = vessel.running();
        boolean open = vessel.open() && !vessel.bored();
        var reason = running ? Reason.OTHER : open ? Reason.HATCH : classify(vessel.status());
        var tanks = new ArrayList<Slot>();
        if (vessel.stirred()) {
            tanks.add(new Slot(Component.translatable(K + "slot.liquid"), vessel.liquidLayers(), 0, FluidStack.EMPTY, true));
            tanks.add(new Slot(Component.translatable(K + "slot.gas"), vessel.gasLayers(), 0, FluidStack.EMPTY, true));
        } else tanks.add(new Slot(Component.translatable(K + "stock"), vesselStock(vessel), vesselCapacity(vessel), FluidStack.EMPTY, false));
        var items = new ArrayList<Component>();
        for (int slot = 0; slot < vessel.displayedItemSlots(); slot++) {
            var item = vessel.displayedItem(slot);
            if (!item.isEmpty()) items.add(Component.translatable("reactor." + CreatePlant.MOD_ID + "." + (slot < vessel.inputItemSlots() ? "item_input" : "item_output"), item.getHoverName(), item.getCount()).withStyle(ChatFormatting.WHITE));
        }
        var hatchKey = vessel.getWidth() == 1 ? "fixed" : vessel.open() ? "open" : "closed";
        return new Readout(running, vessel.status(), statusText(vessel.status(), "reactor." + CreatePlant.MOD_ID + ".status."), heated(vessel), null,
            running ? Math.round(vessel.progress() * 100 / Math.max(1, vessel.cycleTicks())) : -1, tanks, vessel.stirred() ? items : null,
            vessel.getCurrentTemperature() + 273.15, vessel.getCurrentPressure() * 1e6, null, null, joined(hatch(reason == Reason.HATCH, hatchKey), drive(vessel, reason)),
            Component.translatable(K + "structure", vessel.getWidth(), vessel.getHeight()), vessel);
    }

    private static List<FluidStack> vesselStock(StirredTankBlockEntity vessel) {
        if (vessel.showGasComposition() && !vessel.gasLayers().isEmpty()) return vessel.gasLayers();
        var stocks = new ArrayList<FluidStack>();
        stocks.add(vessel.getTankInventory().getFluid());
        for (int slot = 0; slot < vessel.displayedFluidSlots(); slot++) stocks.add(vessel.displayedFluid(slot));
        return stocks;
    }

    private static long vesselCapacity(StirredTankBlockEntity vessel) {
        return vessel.showGasComposition() && !vessel.gasLayers().isEmpty() ? ((net.createplant.thermal.ThermalFluidTank) vessel.getTankInventory()).gasCapacity() : vessel.getTankInventory().getCapacity();
    }

    /** The layout for the vessel's controller; a plain storage vessel gets the stock lines alone. */
    public static void vessel(StirredTankBlockEntity vessel, List<Component> lines, boolean shift) {
        if (plain(vessel)) storage(lines, vessel.stirred() ? List.of() : vesselStock(vessel), vesselCapacity(vessel), shift);
        else render(lines, vessel(vessel), shift);
    }

    public static Readout gasifier(net.createplant.block.entity.GasifierBlockEntity gasifier) {
        var status = gasifier.status();
        boolean running = status.equals("running");
        var tanks = List.of(slot("steam", gasifier.fluid(1), gasifier.capacity(1)), slot("gas", gasifier.fluid(2), gasifier.capacity(2)));
        var need = Component.translatable(K + "need.min", FluidState.temperatureText(net.createplant.block.entity.GasifierBlockEntity.reactionKelvin()).getString());
        return new Readout(running, status, net.createplant.block.entity.GasifierBlockEntity.message(status), true, null,
            running && gasifier.duration() > 0 ? (int) Math.round(gasifier.progress() * 100 / gasifier.duration()) : -1, tanks, null,
            gasifier.formed() ? gasifier.kelvin() : Double.NaN, Double.NaN, gasifier.formed() ? need : null, null, null, null, gasifier);
    }

    public static Readout column(net.createplant.block.entity.FractionatingColumnBlockEntity column) {
        var tanks = new ArrayList<Slot>();
        for (int slot = 0; slot < net.createplant.chemistry.DistillationProfile.SLOTS; slot++) {
            var hint = column.slotFluid(slot);
            if (!hint.isEmpty()) tanks.add(slot(slot == 0 ? "in" : "out", Math.max(1, slot), column.content(slot), column.capacity(), hint));
        }
        return new Readout(column.running(), column.status(), statusText(column.status(), "distillation." + CreatePlant.MOD_ID + ".status."), false, null,
            column.running() ? Math.round(column.progress() * 100 / Math.max(1, column.cycleTicks())) : -1, tanks, null,
            column.getCurrentTemperature() + 273.15, column.getCurrentPressure() * 1e6, null, null, null, Component.translatable(K + "structure", column.getWidth(), column.getHeight()), column);
    }

    public static Readout separator(net.createplant.block.entity.AmmoniaSeparatorBlockEntity separator) {
        var status = separator.status();
        boolean running = status.equals("condensing") || status.equals("separating");
        var stream = separator.feed().isEmpty() ? separator.steam() : separator.feed();
        boolean refused = stream.isEmpty() && !status.equals("no_feed") && !status.equals("unformed");
        var tanks = List.of(slot("feed", separator.feed(), separator.capacity()), slot("liquid", separator.liquid().isEmpty() ? separator.water() : separator.liquid(), separator.capacity()),
            slot("gas", separator.recycle().isEmpty() ? separator.steam() : separator.recycle(), separator.capacity()));
        var process = status.equals("condensing") && !separator.condensate().isEmpty() ? Component.translatable(K + "job.condensing", formula(separator.condensate()))
            : status.equals("separating") ? Component.translatable(K + "job.separating") : null;
        var need = status.equals("warm") && separator.needKelvin() > 0 ? Component.translatable(K + "need.max", FluidState.temperatureText(separator.needKelvin()).getString()) : null;
        return new Readout(running, status, status.equals("unformed") ? Component.translatable("separator." + CreatePlant.MOD_ID + ".short") : statusText(status, K + "separator."), false, process, -1, tanks, null,
            refused ? separator.refusedKelvin() : stream.isEmpty() ? Double.NaN : FluidState.kelvin(stream), refused ? separator.refusedPascal() : stream.isEmpty() ? Double.NaN : FluidState.pascal(stream), need, null, null,
            Component.translatable(K + "structure", separator.getWidth(), separator.getHeight()), separator);
    }

    // ---- electrolysis, turbines, fusion, the reactor console and the pipe gauge -----------------------------------------------------------

    /** The status an addon's machine puts over its tooltip. */
    public record Status(boolean running, Component text) { }

    /** Returns null when the machine is not the addon's or its tooltip does not start with the status line. */
    public interface StatusReader { Status read(net.minecraft.world.level.block.entity.BlockEntity owner, List<Component> lines); }

    private static final List<StatusReader> STATUS_READERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerStatus(StatusReader reader) { STATUS_READERS.add(reader); }

    public static boolean firstIs(List<Component> lines, String keyPrefix) {
        return !lines.isEmpty() && lines.getFirst().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text && text.getKey().startsWith(keyPrefix);
    }

    /** Puts the layout's first line over a machine whose own tooltip starts with a status line, and sets its other lines under it. */
    public static boolean status(net.minecraft.world.level.block.entity.BlockEntity owner, List<Component> lines, boolean shift) {
        boolean running;
        Component text;
        Status addon = null;
        for (var reader : STATUS_READERS) if ((addon = reader.read(owner, lines)) != null) break;
        if (addon != null) {
            running = addon.running();
            text = addon.text();
        } else if (owner instanceof net.createplant.block.entity.ElectrolysisControllerBlockEntity cell && firstIs(lines, "electrolysis.status.")) {
            running = cell.running() > 0;
            text = Component.translatable("electrolysis.status." + cell.status());
        } else return false;
        lines.removeFirst();
        var rest = new ArrayList<>(lines);
        lines.clear();
        // A status that already begins "Stopped:" does not need the layout's own.
        var plain = text.getString().replaceFirst("^(Stopped|停止中|已停止)[:：]\\s*", "");
        header(lines, running ? text : null, -1, running ? null : Reason.OTHER, running || plain.equals(text.getString()) ? text : Component.literal(plain), false);
        for (var line : rest) lines.add(line.getString().isBlank() ? line : Component.literal(INDENT).append(line));
        return true;
    }
}
