package net.createplant.client;

import java.util.LinkedHashSet;
import java.util.UUID;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import net.createmod.catnip.data.Couple;
import net.createplant.block.InstrumentBoardBlock;
import net.createplant.block.entity.InstrumentBoardBlockEntity;
import net.createplant.block.entity.InstrumentLinkBlockEntity;
import net.createplant.control.ProcessMeasurement;
import net.createplant.dcs.DeviceType;
import net.createplant.dcs.PlantNetworkSavedData;
import net.createplant.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The second instrument board of the ammonia line's control room, on its inner south wall facing north (the first is on the north wall): an instrument
 * link on the main equipment of the petrochemical and potion areas, on its own frequency, lays the two areas out on it as they stand.
 */
final class KombinatControlRoom implements KombinatPlaytestWorld.Section {
    private static final Logger LOG = LoggerFactory.getLogger(KombinatControlRoom.class);
    private static final int Y = KombinatPlaytestWorld.Y, WIDTH = 24, HEIGHT = 7;
    private static final ItemStack FREQ_A = new ItemStack(Items.RED_DYE), FREQ_B = new ItemStack(Items.IRON_INGOT);
    private static final UUID NETWORK = InstrumentLinkBlockEntity.networkOf(Couple.create(Frequency.of(FREQ_A), Frequency.of(FREQ_B)));
    private ServerLevel level;
    private BlockPos panel;
    private InstrumentBoardBlockEntity board;
    private boolean reported;

    public String name() { return "control-room"; }

    /** Stands in the room, looking west along both boards. */
    public double[] view() { return new double[] {40, 1, 14, 22, 2, 14}; }

    public void build(ServerLevel lvl) {
        level = lvl;
        for (int x = 13; x < 13 + WIDTH; x++) for (int y = 0; y < HEIGHT; y++) {
            BlockPos pos = new BlockPos(x, Y + y, 19);
            PlaytestPlant.require(level.getBlockState(pos).isAir(), "The south board's place is taken by " + level.getBlockState(pos) + " at " + pos.toShortString());
            level.setBlock(pos, CEHeating.INSTRUMENT_BOARD.get().defaultBlockState().setValue(InstrumentBoardBlock.FACING, Direction.NORTH), 3);
        }
        var masters = new LinkedHashSet<BlockPos>();
        scan(masters, 0, 130, -130, -26);
        scan(masters, 0, 100, 26, 80);
        int placed = 0;
        for (var master : masters) {
            try { AmmoniaGunpowderPlaytestWorld.mount(master, false, FREQ_A, FREQ_B); placed++; }
            catch (IllegalStateException crowded) { LOG.warn("CONTROL no free cell for a link at {} {}", master.toShortString(), level.getBlockState(master)); }
        }
        KombinatPlaytestWorld.REPORT.put("controlLinks", placed + "/" + masters.size());
    }

    /** Every column, tower, vessel, tank and exchanger in the area, once; pumps are part of their line and burners of the tower they heat. */
    private void scan(LinkedHashSet<BlockPos> masters, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = -1; y <= 16; y++) {
            var master = ProcessMeasurement.master(level, new BlockPos(x, Y + y, z));
            if (master == null || masters.contains(master)) continue;
            var be = level.getBlockEntity(master);
            // Spouts, basins and the like are not read, and a link beside a basin would take the place its outlet needs.
            var type = DeviceType.classify(be);
            if (type == DeviceType.PUMP || type == DeviceType.EQUIPMENT || be instanceof BlazeBurnerBlockEntity) continue;
            masters.add(master);
        }
    }

    public void tick(ServerLevel lvl, long serverTicks) {
        // The scan reads the fluid in the pipes to pass through the unmonitored machines, so lay the board out once the areas are running.
        if (serverTicks == 1000) {
            var data = PlantNetworkSavedData.get(lvl.getServer());
            data.rescan(lvl, data.network(NETWORK));
            // The blocks group on the tick after they are placed; the controller is the one that knows its size.
            for (int x = 13; x < 13 + WIDTH && panel == null; x++) if (lvl.getBlockEntity(new BlockPos(x, Y, 19)) instanceof InstrumentBoardBlockEntity screen && screen.isController()) panel = screen.getBlockPos();
            PlaytestPlant.require(panel != null, "The south instrument board did not join");
            board = AmmoniaGunpowderPlaytestWorld.layoutBoard(panel, FREQ_A, FREQ_B, WIDTH, HEIGHT);
            KombinatPlaytestWorld.REPORT.put("graphicPanelNodes (control south board)", board.nodes.size());
        }
    }

    /** Done once the board stands and every other area is done, when it reports how it lays the areas out. */
    public boolean done() {
        if (board == null || !KombinatPlaytestWorld.sectionsDone(this)) return false;
        if (!reported) {
            reported = true;
            KombinatPlaytestWorld.REPORT.put("controlBoardNodes", board.nodes.size());
            KombinatPlaytestWorld.REPORT.put("controlBoardFlowingLines", board.edges.stream().filter(e -> e.flowing()).count() + "/" + board.edges.size());
            KombinatPlaytestWorld.REPORT.put("controlBoardPairsOutOfPlace", AmmoniaGunpowderPlaytestWorld.pairsOutOfPlace(board));
            KombinatPlaytestWorld.REPORT.put("controlBoardOverlaps", AmmoniaGunpowderPlaytestWorld.overlaps(board));
        }
        return true;
    }
}
