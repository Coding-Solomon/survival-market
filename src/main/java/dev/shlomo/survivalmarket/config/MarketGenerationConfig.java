package dev.shlomo.survivalmarket.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.stall.StallType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public record MarketGenerationConfig(long startupChestCoins, long buriedCoins, long stallPrincipalPerStall) {
	public static final String FILE_NAME = "survival-market-generation.json";
	public static final MarketGenerationConfig DEFAULT = new MarketGenerationConfig(32, 256, 128);
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public MarketGenerationConfig {
		new WorldBudgetPlan(startupChestCoins, buriedCoins, 0);
		Math.multiplyExact(stallPrincipalPerStall, (long) StallType.values().length);
		if (stallPrincipalPerStall < 0) {
			throw new IllegalArgumentException("stallPrincipalPerStall must not be negative");
		}
	}

	public WorldBudgetPlan toBudgetPlan() {
		return new WorldBudgetPlan(
			this.startupChestCoins,
			this.buriedCoins,
			Math.multiplyExact(this.stallPrincipalPerStall, (long) StallType.values().length)
		);
	}

	public static MarketGenerationConfig load(Path path) throws IOException {
		if (Files.notExists(path)) {
			writeDefault(path);
			return DEFAULT;
		}
		JsonObject json;
		try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			json = JsonParser.parseReader(reader).getAsJsonObject();
		}
		return new MarketGenerationConfig(
			readLong(json, "startupChestCoins", DEFAULT.startupChestCoins),
			readLong(json, "buriedCoins", DEFAULT.buriedCoins),
			readLong(json, "stallPrincipalPerStall", DEFAULT.stallPrincipalPerStall)
		);
	}

	private static long readLong(JsonObject json, String name, long defaultValue) {
		if (!json.has(name)) {
			return defaultValue;
		}
		if (!json.get(name).isJsonPrimitive() || !json.getAsJsonPrimitive(name).isNumber()) {
			throw new IllegalArgumentException(name + " must be an integer");
		}
		try {
			return Long.parseLong(json.get(name).getAsJsonPrimitive().getAsString());
		} catch (NumberFormatException exception) {
			throw new IllegalArgumentException(name + " must be a signed 64-bit integer", exception);
		}
	}

	private static void writeDefault(Path path) throws IOException {
		Path parent = path.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		JsonObject json = new JsonObject();
		json.addProperty("startupChestCoins", DEFAULT.startupChestCoins);
		json.addProperty("buriedCoins", DEFAULT.buriedCoins);
		json.addProperty("stallPrincipalPerStall", DEFAULT.stallPrincipalPerStall);
		Files.writeString(path, GSON.toJson(json) + System.lineSeparator(), StandardCharsets.UTF_8);
	}
}
