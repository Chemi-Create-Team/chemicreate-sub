package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class ThermalAssemblyGameTests {
    @GameTest(template="test_fractionation")
    public static void removedThermalRegistrationsAreAbsent(GameTestHelper h) {
        for(var name:new String[]{"industrial_heater","industrial_heater_burner","industrial_heater_chimney","heat_exchanger_support","heat_exchanger_casing","heat_exchanger_cover","heat_exchanger_tubes","reactor_preheater_core"}) {
            var id=CreateKombinat.location(name);
            h.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id) && !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id),"Removed equipment has no hidden block or item registration: "+id);
        }
        h.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(CreateKombinat.location("reactor_fluid_port")),"The old jacket endpoint entity is removed");
        h.succeed();
    }
}
