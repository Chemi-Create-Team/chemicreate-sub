package net.createplant.armory.client;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

public class ArmoryClient {
    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ArmoryClient::clientSetup);
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.createmod.ponder.foundation.PonderIndex.addPlugin(new net.createplant.armory.ponder.ArmoryPonderPlugin()));
    }
}
