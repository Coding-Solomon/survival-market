package dev.shlomo.survivalmarket.gui;

import dev.shlomo.survivalmarket.integration.IntegrationManager;
import dev.shlomo.survivalmarket.product.GuiCategory;
import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.progression.UnlockService;
import dev.shlomo.survivalmarket.stall.StallType;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;

public final class GuiCatalogService {
	private final ProductCatalog catalog;
	private final UnlockService unlocks;

	public GuiCatalogService(ProductCatalog catalog) {
		this.catalog = catalog;
		this.unlocks = new UnlockService();
	}

	public ProductCatalog catalog() {
		return this.catalog;
	}

	public List<ProductDefinition> visibleFor(ServerPlayer player, StallType stall) {
		return this.catalog.visibleFor(stall, product ->
			IntegrationManager.isLoaded(product.sourceMod())
			&& BuiltInRegistries.ITEM.getOptional(product.itemId()).isPresent()
			&& this.unlocks.hasUnlocked(player, product)
		);
	}

	public List<GuiCategory> categories(ServerPlayer player, StallType stall) {
		return this.catalog.visibleCategories(this.visibleFor(player, stall));
	}
}
