package dev.shlomo.survivalmarket.trade;

public record ItemChangeResult(Status status, long requestedAmount, long changedAmount, long before, long after) {
	public boolean success() {
		return this.status == Status.SUCCESS;
	}

	public enum Status {
		SUCCESS,
		INVALID_AMOUNT,
		INSUFFICIENT_ITEMS,
		INSUFFICIENT_SPACE
	}
}
