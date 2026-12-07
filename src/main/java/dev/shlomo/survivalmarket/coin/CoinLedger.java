package dev.shlomo.survivalmarket.coin;

/** Immutable world ledger. Generated coins include coins later marked as destroyed. */
public record CoinLedger(long initialTotal, long pendingGeneration, long generatedTotal, long destroyedTotal) {
	public CoinLedger {
		if (initialTotal < 0 || pendingGeneration < 0 || generatedTotal < 0 || destroyedTotal < 0) {
			throw new IllegalArgumentException("Ledger amounts must not be negative");
		}
		if (Math.addExact(pendingGeneration, generatedTotal) != initialTotal) {
			throw new IllegalArgumentException("Pending plus generated coins must equal the initial total");
		}
		if (destroyedTotal > generatedTotal) {
			throw new IllegalArgumentException("Destroyed coins cannot exceed generated coins");
		}
	}

	public long currentSupply() {
		return generatedTotal - destroyedTotal;
	}

	public CoinLedgerSnapshot snapshot() {
		return new CoinLedgerSnapshot(initialTotal, pendingGeneration, generatedTotal, destroyedTotal);
	}
}
