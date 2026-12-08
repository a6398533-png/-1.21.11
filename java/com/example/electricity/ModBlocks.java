package com.example.electricity;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.state.property.Properties;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class ModBlocks {
    private ModBlocks() {}

    public static final Block COPPER_WIRE = block("copper_wire", ElectricBlocks.WireBlock::new,
            AbstractBlock.Settings.create().strength(0.5f).sounds(BlockSoundGroup.METAL).nonOpaque(), 3);

    public static final Block POWER_SWITCH = block("power_switch", ElectricBlocks.SwitchBlock::new,
            AbstractBlock.Settings.create().strength(1.5f).sounds(BlockSoundGroup.METAL), 2);

    public static final Block FUEL_GENERATOR = block("fuel_generator", ElectricBlocks.FuelGeneratorBlock::new,
            AbstractBlock.Settings.create().strength(3.0f).sounds(BlockSoundGroup.METAL)
                    .luminance(s -> s.get(Properties.LIT) ? 8 : 0), 3);

    public static final Block HAND_CRANK = block("hand_crank", ElectricBlocks.HandCrankBlock::new,
            AbstractBlock.Settings.create().strength(2.0f).sounds(BlockSoundGroup.WOOD), 2);

    public static final Block SOLAR_PANEL = block("solar_panel", ElectricBlocks.SolarPanelBlock::new,
            AbstractBlock.Settings.create().strength(2.0f).sounds(BlockSoundGroup.GLASS), 2);

    public static final Block WIND_TURBINE = block("wind_turbine", ElectricBlocks.WindTurbineBlock::new,
            AbstractBlock.Settings.create().strength(2.5f).sounds(BlockSoundGroup.METAL), 3);

    public static final Block BATTERY = block("battery", ElectricBlocks.BatteryBlock::new,
            AbstractBlock.Settings.create().strength(3.0f).sounds(BlockSoundGroup.METAL), 3);

    public static final Block ELECTRIC_LAMP = block("electric_lamp", ElectricBlocks.LampBlock::new,
            AbstractBlock.Settings.create().strength(0.5f).sounds(BlockSoundGroup.GLASS)
                    .luminance(s -> s.get(Properties.POWERED) ? 15 : 0), 2);

    public static final Block HEATER = block("heater", ElectricBlocks.HeaterBlock::new,
            AbstractBlock.Settings.create().strength(2.0f).sounds(BlockSoundGroup.METAL)
                    .luminance(s -> s.get(Properties.POWERED) ? 6 : 0), 3);

    public static final Block SIREN = block("siren", ElectricBlocks.SirenBlock::new,
            AbstractBlock.Settings.create().strength(1.5f).sounds(BlockSoundGroup.METAL), 2);

    public static final Block SHOCK_FENCE = block("shock_fence", ElectricBlocks.ShockFenceBlock::new,
            AbstractBlock.Settings.create().strength(2.0f).sounds(BlockSoundGroup.METAL), 2);

    public static final Block RELAY = block("relay", ElectricBlocks.RelayBlock::new,
            AbstractBlock.Settings.create().strength(1.5f).sounds(BlockSoundGroup.METAL), 3);

    public static final Item MULTIMETER = multimeter();

    private static Identifier id(String name) {
        return Identifier.of(ElectricityMod.MOD_ID, name);
    }

    /** Подпись в описании предмета: строки tooltip.electricity.<имя>.<номер> в lang-файлах. */
    private static LoreComponent lore(String name, int lines) {
        List<Text> list = new ArrayList<>();
        for (int i = 0; i < lines; i++) {
            list.add(Text.translatable("tooltip." + ElectricityMod.MOD_ID + "." + name + "." + i)
                    .setStyle(Style.EMPTY.withColor(Formatting.GRAY).withItalic(false)));
        }
        return new LoreComponent(list);
    }

    private static <T extends Block> T block(String name, Function<AbstractBlock.Settings, T> factory,
                                              AbstractBlock.Settings settings, int tooltipLines) {
        RegistryKey<Block> blockKey = RegistryKey.of(RegistryKeys.BLOCK, id(name));
        T block = factory.apply(settings.registryKey(blockKey));
        Registry.register(Registries.BLOCK, blockKey, block);

        RegistryKey<Item> itemKey = RegistryKey.of(RegistryKeys.ITEM, id(name));
        Item.Settings itemSettings = new Item.Settings()
                .registryKey(itemKey)
                .component(DataComponentTypes.LORE, lore(name, tooltipLines));
        Registry.register(Registries.ITEM, itemKey, new BlockItem(block, itemSettings));
        return block;
    }

    private static Item multimeter() {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, id("multimeter"));
        Item item = new MultimeterItem(new Item.Settings()
                .registryKey(key)
                .maxCount(1)
                .component(DataComponentTypes.LORE, lore("multimeter", 2)));
        return Registry.register(Registries.ITEM, key, item);
    }

    public static void init() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.REDSTONE).register(entries -> {
            entries.add(COPPER_WIRE);
            entries.add(POWER_SWITCH);
            entries.add(FUEL_GENERATOR);
            entries.add(HAND_CRANK);
            entries.add(SOLAR_PANEL);
            entries.add(WIND_TURBINE);
            entries.add(BATTERY);
            entries.add(ELECTRIC_LAMP);
            entries.add(HEATER);
            entries.add(SIREN);
            entries.add(SHOCK_FENCE);
            entries.add(RELAY);
            entries.add(MULTIMETER);
        });
    }
}
