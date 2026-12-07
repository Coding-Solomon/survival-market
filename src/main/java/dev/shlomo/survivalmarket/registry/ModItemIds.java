package dev.shlomo.survivalmarket.registry;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

public final class ModItemIds {
	public static final ResourceKey<Item> COIN = create("coin");

	private ModItemIds() {
	}

	public static ResourceKey<Item> create(String name) {
		return ResourceKey.create(Registries.ITEM, SurvivalMarketMod.id(name));
	}
}
