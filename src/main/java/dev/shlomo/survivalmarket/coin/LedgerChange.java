package dev.shlomo.survivalmarket.coin;

import java.util.Objects;

public record LedgerChange(boolean applied, long amount, CoinLedgerSnapshot snapshot, String messageKey) {
	public LedgerChange {
		if (amount <= 0) {
			throw new IllegalArgumentException("Ledger change amount must be positive");
		}
		Objects.requireNonNull(snapshot, "snapshot");
		Objects.requireNonNull(messageKey, "messageKey");
	}
}
