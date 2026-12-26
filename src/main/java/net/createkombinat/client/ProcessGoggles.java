package net.createkombinat.client;

import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.block.entity.ColumnRingBlockEntity;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ForcedDraftCoolerPortBlockEntity;
import net.createkombinat.block.entity.ElectrolysisCellBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.block.entity.GasifierBlockEntity;
import net.createkombinat.block.entity.HorizontalTankBlockEntity;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.chemistry.ChemicalReadout;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.TankGrade;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class ProcessGoggles {
    /** Lets a multiblock's filler block show the goggle tooltip of the block entity that owns it; null when the block is none of that addon's. */
    public interface Redirect { net.minecraft.core.BlockPos target(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state); }

    private static final List<Redirect> REDIRECTS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerRedirect(Redirect redirect) { REDIRECTS.add(redirect); }

    public static net.minecraft.core.BlockPos target(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos) {
        var state = level.getBlockState(pos);
        for (var redirect : REDIRECTS) {
            var target = redirect.target(level, pos, state);
            if (target != null) return target;
        }
        return pos;
    }

    private static final Set<String> BLOCKED = Set.of("heat", "preheat", "heat_required", "pressure", "catalyst", "mixed", "hatch", "structure",
        "no_feed", "temperature_delta", "feed", "input", "output", "products_full", "gas_output", "power", "no_power", "speed", "no_speed", "overstressed", "rpm",
        "blocked", "fouled", "frozen", "redstone", "coolant", "no_coolant", "voltage", "incomplete", "unformed", "unloaded");
    private static final Direction[] FACES = Direction.values();

    private ProcessGoggles() { }

    public static void add(BlockEntity source, List<Component> lines, boolean sneaking) {
        var hit = Minecraft.getInstance().hitResult;
        var face = hit instanceof BlockHitResult onBlock && hit.getType() == HitResult.Type.BLOCK
            && onBlock.getBlockPos().equals(source.getBlockPos()) ? onBlock.getDirection() : null;
        if (!sneaking && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(source.getBlockState().getBlock())
                .getNamespace().equals(net.createkombinat.CreateKombinat.MOD_ID)) {
            int corner = 0;
            if (face != null) {
                var p = hit.getLocation().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(source.getBlockPos()));
                corner = (p.x >= .5 ? 1 : 0) | (p.y >= .5 ? 2 : 0) | (p.z >= .5 ? 4 : 0);
            }
            if (!brief(source, lines, face, corner)) appendSummary(source, lines, false, face);
            if (lines.size() > 4) lines.subList(4, lines.size()).clear();
            return;
        }
        appendSummary(source, lines, sneaking, face);
        var outlet = switch (source) {
            case ElectrolysisCellBlockEntity cell -> {
                if (face == null) yield null;
                var local = hit.getLocation().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(cell.getBlockPos()));
                yield cell.outletTooltip(face, (local.x >= .5 ? 1 : 0) | (local.y >= .5 ? 2 : 0) | (local.z >= .5 ? 4 : 0));
            }
            case ElectrodeHeadBlockEntity head -> head.outletTooltip(face);
            default -> null;
        };
        if (outlet != null) lines.addFirst(outlet);
    }

    public static boolean brief(BlockEntity source, List<Component> lines, Direction face, int corner) {
        var title = source.getBlockState().getBlock().getName();
        if (source instanceof ElectrolysisCellBlockEntity cell) {
            var owner = cell.controller();
            if (owner == null) return false;
            var data = owner.readout();
            int channel = cell.gasChannel(face, corner);
            if (channel == 1 || channel == 2) {
                var slot = data.tanks().get(channel);
                GoggleSpec.brief(lines, data, cell.outletTooltip(face, corner));
                lines.add(Component.literal("      " + GoggleSpec.amount(owner.stored(channel), true)
                    + " / " + GoggleSpec.amount(slot.capacity(), true)));
            } else {
                GoggleSpec.brief(lines, data, title);
                GoggleSpec.amountLine(lines, data.tanks().get(0));
                GoggleSpec.amountLine(lines, data.tanks().get(3));
            }
            return true;
        }
        if (source instanceof ElectrodeHeadBlockEntity head) {
            var data = head.readout();
            GoggleSpec.brief(lines, data, title);
            lines.add(data.items().getFirst());
            lines.add(Component.literal(String.format(java.util.Locale.ROOT, "%.1f V  %.1f A", head.volts(), head.amps())));
            return true;
        }
        var owner = MachineReadings.owner(source);
        if (owner == null || source instanceof FluidPipeBlockEntity) return false;
        var machine = GoggleSpec.source(owner);
        var data = owner instanceof StirredTankBlockEntity v && !GoggleSpec.plain(v) ? GoggleSpec.vessel(v)
            : machine != null ? machine.readout() : owner instanceof FluidTankBlockEntity t && !t.boiler.isActive() ? GoggleSpec.tank(t) : null;
        if (data == null) return false;
        var port = (machine instanceof FractionatingColumnBlockEntity || source instanceof ForcedDraftCoolerPortBlockEntity)
            && !lines.isEmpty() ? lines.getLast() : null;
        GoggleSpec.brief(lines, data, title);
        if (port != null) lines.add(port);
        var level = source.getLevel();
        var handler = level == null || face == null ? null : level.getCapability(Capabilities.FluidHandler.BLOCK, source.getBlockPos(), face);
        var stock = stockOf(handler);
        if (stock != null) {
            GoggleSpec.amountLine(lines, GoggleSpec.Slot.of(title, stock.fluid, stock.capacity, FluidStack.EMPTY));
        } else if (port == null) {
            int before = lines.size();
            for (var slot : data.tanks()) {
                if (slot.parts().stream().allMatch(FluidStack::isEmpty)) continue;
                GoggleSpec.amountLine(lines, slot);
                if (lines.size() == before + 2) break;
            }
            if (lines.size() == before && data.equipment() != null) lines.add(data.equipment());
            if (lines.size() == 1) lines.add(GoggleSpec.stateLine(data));
        }
        return true;
    }

    private static void appendSummary(BlockEntity source, List<Component> lines, boolean sneaking, Direction face) {
        if (source instanceof net.createkombinat.block.entity.InstrumentLinkBlockEntity transmitter) {
            GoggleSpec.render(lines, transmitter.readout(), sneaking);
            return;
        }
        var owner = MachineReadings.owner(source);
        if (owner == null) return;
        if (owner instanceof HorizontalTankBlockEntity tank && tank.hasBoilerGauge() && tank.boilerReading() == null) return;
        if (source instanceof StirredTankBlockEntity && owner instanceof StirredTankBlockEntity vessel) {
            GoggleSpec.vessel(vessel, lines, sneaking);
            return;
        }
        var machine = source instanceof FluidPipeBlockEntity ? null : GoggleSpec.source(owner);
        var readout = machine == null ? null : machine.readout();
        if (readout != null) {
            // A column's or a cooler's goggles end with the line of the port the cursor is on, which the tooltip already carries.
            var port = (machine instanceof FractionatingColumnBlockEntity || source instanceof ForcedDraftCoolerPortBlockEntity) && !lines.isEmpty() ? lines.getLast() : null;
            GoggleSpec.render(lines, readout, sneaking);
            if (port != null) lines.add(Component.literal("      ").append(port.copy().withStyle(ChatFormatting.WHITE)));
            return;
        }
        if (source instanceof FluidTankBlockEntity && owner instanceof FluidTankBlockEntity tank && !tank.boiler.isActive()) {
            GoggleSpec.render(lines, GoggleSpec.tank(tank), sneaking);
            return;
        }
        if (GoggleSpec.status(owner, lines, sneaking)) {
            MachineReadings.appendProduction(source, lines);
            return;
        }
        var stock = stock(source, owner, face);
        var gauges = gauges(source, owner, stock);
        var stopped = stopped(owner);
        if (stock == null && gauges == null && stopped == null) {
            MachineReadings.appendProduction(source, lines);
            return;
        }
        var prior = List.copyOf(lines);
        var production = new ArrayList<Component>(4);
        MachineReadings.appendProduction(source, production);
        lines.clear();
        if (stopped != null) lines.add(ChemicalReadout.warning(stopped));
        else if (GoggleSpec.running(owner) != null) lines.add(GoggleSpec.running(owner));
        if (gauges != null) lines.add(gauges);
        var nativeStock = prior.stream().filter(line -> line.getContents() instanceof TranslatableContents text
            && text.getKey().equals(ChemicalReadout.KEY + "contents")).findFirst().orElse(null);
        if (stock != null && stock.capacity > 0) GoggleSpec.stock(lines, List.of(stock.fluid), stock.capacity, sneaking);
        else if (nativeStock != null) lines.add(nativeStock);
        else if (stock != null) lines.add(stock.capacity < 0 ? ChemicalReadout.name(stock.fluid) : ChemicalReadout.contents(stock.fluid, stock.capacity));
        if (!production.isEmpty()) {
            var combined = Component.empty();
            for (var line : production) {
                if (!combined.getSiblings().isEmpty()) combined.append("  ·  ");
                combined.append(line);
            }
            lines.add(combined);
        }
        var hazards = sneaking && stock != null ? ChemicalReadout.hazards(stock.fluid) : null;
        if (hazards != null) lines.add(hazards);
        for (var line : prior) if (line != nativeStock && !line.equals(gauges)
            && (stopped == null || !line.getString().equals(stopped.getString()))) lines.add(line);
        MachineReadings.compact(lines);
    }

    public static FluidStack pipeFluid(FluidPipeBlockEntity pipe) {
        var behaviour = pipe.getBehaviour(FluidTransportBehaviour.TYPE);
        if (behaviour != null) for (var face : FACES) {
            var connection = behaviour.getConnection(face);
            if (connection != null) {
                var fluid = connection.getProvidedFluid();
                if (!fluid.isEmpty()) return fluid;
            }
        }
        return FluidStack.EMPTY;
    }

    private record Stock(FluidStack fluid, int capacity) { }

    private static Stock stock(BlockEntity source, BlockEntity owner, Direction face) {
        if (source instanceof FluidPipeBlockEntity pipe) return stockOf(pipeFluid(pipe), -1);
        if (owner instanceof ReactionTowerBlockEntity tower) {
            int first = face == Direction.DOWN || source.getBlockPos().getY() > owner.getBlockPos().getY() ? 2 : 0;
            for (int bank = 0; bank < 4; bank++) {
                int i = (first + bank) % 4;
                var stock = stockOf(tower.contents(i), tower.contentsCapacity(i));
                if (stock != null) return stock;
            }
        }
        if (source instanceof FractionatingColumnBlockEntity column && face != null) {
            var stock = stockOf(column.port(face));
            if (stock != null) return stock;
        }
        if (owner instanceof FractionatingColumnBlockEntity column) return stockOf(column.content(0), column.capacity());
        if (owner instanceof GasifierBlockEntity gasifier) {
            for (int bank : new int[]{1, 0}) {
                var stock = stockOf(gasifier.fluid(bank), gasifier.capacity(bank));
                if (stock != null) return stock;
            }
        }
        if (owner instanceof FluidTankBlockEntity tank && !tank.getTankInventory().isEmpty()) return stockOf(tank.getTankInventory());
        if (owner instanceof ReactorMachineBlockEntity reactor) {
            for (int bank = 0; bank < reactor.displayedFluidSlots(); bank++) {
                var stock = stockOf(reactor.displayedFluid(bank), reactor.getDisplayedCapacity(bank));
                if (stock != null) return stock;
            }
        }
        if (source.getLevel() == null) return null;
        var cap = Capabilities.FluidHandler.BLOCK;
        var stock = stockOf(source.getLevel().getCapability(cap, source.getBlockPos(), face));
        return stock != null || source == owner || owner.getLevel() == null ? stock : stockOf(owner.getLevel().getCapability(cap, owner.getBlockPos(), null));
    }

    private static Stock stockOf(IFluidHandler tanks) {
        if (tanks != null) for (int slot = 0; slot < tanks.getTanks(); slot++) {
            var stack = tanks.getFluidInTank(slot);
            if (!stack.isEmpty()) return new Stock(stack, tanks.getTankCapacity(slot));
        }
        return null;
    }

    /** Pipes, pumps and rated tanks draw the contents' temperature and pressure on their own scale. */
    private static boolean rated(BlockEntity source, BlockEntity owner) {
        return net.createkombinat.transport.PipeMaterial.carrier(source.getBlockState()) != null
            || owner instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity tank && TankGrade.of(tank) != null;
    }

    private static Stock stockOf(FluidStack fluid, int capacity) { return fluid.isEmpty() ? null : new Stock(fluid, capacity); }

    private static Component gauges(BlockEntity source, BlockEntity owner, Stock stock) {
        Component heat = null, pressure = null;
        if (owner instanceof ReactionTowerBlockEntity tower) {
            var recipe = tower.recipe();
            if (recipe != null && recipe.requiredHeat() != HeatCondition.NONE) heat = Component.translatable(ChemicalReadout.KEY + "heat_value", FluidState.temperatureText(tower.heaterKelvin()), FluidState.temperatureText(minimum(recipe.requiredHeat())));
            pressure = Component.translatable(ChemicalReadout.KEY + "pressure_value", FluidState.pressureText(tower.pressure() * 1e6));
        } else if (owner instanceof GasifierBlockEntity gas && gas.formed()) {
            heat = Component.translatable(ChemicalReadout.KEY + "heat_value", FluidState.temperatureText(gas.kelvin()), FluidState.temperatureText(GasifierBlockEntity.reactionKelvin()));
        } else if (stock != null && !rated(source, owner)) {
            return net.createkombinat.thermal.FluidState.describe(stock.fluid);
        }
        return heat == null ? pressure : pressure == null ? heat : Component.empty().append(heat).append("   ").append(pressure);
    }

    private static double minimum(HeatCondition heat) {
        return heat == HeatCondition.SUPERHEATED ? 1073.15 : 573.15;
    }

    private static Component stopped(BlockEntity machine) {
        if (machine instanceof ColumnRingBlockEntity ring && ring.storey() instanceof AbsorptionTowerBlockEntity storey) machine = storey.bottomStorey();
        if (machine instanceof AbsorptionTowerBlockEntity tower) return tower.running() ? null : MachineReadings.status(tower);
        var key = ChemicalReadout.KEY;
        if (machine instanceof ReactionTowerBlockEntity tower) {
            var status = tower.status();
            var recipe = status.equals("heat") || status.equals("catalyst") ? tower.recipe() : null;
            if (recipe != null && status.equals("heat")) return Component.translatable(key + "heat_short", FluidState.temperatureText(tower.heaterKelvin()), FluidState.temperatureText(minimum(recipe.requiredHeat())));
            if (recipe != null && status.equals("catalyst") && recipe.catalyst() != Items.AIR) return Component.translatable(key + "catalyst_missing", recipe.catalyst().getDescription());
            if (status.equals("output")) return Component.translatable(key + "output_full");
            return BLOCKED.contains(status) ? Component.translatable("reaction_tower.create_kombinat.status." + status) : null;
        }
        if (machine instanceof GasifierBlockEntity gas && gas.status().equals("preheat")) return Component.translatable(key + "heat_short", FluidState.temperatureText(gas.kelvin()), FluidState.temperatureText(GasifierBlockEntity.reactionKelvin()));
        var status = MachineReadings.status(machine);
        if (!(status.getContents() instanceof TranslatableContents contents)) return null;
        var id = contents.getKey();
        var reason = id.substring(id.lastIndexOf('.') + 1);
        if (reason.equals("output") || reason.equals("gas_output") || reason.equals("products_full")) return Component.translatable(key + "output_full");
        return BLOCKED.contains(reason) ? status : null;
    }
}
