package dev.shlomo.survivalmarket.worldgen;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class MinecraftGenerationBackend implements GenerationBackend {
	private static final int BLOCK_UPDATE_FLAGS = 3;
	private final ServerLevel level;

	public MinecraftGenerationBackend(ServerLevel level) {
		this.level = Objects.requireNonNull(level, "level");
	}

	@Override
	public BlockPos surface(BlockPos position) {
		return this.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position);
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
