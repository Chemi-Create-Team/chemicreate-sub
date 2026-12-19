package net.createkombinat.registry;

import java.util.function.Supplier;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import net.createkombinat.CreateKombinat;
import net.createkombinat.compat.display.MachineDisplaySource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CEDisplays {
    private static final DeferredRegister<DisplaySource> SOURCES=DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE,CreateKombinat.MOD_ID);
    public static final Supplier<DisplaySource> MACHINE=SOURCES.register("machine",MachineDisplaySource::new);
    public static final Supplier<DisplaySource> MIXTURE=SOURCES.register("mixture",net.createkombinat.compat.display.MixtureDisplaySource::new);
    private CEDisplays() { }

    public static void register(IEventBus bus) {
        SOURCES.register(bus);
        bus.addListener((FMLCommonSetupEvent event)->event.enqueueWork(()->{
            for (var block:BuiltInRegistries.BLOCK) {
                if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(CreateKombinat.MOD_ID)
                    && block.defaultBlockState().hasBlockEntity()) DisplaySource.BY_BLOCK.add(block,MACHINE.get());
            }
            DisplaySource.BY_BLOCK.add(CETransport.STIRRED_TANK.get(),MIXTURE.get());DisplaySource.BY_BLOCK.add(CETransport.COVERED_STIRRED_TANK.get(),MIXTURE.get());
            DisplaySource.BY_BLOCK.add(com.simibubi.create.AllBlocks.FLUID_TANK.get(),MIXTURE.get());
            for(var block:java.util.List.of(CETransport.CRYOGENIC_TANK.get(),CETransport.CRYOGENIC_TANK_2X2.get(),CETransport.CRYOGENIC_TANK_3X3.get()))DisplaySource.BY_BLOCK.add(block,MIXTURE.get());
            DisplaySource.BY_BLOCK.add(com.simibubi.create.AllBlocks.FLUID_TANK.get(),MACHINE.get());
            DisplaySource.BY_BLOCK.add(com.simibubi.create.AllBlocks.BASIN.get(),MACHINE.get());
            DisplaySource.BY_BLOCK_ENTITY.add(com.simibubi.create.AllBlockEntityTypes.SMART_FLUID_PIPE.get(),MACHINE.get());
            DisplaySource.BY_BLOCK_ENTITY.add(com.simibubi.create.AllBlockEntityTypes.FLUID_VALVE.get(),MACHINE.get());
            DisplaySource.BY_BLOCK_ENTITY.add(com.simibubi.create.AllBlockEntityTypes.FLUID_PIPE.get(),MACHINE.get());
            DisplaySource.BY_BLOCK_ENTITY.add(com.simibubi.create.AllBlockEntityTypes.ENCASED_FLUID_PIPE.get(),MACHINE.get());
            DisplaySource.BY_BLOCK_ENTITY.add(com.simibubi.create.AllBlockEntityTypes.GLASS_FLUID_PIPE.get(),MACHINE.get());
        }));
    }
}
