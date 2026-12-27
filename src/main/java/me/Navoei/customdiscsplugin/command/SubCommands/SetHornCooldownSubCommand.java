package me.Navoei.customdiscsplugin.command.SubCommands;

import me.Navoei.customdiscsplugin.CustomDiscs;
import me.Navoei.customdiscsplugin.utils.TypeChecker;
import me.Navoei.customdiscsplugin.language.Lang;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.arguments.IntegerArgument;
import dev.jorel.commandapi.executors.CommandArguments;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import org.bukkit.NamespacedKey;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Optional;

public class SetHornCooldownSubCommand extends CommandAPICommand {
	private final CustomDiscs plugin;
	
	public SetHornCooldownSubCommand(CustomDiscs plugin) {
		super("goatcooldown");
		this.plugin = plugin;
		
		this.withFullDescription("Set the cooldown for a custom goat horn (range from 1 to "+ this.plugin.hornMaxCooldown +" in ticks).");
		this.withUsage("/cd goatcooldown <cooldown>");
		this.withPermission("customdiscs.horncooldown");

		this.withArguments(new IntegerArgument("goatcooldown"));
		
		this.executesPlayer(this::onCommandPlayer);
		this.executesConsole(this::onCommandConsole);
	}
	
	private int onCommandPlayer(Player player, CommandArguments arguments) {
        if (!TypeChecker.isCustomGoatHornPlayer(player)) {
			player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.NOT_HOLDING_CUSTOM_GOAT_HORN.forPlayer(player)));
			return 0;
		}

		if (TypeChecker.isCustomGoatHornPlayer(player)) {
			if (!CustomDiscs.isCustomHornEnable()) { player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.CUSTOM_HORN_DISABLED.forPlayer(player))); return 1; }
		}

        int goatCooldown = Optional.ofNullable(arguments.getByClass("goatcooldown", Integer.class)).orElse(0);

        if (goatCooldown <= 0 || goatCooldown > this.plugin.hornMaxCooldown) {
                player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.INVALID_COOLDOWN.forPlayer(player).replace("%cooldown_value%", Integer.toString(this.plugin.hornMaxCooldown))));
                return 0;
        }

        ItemStack hornCopy = new ItemStack(player.getInventory().getItemInMainHand());
        ItemMeta itemMeta = hornCopy.getItemMeta();
        PersistentDataContainer persistentDataContainer = itemMeta.getPersistentDataContainer();

        persistentDataContainer.set(new NamespacedKey(this.plugin, "goat_horn_cooldown"), PersistentDataType.INTEGER, Math.min(goatCooldown, CustomDiscs.getInstance().hornMaxCooldown));
        player.getInventory().getItemInMainHand().setItemMeta(itemMeta);

        player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.PREFIX.forPlayer(player) + Lang.CREATE_CUSTOM_GOAT_COOLDOWN.forPlayer(player).replace("%custom_goat_cooldown%", Integer.toString(goatCooldown))));
                
		return 1;
	}
	
	private int onCommandConsole(ConsoleCommandSender executor, CommandArguments arguments) {
		executor.sendMessage(Component.text("Only players can use this command : '"+arguments.fullInput()+"'!", NamedTextColor.RED));
		return 1;
	}

}