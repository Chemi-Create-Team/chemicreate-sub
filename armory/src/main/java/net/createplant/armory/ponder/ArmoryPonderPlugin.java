package net.createplant.armory.ponder;

import net.createplant.CreatePlant;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

public class ArmoryPonderPlugin implements PonderPlugin {
    @Override
    public String getModId() {
        return CreatePlant.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(CreatePlant.location("fire_extinguisher"), CreatePlant.location("flamethrower"), CreatePlant.location("chemical_sprayer"))
            .addStoryBoard("plant/portable_sprayers", PortableSprayerPonderScenes::tools);
        helper.forComponents(CreatePlant.location("chemical_sprayer"), CreatePlant.location("liquid_fertilizer_bucket"))
            .addStoryBoard("plant/liquid_fertilizer", CropSprayerPonderScenes::fertilize);
        helper.forComponents(CreatePlant.location("steam_gun")).addStoryBoard("plant/steam_gun", SteamGunPonderScenes::controls);
        helper.forComponents(CreatePlant.location("steam_hammer")).addStoryBoard("plant/steam_hammer", SteamHammerPonderScenes::controls);
    }
}
