package net.createkombinat.registry;

import java.util.function.Supplier;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.createkombinat.item.BatteryBlockItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Standalone lead-acid battery cells that join the Electro Energetics circuit. */
public final class CEBattery {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateKombinat.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateKombinat.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredBlock<BatteryTerminalBlock> LEAD_ACID_TERMINAL = terminal("lead_acid_battery", BatteryChemistry.LEAD_ACID);
    public static final DeferredItem<Item> EMPTY_LEAD_ACID_BATTERY = ITEMS.register("empty_lead_acid_battery", () -> new Item(new Item.Properties()) {
        // Crafting is the first of two steps. Spout filling replaces this item.
        @Override public boolean isBarVisible(ItemStack stack) { return true; }
        @Override public int getBarWidth(ItemStack stack) { return 7; }
        @Override public int getBarColor(ItemStack stack) { return 0xFFC400; }
    });
    public static final Supplier<BlockEntityType<BatteryTerminalBlockEntity>> TERMINAL_ENTITY = TYPES.register("battery_terminal",
        () -> BlockEntityType.Builder.of(BatteryTerminalBlockEntity::new, LEAD_ACID_TERMINAL.get()).build(null));
    private CEBattery() { }

    private static DeferredBlock<BatteryTerminalBlock> terminal(String name, BatteryChemistry chemistry) {
        var block = BLOCKS.registerBlock(name, properties -> new BatteryTerminalBlock(properties, chemistry), BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion());
        ITEMS.register(name, () -> new BatteryBlockItem(block.get(), new Item.Properties()));
        return block;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);ITEMS.register(bus);TYPES.register(bus);
        bus.addListener(BatteryTerminalBlockEntity::registerCapabilities);
    }
}
