package net.createplant.armory;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(CreateRnrArmory.MOD_ID)
public class CreateRnrArmory {
    public static final String MOD_ID = "create_rnr_armory";

    public CreateRnrArmory(IEventBus modEventBus, ModContainer container) {
        net.createplant.armory.registry.CEArmory.register(modEventBus);
        net.createplant.armory.registry.ArmoryCreativeTabs.register(modEventBus);
        if (FMLEnvironment.dist.isClient()) net.createplant.armory.client.ArmoryClient.init(modEventBus);
    }
}
