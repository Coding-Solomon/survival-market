package dev.shlomo.survivalmarket.coin;

import java.util.Objects;

public record CoinTransferResult(
	CoinChangeResult.Status status,
	long requestedAmount,
	long transferredAmount,
	long sourceBalanceBefore,
	long sourceBalanceAfter,
	long targetBalanceBefore,
	long targetBalanceAfter,
	ChangeReason reason
) {
	public CoinTransferResult {
		Objects.requireNonNull(status, "status");
		Objects.requireNonNull(reason, "reason");
	}

	public boolean success() {
		return this.status == CoinChangeResult.Status.SUCCESS;
	}
}
