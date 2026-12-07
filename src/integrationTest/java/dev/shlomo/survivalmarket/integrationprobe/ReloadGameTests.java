package dev.shlomo.survivalmarket.integrationprobe;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.gui.MarketMenu;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;

/** Executes the real /reload command and checks atomic catalog fallback without accepting EULA. */
public final class ReloadGameTests {
	public ReloadGameTests() {
	}

	@GameTest(maxTicks = 300)
	public void realCommandReloadAndInvalidRollback(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		Path catalog = FabricLoader.getInstance().getGameDir().resolve(
			"world/datapacks/survival-market-expansion/data/survivalmarket/market/products/expansion.json"
		);
		String original = Files.readString(catalog, StandardCharsets.UTF_8);
		String invalid = original.replaceFirst("\"initialStock\"\\s*:\\s*32", "\"initialStock\": 0");
		helper.assertTrue(!invalid.equals(original), "Could not construct invalid reload fixture");
		try {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
			helper.assertValueEqual(197, MarketRuntime.catalog().catalog().size(), "Valid /reload catalog size");
			helper.assertTrue(server.getPlayerList().getPlayers().stream()
				.noneMatch(player -> player.containerMenu instanceof MarketMenu), "Reload must close stale market menus");

			Files.writeString(catalog, invalid, StandardCharsets.UTF_8);
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
			helper.assertValueEqual(197, MarketRuntime.catalog().catalog().size(), "Invalid /reload must keep previous catalog");
			helper.assertTrue(MarketRuntime.catalog().catalog().find("expansion_minecraft_charcoal").isPresent(),
				"Invalid /reload removed a previously valid product");

			Files.writeString(catalog, original, StandardCharsets.UTF_8);
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
			helper.assertValueEqual(197, MarketRuntime.catalog().catalog().size(), "Restored /reload catalog size");

			var state = MarketStateStore.get(server);
			long savedStock = state.stall(StallType.MINER).orElseThrow().stock("expansion_minecraft_charcoal");
			var ledgerBefore = state.ledgerSnapshot();
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack(), "datapack disable \"file/survival-market-expansion\""
			);
			helper.assertValueEqual(125, MarketRuntime.catalog().catalog().size(), "Disabled data-pack catalog size");
			helper.assertValueEqual(savedStock,
				state.stall(StallType.MINER).orElseThrow().stock("expansion_minecraft_charcoal"),
				"Disabled data-pack must retain saved stock");
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack(), "datapack enable \"file/survival-market-expansion\""
			);
			helper.assertValueEqual(197, MarketRuntime.catalog().catalog().size(), "Re-enabled data-pack catalog size");
			helper.assertValueEqual(savedStock,
				state.stall(StallType.MINER).orElseThrow().stock("expansion_minecraft_charcoal"),
				"Re-enabled data-pack must restore the same saved stock");
			helper.assertValueEqual(ledgerBefore, state.ledgerSnapshot(), "Data-pack toggles changed the coin ledger");
			SurvivalMarketMod.LOGGER.info("Real /reload command and invalid catalog rollback passed");
			helper.succeed();
		} finally {
			Files.writeString(catalog, original, StandardCharsets.UTF_8);
		}
	}
}
