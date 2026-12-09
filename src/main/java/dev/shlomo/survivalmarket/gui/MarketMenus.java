package dev.shlomo.survivalmarket.gui;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.registry.ModBlocks;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;

public final class MarketMenus {
	private MarketMenus() {
	}

	public static void openBoard(ServerPlayer player, MarketState state, BlockPos position, Block block) {
		open(player, state, position, block, null);
	}

	public static boolean openSearch(ServerPlayer player, String query) {
		String normalized = ProductSearch.normalize(query);
		if (normalized.isEmpty()) {
			player.sendSystemMessage(Component.literal("请输入商品关键词，例如：/market search 侦测器"));
			return false;
		}
		if (normalized.length() > 40) {
			player.sendSystemMessage(Component.literal("搜索关键词不能超过 40 个字符"));
			return false;
		}
		BlockPos center = player.blockPosition();
		BlockPos board = BlockPos.betweenClosedStream(center.offset(-8, -6, -8), center.offset(8, 6, 8))
			.filter(position -> center.distSqr(position) <= 64)
			.filter(position -> player.level().getBlockState(position).is(ModBlocks.TRADING_BOARD))
			.map(BlockPos::immutable)
			.min(Comparator.comparingDouble(center::distSqr))
			.orElse(null);
		if (board == null) {
			player.sendSystemMessage(Component.literal("附近没有交易板，请靠近交易板后再搜索"));
			return false;
		}
		open(player, MarketStateStore.get(player.level().getServer()), board, ModBlocks.TRADING_BOARD, normalized);
		return true;
	}

	private static void open(ServerPlayer player, MarketState state, BlockPos position, Block block, String query) {
		player.openMenu(new MenuProvider() {
			@Override
			public Component getDisplayName() {
				return Component.literal(query == null ? "生存集市 · 交易板" : "生存集市 · 搜索：" + query);
			}

			@Override
			public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player menuPlayer) {
				return query == null
					? MarketMenu.create(containerId, (ServerPlayer) menuPlayer, state,
						MarketRuntime.catalog(), null, position, block)
					: MarketMenu.createSearch(containerId, (ServerPlayer) menuPlayer, state,
						MarketRuntime.catalog(), position, block, query);
			}
		});
	}
}
