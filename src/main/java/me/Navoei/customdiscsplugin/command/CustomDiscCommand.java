package me.Navoei.customdiscsplugin.command;

import me.Navoei.customdiscsplugin.CustomDiscs;
import me.Navoei.customdiscsplugin.command.SubCommands.CreateSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.DownloadSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.ReloadSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.RenameSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.RevertCustomModelDataSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.RevertSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.SetCustomModelDataSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.SetHornCooldownSubCommand;
import me.Navoei.customdiscsplugin.command.SubCommands.SetRangeSubCommand;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.CommandPermission;
import dev.jorel.commandapi.executors.CommandArguments;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

public class CustomDiscCommand extends CommandAPICommand {

    public CustomDiscCommand(CustomDiscs plugin) {
		super("customdisc");

        this.withAliases("cd");
		this.withFullDescription("The custom discs command.");
		this.withPermission(CommandPermission.NONE);

		this.withSubcommand(new CreateSubCommand(plugin));
		this.withSubcommand(new DownloadSubCommand(plugin));
		this.withSubcommand(new ReloadSubCommand(plugin));
		this.withSubcommand(new RenameSubCommand(plugin));
		this.withSubcommand(new RevertCustomModelDataSubCommand(plugin));
		this.withSubcommand(new RevertSubCommand(plugin));
		this.withSubcommand(new SetCustomModelDataSubCommand(plugin));
		this.withSubcommand(new SetHornCooldownSubCommand(plugin));
		this.withSubcommand(new SetRangeSubCommand(plugin));

		this.executesPlayer(this::onCommandPlayer);
		this.executesConsole(this::onCommandConsole);
	}
	
	private int onCommandPlayer(Player player, CommandArguments arguments) {
        for (Component message : CustomDiscs.getHelpMessage()) {
            player.sendMessage(message);
        }
		
		return 1;
	}
	
	private int onCommandConsole(ConsoleCommandSender executor, CommandArguments arguments) {
		executor.sendMessage(Component.text("Only players can use this command : '"+arguments.fullInput()+"'!", NamedTextColor.RED));
		return 1;
	}

}