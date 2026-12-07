package dev.shlomo.survivalmarket.gui;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.storage.MarketState;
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
		player.openMenu(new MenuProvider() {
			@Override
			public Component getDisplayName() {
				return Component.literal("生存集市 · 交易板");
			}

			@Override
			public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player menuPlayer) {
				return MarketMenu.create(
					containerId,
					(ServerPlayer) menuPlayer,
					state,
					MarketRuntime.catalog(),
					null,
					position,
					block
				);
			}
		});
	}
}
