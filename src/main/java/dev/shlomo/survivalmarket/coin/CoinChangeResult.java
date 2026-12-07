package dev.shlomo.survivalmarket.coin;

import java.util.Objects;

public record CoinChangeResult(
	Status status,
	long requestedAmount,
	long changedAmount,
	long balanceBefore,
	long balanceAfter,
	ChangeReason reason
) {
	public CoinChangeResult {
		Objects.requireNonNull(status, "status");
		Objects.requireNonNull(reason, "reason");
	}

	public boolean success() {
		return this.status == Status.SUCCESS;
	}

	public enum Status {
		SUCCESS,
		INVALID_AMOUNT,
		INSUFFICIENT_COINS,
		INSUFFICIENT_SPACE
	}
}
