package dev.shlomo.survivalmarket.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class MarketGenerationConfigTest {
	@TempDir
	Path directory;

	@Test
	void missingFileCreatesDefault928CoinBudget() throws Exception {
		Path path = this.directory.resolve(MarketGenerationConfig.FILE_NAME);
		MarketGenerationConfig config = MarketGenerationConfig.load(path);
		assertEquals(MarketGenerationConfig.DEFAULT, config);
		assertEquals(new WorldBudgetPlan(32, 256, 640), config.toBudgetPlan());
		assertEquals(928, config.toBudgetPlan().totalCoins());
		assertTrue(Files.readString(path).contains("\"stallPrincipalPerStall\": 128"));
	}

	@Test
	void explicitValuesAreLoadedAsExactLongs() throws Exception {
		Path path = this.directory.resolve(MarketGenerationConfig.FILE_NAME);
		Files.writeString(path, "{\"startupChestCoins\":10,\"buriedCoins\":3,\"stallPrincipalPerStall\":7}");
		assertEquals(new WorldBudgetPlan(10, 3, 35), MarketGenerationConfig.load(path).toBudgetPlan());
	}

	@Test
	void invalidValuesAreRejectedInsteadOfRebudgeting() throws Exception {
		Path path = this.directory.resolve(MarketGenerationConfig.FILE_NAME);
		Files.writeString(path, "{\"startupChestCoins\":1.5}");
		assertThrows(IllegalArgumentException.class, () -> MarketGenerationConfig.load(path));
		Files.writeString(path, "{\"startupChestCoins\":-1}");
		assertThrows(IllegalArgumentException.class, () -> MarketGenerationConfig.load(path));
	}
}
