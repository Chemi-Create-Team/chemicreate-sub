package net.createkombinat.client;

import net.createkombinat.dcs.PidSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;

/** The client end of the P&ID packets. Only called from the client: the block asks it on the logical client, the S2C handler runs there. */
public final class DcsClient {
    private DcsClient() { }

    /** Opens the P&ID screen of a terminal slot. */
    public static void openPid(BlockPos terminal,int slot) { Minecraft.getInstance().setScreen(new PidControlScreen(terminal,slot)); }

    public static void onSnapshot(PidSnapshot snapshot) { if (Minecraft.getInstance().screen instanceof PidControlScreen screen) screen.accept(snapshot); }
}
