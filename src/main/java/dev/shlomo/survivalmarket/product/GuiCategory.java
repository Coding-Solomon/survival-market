package dev.shlomo.survivalmarket.product;

public record GuiCategory(String id, String title, int order, String requiredMod) {
	public GuiCategory {
		if (id == null || id.isBlank() || title == null || title.isBlank()) {
			throw new IllegalArgumentException("Invalid GUI category");
		}
	}
}
