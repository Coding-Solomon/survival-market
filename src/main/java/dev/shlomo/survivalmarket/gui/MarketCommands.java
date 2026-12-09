package dev.shlomo.survivalmarket.gui;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;

/** Vanilla-compatible commands; no client mod or custom screen is required. */
public final class MarketCommands {
	private MarketCommands() {
	}

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("market").then(Commands.literal("search")
				.then(Commands.argument("keyword", StringArgumentType.greedyString()).executes(context -> {
					String query = StringArgumentType.getString(context, "keyword");
					return MarketMenus.openSearch(context.getSource().getPlayerOrException(), query) ? 1 : 0;
				})))));
	}
}
