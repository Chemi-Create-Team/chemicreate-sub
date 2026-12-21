package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.fluid.CombinedTankWrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryStructure;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEBattery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * The owner of a battery bank. In the circuit it is a voltage source whose voltage follows the charge, behind the resistance of all its casings in
 * parallel. Current out of the source discharges the bank; current driven into it by a higher voltage charges it, with a loss. The bank works only
 * while the box of casings is whole and the electrolyte fills it.
 */
public class BatteryTerminalBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    private static final int REVALIDATE_TICKS = 40, FULL_PAUSE = 20;
    private static final double AMPS_NOISE = .01;
    private final BatteryChemistry chemistry;
    private final Cell[] cells;
    private final IFluidHandler combined;

    private final class Cell {
        final FluidTank tank = new FluidTank(BatteryChemistry.ELECTROLYTE_PER_BANK, fluid -> fluid.getFluid().isSame(chemistry.electrolyte())) {
            @Override protected void onContentsChanged() {
                if (getCapacity() > BatteryChemistry.ELECTROLYTE_PER_BANK)
                    setCapacity(Math.max(BatteryChemistry.ELECTROLYTE_PER_BANK, getFluidAmount()));
                setChanged();
                if (level != null && !level.isClientSide) sendData();
            }
        };
        int casings;
        String structure = "casing";
        double charge, volts, amps;
        long pausedUntil, lastSupplied = Long.MIN_VALUE / 2;
        String status = "structure";

        double capacityJoules() { return casings * chemistry.joulesPerCasing; }
        double stateOfCharge() { return casings == 0 ? 0 : charge / capacityJoules(); }
        double emf() { return chemistry.volts(stateOfCharge()); }
        double ohms() { return chemistry.ohmsPerCasing / Math.max(1, casings); }
        String status() { return level != null && level.getGameTime() - lastSupplied > 2 ? "unwired" : status; }

        void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
            tank.writeToNBT(registries, tag);
            tag.putInt("Casings", casings);
            tag.putString("Structure", structure);
            tag.putDouble("Charge", charge);
            tag.putString("Status", status);
            if (clientPacket) { tag.putDouble("Volts", volts);tag.putDouble("Amps", amps);tag.putLong("LastSupplied", lastSupplied); }
        }

        void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
            casings = Math.max(0, tag.getInt("Casings"));
            tank.readFromNBT(registries, tag);
            // Older banks can drain their surplus, but cannot refill above the new limit.
            tank.setCapacity(Math.max(BatteryChemistry.ELECTROLYTE_PER_BANK, tank.getFluidAmount()));
            structure = tag.contains("Structure") ? tag.getString("Structure") : "casing";
            double stored = tag.getDouble("Charge");
            charge = Double.isFinite(stored) ? Math.clamp(stored, 0, capacityJoules()) : 0;
            status = tag.contains("Status") ? tag.getString("Status") : "structure";
            pausedUntil = 0;
            volts = clientPacket ? tag.getDouble("Volts") : 0;
            amps = clientPacket ? tag.getDouble("Amps") : 0;
            lastSupplied = clientPacket ? tag.getLong("LastSupplied") : Long.MIN_VALUE / 2;
        }
    }

    public BatteryTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(CEBattery.TERMINAL_ENTITY.get(), pos, state);
        chemistry = ((BatteryTerminalBlock) state.getBlock()).chemistry();
        cells = new Cell[] {new Cell(), new Cell()};
        combined = new CombinedTankWrapper(cells[0].tank, cells[1].tank) {
            @Override public int fill(FluidStack resource, FluidAction action) {
                int filled = 0;
                for (int i = 0; i < cellCount() && filled < resource.getAmount(); i++)
                    filled += cells[i].tank.fill(resource.copyWithAmount(resource.getAmount() - filled), action);
                return filled;
            }
        };
    }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public int cellCount() { return getBlockState().getValue(BatteryTerminalBlock.DOUBLE) ? 2 : 1; }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEBattery.TERMINAL_ENTITY.get(), (be, side) -> be.electrolytePort());
    }

    public IFluidHandler electrolytePort() { return cellCount() == 2 ? combined : electrolyte(); }

    public double capacityJoules() { return capacityJoules(0); }
    public double capacityJoules(int index) { return cells[index].capacityJoules(); }
    public double stateOfCharge() { return stateOfCharge(0); }
    public double stateOfCharge(int index) { return cells[index].stateOfCharge(); }
    public double emf() { return emf(0); }
    public double emf(int index) { return cells[index].emf(); }
    public double ohms() { return ohms(0); }
    public double ohms(int index) { return cells[index].ohms(); }

    public boolean ready(long gameTime) { return ready(0, gameTime); }
    public boolean ready(int index, long gameTime) {
        Cell cell = cells[index];
        return index < cellCount() && cell.casings > 0 && cell.structure.equals("ok") && cell.tank.getFluidAmount() >= BatteryChemistry.ELECTROLYTE_PER_BANK && cell.tank.isFluidValid(cell.tank.getFluid()) && gameTime >= cell.pausedUntil;
    }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        long time = level.getGameTime();
        boolean needsValidation = false;
        for (int i = 0; i < cellCount(); i++) {
            Cell cell = cells[i];
            needsValidation |= !cell.structure.equals("ok");
            if (time - cell.lastSupplied > 2) cell.status = "unwired";
        }
        if (time % REVALIDATE_TICKS == (worldPosition.hashCode() & 0x7fffffff) % REVALIDATE_TICKS || needsValidation && time % 5 == 0) revalidate();
    }

    private void revalidate() {
        int result = BatteryStructure.find(level, worldPosition, chemistry);
        String reason = result > 0 ? "ok" : BatteryStructure.reason(result);
        if (result == BatteryStructure.UNLOADED) return;
        boolean changed = false;
        for (int i = 0; i < cellCount(); i++) {
            Cell cell = cells[i];
            if (reason.equals(cell.structure) && (result <= 0 || result == cell.casings)) continue;
            cell.structure = reason;
            if (result > 0) {
                cell.casings = result;
                cell.charge = Math.min(cell.charge, cell.capacityJoules());
            }
            changed = true;
        }
        if (changed) {
            setChanged();
            sendData();
        }
    }

    public void supplied(double terminalVolts, boolean sourced, long gameTime) { supplied(0, terminalVolts, sourced, gameTime); }
    public void supplied(int index, double terminalVolts, boolean sourced, long gameTime) {
        Cell cell = cells[index];
        String before = cell.status;
        cell.lastSupplied = gameTime;
        cell.volts = sourced ? terminalVolts : 0;
        cell.amps = sourced ? (cell.emf() - terminalVolts) / cell.ohms() : 0;
        if (sourced && cell.amps > AMPS_NOISE) {
            cell.charge = Math.max(0, cell.charge - cell.emf() * cell.amps / 20);
            cell.status = "discharging";
        } else if (sourced && cell.amps < -AMPS_NOISE) {
            cell.charge = Math.min(cell.capacityJoules(), cell.charge - cell.amps * terminalVolts / 20 * chemistry.efficiency);
            cell.status = "charging";
            if (cell.charge >= cell.capacityJoules()) cell.pausedUntil = gameTime + FULL_PAUSE;
        } else {
            cell.amps = 0;
            cell.status = sourced ? "idle" : cell.casings == 0 || !cell.structure.equals("ok") ? "structure" : cell.tank.getFluidAmount() < cell.tank.getCapacity() ? "electrolyte" : gameTime < cell.pausedUntil ? "full" : "idle";
        }
        setChanged();
        if (!cell.status.equals(before) || gameTime % 20 == 0) sendData();
    }

    public double watts() { return watts(0); }
    public double watts(int index) { return cells[index].volts * cells[index].amps; }
    public String status() { return status(0); }
    public String status(int index) { return cells[index].status(); }
    public FluidTank electrolyte() { return electrolyte(0); }
    public FluidTank electrolyte(int index) { return cells[index].tank; }
    public int casings() { return casings(0); }
    public int casings(int index) { return cells[index].casings; }
    public double charge() { return charge(0); }
    public double charge(int index) { return cells[index].charge; }

    public void loadCell(int index, CompoundTag data) {
        cells[index].read(data, level.registryAccess(), false);
        setChanged();
        if (!level.isClientSide) sendData();
    }

    public CompoundTag saveCell(int index) {
        CompoundTag data = new CompoundTag();
        cells[index].write(data, level.registryAccess(), false);
        return data;
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        cells[0].write(tag, registries, clientPacket);
        if (cellCount() == 2) {
            CompoundTag second = new CompoundTag();
            cells[1].write(second, registries, clientPacket);
            tag.put("Cell1", second);
        }
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        cells[0].read(tag, registries, clientPacket);
        cells[1].read(tag.getCompound("Cell1"), registries, clientPacket);
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (level == null) return;
        CompoundTag data = saveCell(0);
        BlockEntity.addEntityType(data, getType());
        components.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        String key = "battery.create_kombinat.";
        String shown = status();
        var name = shown.equals("structure") ? "structure." + cells[0].structure : shown;
        boolean running = false;
        var text = Component.translatable(key + "status." + name);
        List<GoggleSpec.Slot> tanks = new ArrayList<>();
        Component equipment = null;
        for (int i = 0; i < cellCount(); i++) {
            Cell cell = cells[i];
            String cellStatus = cell.status();
            running |= cellStatus.equals("charging") || cellStatus.equals("discharging");
            var stored = Component.translatable(key + "charge", String.format(Locale.ROOT, "%.0f", cell.stateOfCharge() * 100), String.format(Locale.ROOT, "%.1f", cell.charge / 1000), String.format(Locale.ROOT, "%.1f", cell.capacityJoules() / 1000));
            var power = Component.translatable(key + "power", String.format(Locale.ROOT, "%.2f", watts(i) / 1000), String.format(Locale.ROOT, "%.0f", cell.volts), String.format(Locale.ROOT, "%.1f", cell.amps));
            tanks.add(GoggleSpec.slot("electrolyte", cell.tank.getFluid(), cell.tank.getCapacity()));
            var details = GoggleSpec.joined(stored, power);
            if (i > 0) {
                String cellName = cellStatus.equals("structure") ? "structure." + cell.structure : cellStatus;
                text = GoggleSpec.joined(text, Component.translatable(key + "status." + cellName));
            }
            equipment = equipment == null ? details : GoggleSpec.joined(equipment, details);
        }
        return GoggleSpec.readout(running, shown, text, running ? text : null, -1, tanks, GoggleSpec.kelvinOf(electrolyte().getFluid()), GoggleSpec.pascalOf(electrolyte().getFluid()), equipment, null);
    }
}
