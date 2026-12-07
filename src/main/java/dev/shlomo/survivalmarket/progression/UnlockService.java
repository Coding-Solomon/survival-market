package dev.shlomo.survivalmarket.progression;

import dev.shlomo.survivalmarket.product.ProductDefinition;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

public final class UnlockService {
	public boolean hasUnlocked(ServerPlayer player, ProductDefinition product) {
		if (product.requiredAdvancement() == null) {
			return true;
		}
		AdvancementHolder advancement = player.level().getServer().getAdvancements().get(product.requiredAdvancement());
		return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
	}
}
