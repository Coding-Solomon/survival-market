package dev.shlomo.survivalmarket.worldgen;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.stall.StallType;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/** Fixed, registry-independent offsets; safe to use in plain unit tests. */
public final class MarketLayout {
	public static final BlockPos STARTUP_CHEST_OFFSET = new BlockPos(4, 0, 0);
	public static final BlockPlacement TRADING_BOARD = new BlockPlacement(
		"market-block:trading-board",
		new BlockPos(0, 0, 5),
		SurvivalMarketMod.id("trading_board")
	);
	private static final List<StallPlacement> STALLS = List.of(
		stall(StallType.DIAMOND_CRAFTER, "diamond-crafter", new BlockPos(-8, 0, 8)),
		stall(StallType.MINER, "miner", new BlockPos(-4, 0, 8)),
		stall(StallType.QUARRY, "quarry", new BlockPos(0, 0, 8)),
		stall(StallType.LOGGER, "logger", new BlockPos(4, 0, 8)),
		stall(StallType.PASTURE, "pasture", new BlockPos(8, 0, 8))
	);
	private static final Map<StallType, StallPlacement> BY_TYPE = STALLS.stream()
		.collect(Collectors.toUnmodifiableMap(StallPlacement::type, Function.identity()));

	private MarketLayout() {
	}

	public static List<StallPlacement> stalls() {
		return STALLS;
	}

	public static StallPlacement stall(StallType type) {
		return BY_TYPE.get(type);
	}

	public static String principalId(StallType type) {
		return "stall-principal:" + BY_TYPE.get(type).id();
	}

	private static StallPlacement stall(StallType type, String id, BlockPos offset) {
		return new StallPlacement(type, id, offset);
	}

	public record BlockPlacement(String generationId, BlockPos offset, Identifier blockId) {
	}

	/** Logical market account only; no stall block is registered or generated. */
	public record StallPlacement(StallType type, String id, BlockPos offset) {
	}
}
