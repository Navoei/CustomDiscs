package me.Navoei.customdiscsplugin.event;

import me.Navoei.customdiscsplugin.utils.HornUtils;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

/* Temporary class to convert the goat horn data to a version-agnostic format - Will be removed on next release */
public class HornConvert implements Listener {

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        HornUtils.convertInventory(event.getPlayer().getInventory());
        HornUtils.convertInventory(event.getPlayer().getEnderChest());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        HornUtils.convertInventory(event.getInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        ItemStack item = event.getItem().getItemStack();
        if (HornUtils.convertHorn(item)) event.getItem().setItemStack(item);
    }

}
