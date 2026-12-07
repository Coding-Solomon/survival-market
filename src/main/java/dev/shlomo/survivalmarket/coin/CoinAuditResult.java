package dev.shlomo.survivalmarket.coin;

import java.util.Objects;

public record CoinAuditResult(long expectedExisting, long observedExisting, long difference, Status status) {
	public CoinAuditResult {
		Objects.requireNonNull(status, "status");
	}

	public boolean healthy() {
		return this.status == Status.HEALTHY;
	}

	public enum Status {
		HEALTHY,
		DUPLICATION_DETECTED,
		UNTRACKED_LOSS
	}
}
