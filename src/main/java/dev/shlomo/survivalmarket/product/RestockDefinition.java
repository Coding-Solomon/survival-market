package dev.shlomo.survivalmarket.product;

public record RestockDefinition(String policy, long interval, long maximumInterval, long amount) {
	public RestockDefinition(String policy, long interval, long amount) {
		this(policy, interval, interval, amount);
	}

	public RestockDefinition {
		if (policy == null || policy.isBlank() || interval < 0 || maximumInterval < 0 || amount < 0) {
			throw new IllegalArgumentException("Invalid restock definition");
		}
		switch (policy) {
			case "NONE" -> {
				if (interval != 0 || maximumInterval != 0 || amount != 0) {
					throw new IllegalArgumentException("Disabled restock must have zero interval and amount");
				}
			}
			case "BASIC", "RARE_REFRESH" -> {
				if (interval <= 0 || maximumInterval < interval || amount <= 0) {
					throw new IllegalArgumentException("Enabled restock needs a positive interval range and amount");
				}
			}
			default -> throw new IllegalArgumentException("Unknown restock policy: " + policy);
		}
	}

	public boolean enabled() {
		return !this.policy.equals("NONE");
	}

	public long intervalTicks() {
		return ticks(this.interval);
	}

	public long maximumIntervalTicks() {
		return ticks(this.maximumInterval);
	}

	private long ticks(long seconds) {
		if (!enabled()) {
			throw new IllegalStateException("Disabled restock has no interval");
		}
		return Math.multiplyExact(seconds, 20L);
	}
}
