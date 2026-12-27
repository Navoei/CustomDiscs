package me.Navoei.customdiscsplugin.utils;

import me.Navoei.customdiscsplugin.CustomDiscs;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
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
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public class HornUtils {

    private HornUtils() {}

    public static MusicInstrument createSilentInstrument(String songName) {
        return createSilentInstrument(Component.text(songName, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
    }

    private static MusicInstrument createSilentInstrument(Component description) {
        return MusicInstrument.create(builder -> {
            builder.copyFrom(InstrumentKeys.ADMIRE_GOAT_HORN)
                    .description(description)
                    .range(256.0f)
                    .duration(1.0f)
                    .soundEvent(sound -> sound.empty().location(Key.key("minecraft", "intentionally_empty")));
        });
    }

    public static boolean repairCustomHorn(ItemStack item) {
        if (item == null || item.getType() != Material.GOAT_HORN) return false;

        String fileName = item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(CustomDiscs.getInstance(), "customhorn"), PersistentDataType.STRING);
        if (fileName == null) return false;

        MusicInstrument instrument = item.getData(DataComponentTypes.INSTRUMENT);
        if (instrument != null) {
            NamespacedKey instrumentKey = RegistryAccess.registryAccess().getRegistry(RegistryKey.INSTRUMENT).getKey(instrument);
            if (instrumentKey == null) return false;
        }

        String songName = getSongNameFromFile(fileName);
        Component convertedName = getConvertedHornName(item, songName);

        MusicInstrument repairedInstrument;
        if (convertedName != null) {
            repairedInstrument = createSilentInstrument(convertedName);
        } else if (CustomDiscs.getInstance().hornRepairNameMode.equals("custom")) {
            repairedInstrument = createSilentInstrument(CustomDiscs.getInstance().hornRepairCustomName);
        } else {
            repairedInstrument = createSilentInstrument(songName);
        }

        item.setData(DataComponentTypes.INSTRUMENT, repairedInstrument);
        return true;
    }

    public static void repairInventory(Inventory inventory) {
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack itemStack = inventory.getItem(i);
            if (!repairCustomHorn(itemStack)) continue;
            inventory.setItem(i, itemStack);
        }
    }

    private static Component getConvertedHornName(ItemStack item, String songName) {
        PersistentDataContainer persistentDataContainer = item.getItemMeta().getPersistentDataContainer();
        NamespacedKey convertedKey = new NamespacedKey("audioplayer2customdiscs", "converted");
        if (!persistentDataContainer.has(convertedKey)) return null;

        boolean isUUID = songName.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
        if (!isUUID) return null;

        ItemLore itemLore = item.getData(DataComponentTypes.LORE);
        if (itemLore != null && !itemLore.lines().isEmpty()) {
            return itemLore.lines().get(0);
        }
        return item.getData(DataComponentTypes.CUSTOM_NAME);
    }

    private static String getSongNameFromFile(String fileName) {
        int lastSlashIndex = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        String songName = fileName.substring(lastSlashIndex + 1);

        int lastDotIndex = songName.lastIndexOf('.');
        return lastDotIndex > 0 ? songName.substring(0, lastDotIndex) : songName;
    }

}