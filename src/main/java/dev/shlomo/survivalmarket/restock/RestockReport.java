package dev.shlomo.survivalmarket.restock;

public record RestockReport(int scheduled, int dueProducts, int restockedProducts, long addedItems) {
	public RestockReport {
		if (scheduled < 0 || dueProducts < 0 || restockedProducts < 0 || addedItems < 0) {
			throw new IllegalArgumentException("Invalid restock report");
		}
	}
}
