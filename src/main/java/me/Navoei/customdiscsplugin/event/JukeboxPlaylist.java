package me.Navoei.customdiscsplugin.event;

import me.Navoei.customdiscsplugin.CustomDiscs;
import me.Navoei.customdiscsplugin.JukeboxStateManager;
import me.Navoei.customdiscsplugin.PlayerManager;
import me.Navoei.customdiscsplugin.VoicePlugin;
import me.Navoei.customdiscsplugin.utils.TypeChecker;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.event.block.JukeboxPlaylistAdvanceEvent;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.Jukebox;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.nio.file.Path;
import java.util.List;

public class JukeboxPlaylist implements Listener {

    static CustomDiscs plugin = CustomDiscs.getInstance();
    static PlayerManager playerManager = PlayerManager.instance();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlaylistAdvance(JukeboxPlaylistAdvanceEvent event) {
        Block block = event.getBlock();

        if (playerManager.isAudioPlayerPlaying(block.getLocation())) {
            if (TypeChecker.isCustomMusicDisc(event.getCurrentDisc())) {
                event.setCancelled(true);
                return;
            }
            playerManager.stopDisc(block);
        }

        if (!playDisc(block, event.getNextDisc())) return;

        plugin.getServer().getRegionScheduler().run(plugin, block.getLocation(), task -> {
            if (block.getState() instanceof Jukebox jukebox) {
                JukeboxStateManager.start(jukebox);
            }
        });
    }

    public static boolean isLoopingSingleDisc(Block block) {
        if (!(block.getBlockData() instanceof org.bukkit.block.data.type.Jukebox jukeboxData) || !jukeboxData.isPlaylistMode()) return false;
        if (!(block.getRelative(BlockFace.UP).getState(false) instanceof Container container)) return false;

        for (ItemStack itemStack : container.getInventory()) {
            if (itemStack != null && itemStack.hasData(DataComponentTypes.JUKEBOX_PLAYABLE)) return false;
        }
        return true;
    }

    public static boolean handleCustomDiscReplay(Block block) {
        if (!(block.getState() instanceof Jukebox jukebox) || !TypeChecker.isCustomMusicDisc(jukebox.getRecord())) return false;
        if (playerManager.isAudioPlayerPlaying(block.getLocation())) return true;
        if (!isLoopingSingleDisc(block) || !playDisc(block, jukebox.getRecord())) return false;

        jukebox.stopPlaying();
        return true;
    }

    public static boolean playDisc(Block block, ItemStack disc) {
        if (!TypeChecker.isCustomMusicDisc(disc)) return false;

        PersistentDataContainer persistentDataContainer = disc.getItemMeta().getPersistentDataContainer();
        String soundFileName = persistentDataContainer.get(new NamespacedKey(plugin, "customdisc"), PersistentDataType.STRING);
        Path soundFilePath = Path.of(plugin.getDataFolder().getPath(), "musicdata", soundFileName);
        if (!soundFilePath.toFile().exists()) {
            plugin.getLogger().warning("Sound file not found: " + soundFileName);
            return false;
        }

        float range = plugin.musicDiscDistance;
        Float discRange = persistentDataContainer.get(new NamespacedKey(plugin, "range"), PersistentDataType.FLOAT);
        if (discRange != null) {
            range = Math.min(discRange, plugin.musicDiscMaxDistance);
        }

        String songName = "";
        List<Component> discLore = disc.lore();
        if (discLore != null && !discLore.isEmpty()) {
            songName = PlainTextComponentSerializer.plainText().serialize(discLore.getFirst());
        }

        JukeboxStateManager.markJukeboxPending(block.getLocation());
        playerManager.playAudio(VoicePlugin.voicechatServerApi, soundFilePath, block, songName, range);
        return true;
    }

}
