package dev.shlomo.survivalmarket.stall;

import dev.shlomo.survivalmarket.gui.MarketMenus;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class TradingBoardBlock extends Block {
	public TradingBoardBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(
		BlockState state,
		Level level,
		BlockPos position,
		Player player,
		BlockHitResult hit
	) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			MarketMenus.openBoard(serverPlayer, MarketStateStore.get(level.getServer()), position, this);
		}
		return InteractionResult.SUCCESS_SERVER;
	}
}
