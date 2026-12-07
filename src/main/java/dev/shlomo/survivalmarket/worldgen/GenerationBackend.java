package dev.shlomo.survivalmarket.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public interface GenerationBackend {
	BlockPos surface(BlockPos position);

	boolean placeCoinChest(String generationId, BlockPos position, long amount);

	boolean placeBlock(String generationId, BlockPos position, Identifier blockId);
}
