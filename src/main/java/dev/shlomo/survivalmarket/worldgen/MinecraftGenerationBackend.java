package dev.shlomo.survivalmarket.worldgen;

import dev.shlomo.survivalmarket.coin.ChangeReason;
import dev.shlomo.survivalmarket.coin.CoinService;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class MinecraftGenerationBackend implements GenerationBackend {
	private static final int BLOCK_UPDATE_FLAGS = 3;
	private final ServerLevel level;
	private final CoinService coins;

	public MinecraftGenerationBackend(ServerLevel level) {
		this.level = Objects.requireNonNull(level, "level");
		this.coins = CoinService.survivalMarketCoins();
	}

	@Override
	public BlockPos surface(BlockPos position) {
		return this.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position);
	}

	@Override
	public boolean placeCoinChest(String generationId, BlockPos position, long amount) {
		if (amount < 0) {
			throw new IllegalArgumentException("Chest coin amount must not be negative");
		}
		BlockState current = this.level.getBlockState(position);
		if (!current.is(Blocks.CHEST)) {
			if (!current.canBeReplaced()) {
				return false;
			}
			if (!this.level.setBlock(position, Blocks.CHEST.defaultBlockState(), BLOCK_UPDATE_FLAGS)) {
				return false;
			}
		}
		if (!(this.level.getBlockEntity(position) instanceof ChestBlockEntity chest)) {
			return false;
		}

		long existing = this.coins.countInventory(chest);
		if (existing == amount) {
			return true;
		}
		if (existing > amount) {
			return false;
		}
		return this.coins.deposit(chest, amount - existing, ChangeReason.WORLD_GENERATION).success();
	}

	@Override
	public boolean placeBlock(String generationId, BlockPos position, Identifier blockId) {
		Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(blockId);
		if (block.isEmpty()) {
			return false;
		}
		BlockState target = block.get().defaultBlockState();
		BlockState current = this.level.getBlockState(position);
		if (current.is(block.get())) {
			return true;
		}
		return current.canBeReplaced()
			&& this.level.setBlock(position, target, BLOCK_UPDATE_FLAGS);
	}
}
