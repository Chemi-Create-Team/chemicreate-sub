package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.createkombinat.block.ElectrolysisCellBlock;
import net.createkombinat.block.ElectrodeHeadBlock;
import net.createkombinat.block.ElectrolysisStructure;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEElectrolysis;
import net.createkombinat.registry.CEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** The first head coordinates shared fluid banks and rack motion. Each head has its own electrical inventory. */
public class ElectrolysisControllerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    protected BlockPos controller;
    private ElectrolysisStructure structure;
    private List<ElectrolysisCellBlockEntity> cells = List.of();
    private List<ElectrodeHeadBlockEntity> heads = List.of();
    private boolean enabled, manualStop;
    private CompoundTag lastClientState;
    private boolean electrodeInventoryDirty = true, cachedIntact;
    private long checkedAt = Long.MIN_VALUE;
    private int limit = 100, running, plates, stainlessSteel;
    private int cathodeRate, anodeRate, sodaRate, metalRate, recoveredAcidRate;
    private double joules, watts, volts, amps, consumed;
    private int localRunning;
    public int localRunning() { return localRunning; }
    private volatile double suppliedVoltsSquared, suppliedOhms;
    private volatile long suppliedAt = Long.MIN_VALUE;
    private String status = "structure";

    public ElectrolysisControllerBlockEntity(BlockPos pos, BlockState state) {
        super(CEElectrolysis.HEAD_ENTITY.get(), pos, state);
        setLazyTickRate(20);
    }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }
    public boolean isMaster() { return controller == null || controller.equals(worldPosition); }
    public ElectrolysisControllerBlockEntity master() {
        if (isMaster()) return this;
        return level != null && level.hasChunkAt(controller) && level.getBlockEntity(controller) instanceof ElectrolysisControllerBlockEntity owner && owner.isMaster() ? owner : null;
    }
    public boolean formed() { return structure != null; }
    public boolean intact() {
        if (structure == null || level == null) return false;
        if (checkedAt != level.getGameTime()) { checkedAt = level.getGameTime();cachedIntact = structure.intact(level); }
        return cachedIntact;
    }
    public ElectrolysisStructure structure() { return structure; }
    public List<ElectrolysisCellBlockEntity> cells() { return cells; }
    public List<ElectrodeHeadBlockEntity> heads() { return heads; }
    public int running() { return running; }
    public int totalPlates() { return plates; }
    public int plateCapacity() { return heads.size() * ElectrolysisProcess.PLATES_PER_HEAD; }
    public int limit() { return limit; }
    public boolean enabled() { return enabled; }
    public int cathodeRate() { return cathodeRate; }
    public int anodeRate() { return anodeRate; }
    public int sodaRate() { return sodaRate; }
    public int metalRate() { return metalRate; }
    public int recoveredAcidRate() { return recoveredAcidRate; }
    public int metalStored() { return heads.stream().mapToInt(ElectrodeHeadBlockEntity::metalStored).sum(); }
    public double watts() { return watts; }
    public double volts() { return volts; }
    public double amps() { return amps; }
    public double joules() { return joules; }
    public double consumed() { return isMaster() && formed() ? heads.stream().mapToDouble(head -> ((ElectrolysisControllerBlockEntity) head).consumed).sum() : consumed; }
    public String status() { return status; }
    public int stored(int tank) { return cells.stream().mapToInt(cell -> cell.tanks.get(tank).getFluidAmount()).sum(); }
    public void electrodeInventoryChanged() { electrodeInventoryDirty = true; }
    public FluidStack fluid(int tank) { return cells.stream().map(cell -> cell.tanks.get(tank).getFluid()).filter(fluid -> !fluid.isEmpty()).findFirst().orElse(FluidStack.EMPTY); }
    public ElectrolysisProcess process() { return ElectrolysisProcess.of(fluid(0)); }

    public void bind(BlockPos owner) {
        if (owner.equals(controller)) return;
        if (!owner.equals(worldPosition)) { structure = null;cells = List.of();heads = List.of(); }
        if (level != null) level.invalidateCapabilities(worldPosition);
        controller = owner;setChanged();sendData();
    }

    public boolean validate() {
        var shape = ElectrolysisStructure.find(level, worldPosition);
        if (shape == null) {
            if (isMaster()) invalidateMachine();
            else if (master() == null || !master().intact() || !master().structure.heads().contains(worldPosition)) bind(worldPosition);
            return false;
        }
        var owner = (ElectrolysisControllerBlockEntity) level.getBlockEntity(shape.panel());
        var parts = new ArrayList<ElectrolysisCellBlockEntity>();
        for (var at : shape.cells()) {
            if (!(level.getBlockEntity(at) instanceof ElectrolysisCellBlockEntity part)) { invalidateMachine();return false; }
            parts.add(part);
        }
        var racks = new ArrayList<ElectrodeHeadBlockEntity>();
        for (var at : shape.heads()) {
            if (!(level.getBlockEntity(at) instanceof ElectrodeHeadBlockEntity head)) { invalidateMachine();return false; }
            racks.add(head);
        }
        owner.structure = shape;
        owner.cells = List.copyOf(parts);owner.heads = List.copyOf(racks);
        owner.checkedAt = Long.MIN_VALUE;owner.electrodeInventoryDirty = true;
        shape.bind(level, owner.enabled);

        return true;
    }

    public void invalidateMachine() {
        var owner = master();
        if (owner != null) {
            owner.structure = null;owner.cells = List.of();owner.heads = List.of();owner.running = owner.cathodeRate = owner.anodeRate = owner.sodaRate = owner.metalRate = owner.recoveredAcidRate = 0;owner.watts = 0;owner.volts = 0;owner.amps = 0;
            owner.checkedAt = Long.MIN_VALUE;owner.electrodeInventoryDirty = true;
            owner.suppliedOhms = 0;owner.suppliedVoltsSquared = 0;owner.status = "structure";
        }
    }
    public void dropCharge() { if (formed()) for (var head : heads) ((ElectrolysisControllerBlockEntity) head).joules = 0; else joules = 0; }
    @Override public void lazyTick() {
        super.lazyTick();
        if (level == null || level.isClientSide) return;
        var owner = master();
        if (owner == null || !owner.intact() || !owner.structure.heads().contains(worldPosition)) validate();
    }

    private boolean ready() {
        if (!intact()) { status = "structure";return false; }
        if (electrodeInventoryDirty) {
            int before = plates;
            plates = heads.stream().mapToInt(ElectrodeHeadBlockEntity::plates).sum();
            stainlessSteel = heads.stream().mapToInt(ElectrodeHeadBlockEntity::stainlessSteel).sum();
            electrodeInventoryDirty = false;
            if (plates != before) for (var at : structure.controls()) level.updateNeighbourForOutputSignal(at, getBlockState().getBlock());
        }
        if (!enabled) { status = "stopped";return false; }
        for (var at : structure.controls()) if (level.hasNeighborSignal(at)) { status = "redstone";return false; }
        if (plates == 0) { status = "plates";return false; }
        // Plates still on their way down after START only wait; a head held up or rising interlocks the stack.
        if (!heads.stream().allMatch(ElectrodeHeadBlockEntity::lowered)) {
            status = heads.stream().allMatch(head -> head.lowered() || head.lowering()) ? "lowering" : "raised";return false;
        }
        return true;
    }

    private double cycleWork(ElectrolysisProcess recipe, int cycles, ElectrodeHeadBlockEntity head) {
        double base = ElectrolysisProcess.work(recipe, cycles, recipe != null && recipe.electrowinning() ? head.cleanSteel() : head.stainlessSteel());
        if (recipe == null || !recipe.electrowinning() || cycles <= 0) return base;
        int remaining = cycles * recipe.input();long suspended = 0;
        for (var cell : cells) {
            var fluid = cell.tanks.getFirst().getFluid();
            if (!fluid.is(recipe.feed())) continue;
            int amount = Math.min(remaining, fluid.getAmount());
            suspended += (long) amount * fluid.getOrDefault(net.createkombinat.registry.CEThermal.SUSPENDED_IMPURITY.get(), 0);
            remaining -= amount;if (remaining == 0) break;
        }
        return base * (1 + suspended / (1000d * cycles * recipe.input()));
    }

    private int maximum(ElectrolysisProcess recipe, ElectrodeHeadBlockEntity head) {
        if (recipe == null) { status = "feed";return 0; }
        int feed = cells.stream().mapToInt(cell -> cell.tanks.getFirst().getFluid().is(recipe.feed()) ? cell.tanks.getFirst().getFluidAmount() : 0).sum();
        int setpoint = (head.activePlates(recipe) * limit + 99) / 100;
        if (setpoint == 0) { status = "output";return 0; }
        int cycles = Math.min(setpoint, feed / recipe.input());
        if (cycles == 0) { status = "feed";return 0; }
        int low = 0, high = cycles;
        while (low < high) {
            int candidate = (low + high + 1) / 2;
            if (fits(recipe, candidate, head)) low = candidate;else high = candidate - 1;
        }
        if (low == 0) status = "output";
        ProductionMonitor.limitedBy(this, low < cycles ? "output" : cycles < setpoint ? "feed"
            : limit < 100 ? "control" : head.plates() < ElectrolysisProcess.PLATES_PER_HEAD ? "plates" : "rated");
        return low;
    }

    private boolean fits(ElectrolysisProcess recipe, int cycles, ElectrodeHeadBlockEntity head) {
        if (recipe.electrowinning()) return metalProducts(recipe, cycles, false, head) && fill(3, new FluidStack(recipe.recovered(), cycles * recipe.recoveredAmount()), false) == cycles * recipe.recoveredAmount();
        return !(fill(1, new FluidStack(recipe.cathode(), cycles * recipe.cathodeAmount()), false) < cycles * recipe.cathodeAmount()
            || recipe.anodeGas() && fill(2, new FluidStack(recipe.anode(), cycles), false) < cycles
            || recipe.recoveredAmount() > 0 && fill(3, new FluidStack(recipe.recovered(), cycles * recipe.recoveredAmount()), false) < cycles * recipe.recoveredAmount()
            || recipe.soda() > 0 && fill(3, new FluidStack(CEChlorAlkali.SALINE_SODA.get(), cycles * recipe.soda() + membrane(cycles * recipe.input(), false, head)), false)
                < cycles * recipe.soda() + membrane(cycles * recipe.input(), false, head));
    }
    private boolean metalProducts(ElectrolysisProcess recipe, int cycles, boolean execute, ElectrodeHeadBlockEntity head) {
        return head.deposit(recipe, cycles, execute);
    }

    public double resistance() {
        var owner = master();
        if (owner == null || !owner.ready() || !(this instanceof ElectrodeHeadBlockEntity head) || !head.lowered() || head.plates() == 0) return 0;
        var recipe = owner.process();
        int cycles = owner.maximum(recipe, head);
        if (cycles == 0) return 0;
        double work = Math.min(ElectrolysisProcess.BUFFER_JOULES / 2, ElectrolysisProcess.work(Math.min(cycles, head.activePlates(recipe) * owner.limit / 100d), recipe.electrowinning() ? head.cleanSteel() : head.stainlessSteel()));
        work = Math.min(work, ElectrolysisProcess.BUFFER_JOULES - joules);
        return work > 1e-9 ? 400 * 400 / (work * 20) : 0;
    }

    private boolean positiveAtZero;

    public boolean positiveAtZero() { return positiveAtZero; }

    public void polarity(double voltage) {
        if (!Double.isFinite(voltage) || Math.abs(voltage) < 1e-6 || positiveAtZero == (voltage > 0)) return;
        positiveAtZero = voltage > 0;
        setChanged();
        sendData();
    }

    public void supply(long time, double resistance, double voltageSquared) {
        suppliedOhms = Double.isFinite(resistance) && resistance > 0 ? resistance : 0;
        suppliedVoltsSquared = Double.isFinite(voltageSquared) && voltageSquared >= 0 ? voltageSquared : 0;
        suppliedAt = time;
    }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (isMaster()) step();
        if (level.getGameTime() % 10 == 0) {
            var snapshot = writeClient(new CompoundTag(), level.registryAccess());
            if (!snapshot.equals(lastClientState)) { lastClientState = snapshot;setChanged();sendData(); }
        }
    }

    public void step() {
        running = cathodeRate = anodeRate = sodaRate = metalRate = recoveredAcidRate = 0;watts = 0;volts = 0;amps = 0;
        var recipe = intact() ? process() : null;
        // A partially unloaded rack must stay accessible even when the arm returns clean plates.
        if (!enabled && !manualStop && recipe != null && this instanceof ElectrodeHeadBlockEntity head
            && head.raised() && head.deposited() == 0 && head.cleanPlates() > 0
            && suppliedAt >= level.getGameTime() - 2 && suppliedVoltsSquared > 1e-12
            && structure.controls().stream().noneMatch(level::hasNeighborSignal) && maximum(recipe, head) > 0)
            setMotion(true);
        if (recipe != null) {
            int capacity = plateCapacity();
            int cycles = Math.min(capacity, (int) (ElectrolysisProcess.BUFFER_JOULES / ElectrolysisProcess.work(recipe, 1, capacity)));
            double fluid = recipe.cathodeAmount() + (recipe.anodeGas() && !recipe.electrowinning() ? 1 : 0)
                + recipe.recoveredAmount() + recipe.soda() + (recipe.soda() > 0 ? recipe.input() / 4d : 0);
            ProductionMonitor.plan(this, fluid * cycles * 20, recipe.metalAmount() * cycles * 20d, 0);
        }
        for (var head : heads) ((ElectrolysisControllerBlockEntity) head).localRunning = 0;
        if (!ready()) {
            for (var head : heads) ((ElectrolysisControllerBlockEntity) head).suppliedAt = Long.MIN_VALUE;
            ProductionMonitor.limitedBy(this, status);return;
        }
        for (var head : heads) {
            if (head.plates() == 0) continue;
            react(head, recipe);
        }
        if (running > 0) status = "running";
        ProductionMonitor.produced(this, cathodeRate + anodeRate + sodaRate + recoveredAcidRate, metalRate, 0);
    }

    private void react(ElectrodeHeadBlockEntity head, ElectrolysisProcess recipe) {
        ElectrolysisControllerBlockEntity electrical = head;
        int available = maximum(recipe, head);
        long sample = electrical.suppliedAt;
        electrical.suppliedAt = Long.MIN_VALUE;
        if (available == 0) return;
        if (sample < level.getGameTime() - 2 || electrical.suppliedOhms <= 0 || electrical.suppliedVoltsSquared <= 0) {
            status = "power";return;
        }
        double power = electrical.suppliedVoltsSquared / electrical.suppliedOhms;
        volts = Math.max(volts, Math.sqrt(electrical.suppliedVoltsSquared));
        watts += power;amps += power / Math.sqrt(electrical.suppliedVoltsSquared);
        double accepted = Math.min(power / 20, ElectrolysisProcess.BUFFER_JOULES - electrical.joules);
        electrical.joules += accepted;electrical.consumed += accepted;
        electrical.setChanged();
        int cycles = available;
        while (cycles > 0 && cycleWork(recipe, cycles, head) > electrical.joules + 1e-9) cycles--;
        if (cycles < available) ProductionMonitor.limitedBy(this, "power");
        if (cycles == 0) { status = "power";return; }
        double usedWork = cycleWork(recipe, cycles, head);
        int input = cycles * recipe.input(), soda = cycles * recipe.soda();
        if (recipe.soda() > 0) soda += membrane(input, true, head);
        int left = input;
        for (var cell : cells) if (cell.tanks.getFirst().getFluid().is(recipe.feed())) left -= cell.tanks.getFirst().drain(left, EXECUTE).getAmount();
        if (recipe.electrowinning()) {
            metalProducts(recipe, cycles, true, head);fill(3, new FluidStack(recipe.recovered(), cycles * recipe.recoveredAmount()), true);
            if (head.cleanPlates() == 0) setMotion(false);
        } else {
            fill(1, new FluidStack(recipe.cathode(), cycles * recipe.cathodeAmount()), true);
            if (recipe.anodeGas()) fill(2, new FluidStack(recipe.anode(), cycles), true);
            if (recipe.recoveredAmount() > 0) fill(3, new FluidStack(recipe.recovered(), cycles * recipe.recoveredAmount()), true);
            if (soda > 0) fill(3, new FluidStack(CEChlorAlkali.SALINE_SODA.get(), soda), true);
        }
        electrical.joules = Math.max(0, electrical.joules - usedWork);
        electrical.localRunning = cycles;
        running += cycles;cathodeRate += cycles * recipe.cathodeAmount();anodeRate += recipe.anodeGas() && !recipe.electrowinning() ? cycles : 0;metalRate += cycles * recipe.metalAmount();sodaRate += soda;recoveredAcidRate += cycles * recipe.recoveredAmount();
    }

    private int fill(int bank, FluidStack fluid, boolean execute) {
        int left = fluid.getAmount();
        for (var cell : cells) left -= cell.tanks.get(bank).fill(fluid.copyWithAmount(left), execute ? EXECUTE : SIMULATE);
        return fluid.getAmount() - left;
    }

    private int membrane(int brine, boolean execute, ElectrodeHeadBlockEntity head) {
        int bonus = 0;
        {
            var stack = head.electrodes.getStackInSlot(2).copy();
            if (!stack.is(CEItems.ASBESTOS.get()) || brine == 0) return 0;
            int wear = Math.clamp(stack.getOrDefault(CEChlorAlkali.DIAPHRAGM_WEAR.get(), 0), 0, CEChlorAlkali.DIAPHRAGM_LIFE - 1);
            int used = Math.min(brine, stack.getCount() * CEChlorAlkali.DIAPHRAGM_LIFE - wear);
            bonus += (wear + used) / 4 - wear / 4;
            brine -= used;
            if (execute) {
                int total = wear + used;
                stack.shrink(total / CEChlorAlkali.DIAPHRAGM_LIFE);
                stack.set(CEChlorAlkali.DIAPHRAGM_WEAR.get(), total % CEChlorAlkali.DIAPHRAGM_LIFE);
                head.electrodes.setStackInSlot(2, stack);
            }
        }
        return bonus;
    }

    public void selectLoad(int percent) {
        if (!formed()) validate();
        var owner = master();
        if (owner == null) return;
        owner.limit = Math.clamp(percent, 1, 100);
        owner.setChanged();owner.sendData();
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .45f, .6f);
    }

    public void setRunning(boolean start) {
        if (!formed()) validate();
        var owner = master();
        if (owner == null) return;
        owner.manualStop = !start;
        owner.setMotion(start);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .6f, start ? .7f : .55f);
    }

    private void setMotion(boolean down) {
        enabled = down;
        for (var head : heads) head.lower(down);
        setChanged();
        sendData();
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        if (controller != null) tag.putLong("Controller", controller.asLong());
        tag.putBoolean("PositiveAtZero", positiveAtZero);
        tag.putBoolean("ManualStop", manualStop);
        tag.putBoolean("Enabled", enabled);tag.putInt("Limit", limit);tag.putDouble("HeadJoules", joules);tag.putDouble("Consumed", consumed);
        if (!clientPacket) return;
        tag.putInt("LocalRunning", localRunning);tag.putString("Status", status);tag.putInt("Running", running);tag.putInt("Plates", plates);tag.putInt("StainlessSteel", stainlessSteel);
        tag.putDouble("Watts", watts);tag.putDouble("Volts", volts);tag.putDouble("Amps", amps);
        tag.putInt("CathodeRate", cathodeRate);tag.putInt("AnodeRate", anodeRate);tag.putInt("SodaRate", sodaRate);tag.putInt("MetalRate", metalRate);tag.putInt("RecoveredAcidRate", recoveredAcidRate);
        if (formed()) { tag.putInt("Length", structure.length());tag.putLong("Minimum", structure.minimum().asLong()); }
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        controller = worldPosition;
        positiveAtZero = tag.getBoolean("PositiveAtZero");
        manualStop = tag.getBoolean("ManualStop") || tag.getBoolean("EmergencyStop");
        enabled = tag.getBoolean("Enabled") && !manualStop;limit = tag.contains("Limit") ? Math.clamp(tag.getInt("Limit"), 1, 100) : 100;
        // Legacy Joules represented pooled row credit. Only the new per-head field can be spent.
        double saved = tag.getDouble("HeadJoules"), total = tag.getDouble("Consumed");
        joules = Double.isFinite(saved) ? Math.clamp(saved, 0, ElectrolysisProcess.BUFFER_JOULES) : 0;
        consumed = Double.isFinite(total) ? Math.max(0, total) : 0;
        if (!clientPacket) { structure = null;cells = List.of();heads = List.of();return; }
        localRunning = tag.getInt("LocalRunning");status = tag.getString("Status");running = tag.getInt("Running");plates = tag.getInt("Plates");stainlessSteel = tag.getInt("StainlessSteel");
        watts = tag.getDouble("Watts");volts = tag.getDouble("Volts");amps = tag.getDouble("Amps");
        cathodeRate = tag.getInt("CathodeRate");anodeRate = tag.getInt("AnodeRate");sodaRate = tag.getInt("SodaRate");metalRate = tag.getInt("MetalRate");recoveredAcidRate = tag.getInt("RecoveredAcidRate");
        if (tag.contains("Length")) {
            var facing = ElectrodeHeadBlock.endFace(getBlockState());
            var minimum = BlockPos.of(tag.getLong("Minimum"));
            int length = Math.clamp(tag.getInt("Length"), 1, ElectrolysisStructure.MAX_LENGTH);
            var positions = new ArrayList<BlockPos>();
            for (int n = 0; n < length; n++) positions.add(minimum.relative(facing.getAxis() == net.minecraft.core.Direction.Axis.X ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.SOUTH, n));
            var racks = ElectrolysisStructure.heads(positions);
            structure = new ElectrolysisStructure(worldPosition, facing, minimum, length, List.copyOf(positions), List.of(worldPosition), racks);
            cells = positions.stream().map(pos -> level.getBlockEntity(pos)).filter(be -> be instanceof ElectrolysisCellBlockEntity)
                .map(be -> (ElectrolysisCellBlockEntity) be).toList();
            heads = racks.stream().map(pos -> level.getBlockEntity(pos)).filter(be -> be instanceof ElectrodeHeadBlockEntity)
                .map(be -> (ElectrodeHeadBlockEntity) be).toList();
        } else { structure = null;cells = List.of();heads = List.of(); }
    }

    public void ponderVisual(boolean complete) {
        validate();enabled = true;
        plates = heads.stream().mapToInt(ElectrodeHeadBlockEntity::plates).sum();
        stainlessSteel = heads.stream().mapToInt(ElectrodeHeadBlockEntity::stainlessSteel).sum();
        var recipe = process();
        running = complete ? 0 : (int) (plates * limit / 100d);watts = complete || recipe == null ? 0 : ElectrolysisProcess.work(plates * limit / 100d, stainlessSteel) * 20;volts = complete ? 0 : 400;amps = complete ? 0 : watts / 400;
        cathodeRate = recipe == null ? 0 : running * recipe.cathodeAmount();anodeRate = recipe != null && recipe.anodeGas() && !recipe.electrowinning() ? running : 0;sodaRate = recipe == null ? 0 : running * recipe.soda();metalRate = recipe == null ? 0 : running * recipe.metalAmount();recoveredAcidRate = recipe == null ? 0 : running * recipe.recoveredAmount();
        for (var head : heads) ((ElectrolysisControllerBlockEntity) head).localRunning = complete ? 0 : head.plates();
        status = complete ? "idle" : "running";
    }

    public Component electricalReading() {
        return Component.translatable("electrolysis.electric", number(volts), number(amps()), number(watts / 1000));
    }

    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var owner = master();
        if (owner != null && owner != this) return owner.readout();
        boolean running = this.running > 0;
        int capacity = cells.size() * ElectrolysisCellBlockEntity.CAPACITY;
        var tanks = List.of(GoggleSpec.slot("feed", fluid(0), capacity), GoggleSpec.slot("cathode", fluid(1), capacity), GoggleSpec.slot("anode", fluid(2), capacity), GoggleSpec.slot("soda", fluid(3), capacity));
        var items = List.of(GoggleSpec.text("plates", plates, plateCapacity()), GoggleSpec.text("metal", metalStored()));
        var text = Component.translatable("electrolysis.status." + status);
        var equipment = GoggleSpec.joined(electricalReading(), GoggleSpec.text("load", limit));
        return GoggleSpec.readout(running, status, GoggleSpec.why(status, "electrolysis.status."), running ? text : null, -1, tanks, GoggleSpec.kelvinOf(fluid(0)), GoggleSpec.pascalOf(fluid(0)), equipment, this).items(items);
    }
    private static String number(double value) { return String.format(Locale.ROOT, "%.1f", value); }
}
