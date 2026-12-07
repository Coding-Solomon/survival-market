package dev.shlomo.survivalmarket.registry;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import net.minecraft.references.BlockItemId;
import net.minecraft.resources.Identifier;

public final class ModBlockItemIds {
	public static final BlockItemId TRADING_BOARD = create("trading_board");

	private ModBlockItemIds() {
	}

	private static BlockItemId create(String name) {
		Identifier id = SurvivalMarketMod.id(name);
		return BlockItemId.create(id, id);
	}
}
