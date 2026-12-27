package me.Navoei.customdiscsplugin.command.SubCommands;

import me.Navoei.customdiscsplugin.CustomDiscs;
import me.Navoei.customdiscsplugin.utils.HornUtils;
import me.Navoei.customdiscsplugin.utils.TypeChecker;
import me.Navoei.customdiscsplugin.language.Lang;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.arguments.TextArgument;
import dev.jorel.commandapi.executors.CommandArguments;

import io.papermc.paper.datacomponent.DataComponentTypes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import org.bukkit.NamespacedKey;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class RenameSubCommand extends CommandAPICommand {
	private final CustomDiscs plugin;

	public RenameSubCommand(CustomDiscs plugin) {
		super("rename");
		this.plugin = plugin;

		this.withFullDescription("Rename the custom item in hand.");
		this.withUsage("/cd rename \"New name\"");
		this.withPermission("customdiscs.rename");

		this.withArguments(new TextArgument("songName"));

		this.executesPlayer(this::onCommandPlayer);
		this.executesConsole(this::onCommandConsole);
	}

	private int onCommandPlayer(Player player, CommandArguments arguments) {
		ItemStack heldItem = player.getInventory().getItemInMainHand();
		String songName = Objects.requireNonNull(arguments.getByClass("songName", String.class));

		if (TypeChecker.isCustomMusicDisc(heldItem)) {
			if (!CustomDiscs.isMusicDiscEnable()) { player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.CUSTOM_MUSIC_DISABLED.forPlayer(player))); return 1; }
			renameDisc(heldItem, songName);
		} else if (TypeChecker.isCustomHeadPlayer(player)) {
			if (!CustomDiscs.isCustomHeadEnable()) { player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.CUSTOM_HEAD_DISABLED.forPlayer(player))); return 1; }
			renameHead(heldItem, songName);
		} else if (TypeChecker.isCustomGoatHornPlayer(player)) {
			if (!CustomDiscs.isCustomHornEnable()) { player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.CUSTOM_HORN_DISABLED.forPlayer(player))); return 1; }
			heldItem.setData(DataComponentTypes.INSTRUMENT, HornUtils.createSilentInstrument(songName));
		} else {
			player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.REVERT_NOT_CUSTOM.forPlayer(player)));
			return 0;
		}

		player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.CREATE_CUSTOM_NAME.forPlayer(player).replace("%custom_name%", songName)));
		return 1;
	}

	private void renameDisc(ItemStack heldItem, String songName) {
		ItemMeta itemMeta = heldItem.getItemMeta();
		setSongLore(itemMeta, createSongLore(songName));
		heldItem.setItemMeta(itemMeta);
	}

	private void renameHead(ItemStack heldItem, String songName) {
		Component songLore = createSongLore(songName);
		ItemMeta itemMeta = heldItem.getItemMeta();
		setSongLore(itemMeta, songLore);

		PersistentDataContainer persistentDataContainer = itemMeta.getPersistentDataContainer();
		persistentDataContainer.set(new NamespacedKey(this.plugin, "headlore"), PersistentDataType.STRING, GsonComponentSerializer.gson().serialize(songLore));
		heldItem.setItemMeta(itemMeta);
	}

	private Component createSongLore(String songName) {
		return Component.text(songName, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
	}

	private void setSongLore(ItemMeta itemMeta, Component songLore) {
		List<Component> itemLore = new ArrayList<>();
		itemLore.add(songLore);

		List<Component> currentLore = itemMeta.lore();
		if (currentLore != null) {
			for (int i = 1; i < currentLore.size(); i++) {
				itemLore.add(currentLore.get(i));
			}
		}
		itemMeta.lore(itemLore);
	}

	private int onCommandConsole(ConsoleCommandSender executor, CommandArguments arguments) {
		executor.sendMessage(Component.text("Only players can use this command : '"+arguments.fullInput()+"'!", NamedTextColor.RED));
		return 1;
	}

}
