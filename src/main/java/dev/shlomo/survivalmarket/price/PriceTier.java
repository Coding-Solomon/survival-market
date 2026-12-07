package dev.shlomo.survivalmarket.price;

public record PriceTier(int minimumStock, int maximumStock, int price) {
	public PriceTier {
		if (minimumStock < 0 || maximumStock < minimumStock || price <= 0) {
			throw new IllegalArgumentException("Invalid price tier");
		}
	}

	public boolean contains(long stock) {
		return stock >= this.minimumStock && stock <= this.maximumStock;
	}
}
