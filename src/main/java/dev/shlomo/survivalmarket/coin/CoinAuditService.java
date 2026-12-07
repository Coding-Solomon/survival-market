package dev.shlomo.survivalmarket.coin;

import java.util.Objects;

public final class CoinAuditService {
	private final CoinSafetyGuard safetyGuard;

	public CoinAuditService(CoinSafetyGuard safetyGuard) {
		this.safetyGuard = Objects.requireNonNull(safetyGuard, "safetyGuard");
	}

	public CoinAuditResult audit(CoinLedgerSnapshot snapshot, long observedExistingCoins) {
		Objects.requireNonNull(snapshot, "snapshot");
		if (observedExistingCoins < 0) {
			throw new IllegalArgumentException("Observed coin count must not be negative");
		}
		long expected = snapshot.currentSupply();
		long difference = Math.subtractExact(observedExistingCoins, expected);
		CoinAuditResult.Status status = difference == 0
			? CoinAuditResult.Status.HEALTHY
			: difference > 0 ? CoinAuditResult.Status.DUPLICATION_DETECTED : CoinAuditResult.Status.UNTRACKED_LOSS;
		CoinAuditResult result = new CoinAuditResult(expected, observedExistingCoins, difference, status);
		if (!result.healthy()) {
			freezeTrading("coin.audit." + status.name().toLowerCase(java.util.Locale.ROOT));
		}
		return result;
	}

	public AuditCheck verifyTrade(CoinLedgerSnapshot before, CoinLedgerSnapshot after) {
		Objects.requireNonNull(before, "before");
		Objects.requireNonNull(after, "after");
		boolean passed = before.equals(after);
		if (!passed) {
			freezeTrading("coin.audit.trade_modified_ledger");
		}
		return new AuditCheck(passed, passed ? "coin.audit.trade_ok" : "coin.audit.trade_modified_ledger");
	}

	public void freezeTrading(String reason) {
		this.safetyGuard.freezeTrading(reason);
	}

	public CoinSafetyGuard safetyGuard() {
		return this.safetyGuard;
	}
}
