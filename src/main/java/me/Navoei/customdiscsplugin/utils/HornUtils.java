package me.Navoei.customdiscsplugin.utils;

import me.Navoei.customdiscsplugin.CustomDiscs;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.InstrumentKeys;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import org.bukkit.Material;
import org.bukkit.MusicInstrument;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public class HornUtils {

    private HornUtils() {}

    public static MusicInstrument createSilentInstrument(String songName) {
        return createSilentInstrument(Component.text(songName, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false), 256.0f, 1.0f);
    }

    private static MusicInstrument createSilentInstrument(Component description, float range, float duration) {
        return MusicInstrument.create(builder -> {
            builder.copyFrom(InstrumentKeys.ADMIRE_GOAT_HORN)
                    .description(description)
                    .range(range)
                    .duration(duration)
                    .soundEvent(sound -> sound.empty().location(Key.key("minecraft", "intentionally_empty")));
        });
    }

    public static boolean convertHorn(ItemStack item) {
        if (item == null || item.getType() != Material.GOAT_HORN) return false;
        if (!item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey(CustomDiscs.getInstance(), "customhorn"), PersistentDataType.STRING)) return false;

        MusicInstrument instrument = item.getData(DataComponentTypes.INSTRUMENT);
        if (instrument == null) return false;

        NamespacedKey instrumentKey = RegistryAccess.registryAccess().getRegistry(RegistryKey.INSTRUMENT).getKey(instrument);
        if (instrumentKey != null) return false;

        NamespacedKey soundKey = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).getKey(instrument.getSound());
        if (soundKey == null) return false;

        item.setData(DataComponentTypes.INSTRUMENT, createSilentInstrument(instrument.description(), instrument.getRange(), instrument.getDuration()));
        return true;
    }

    public static void convertInventory(Inventory inventory) {
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack itemStack = inventory.getItem(i);
            if (!convertHorn(itemStack)) continue;
            inventory.setItem(i, itemStack);
        }
    }

}
