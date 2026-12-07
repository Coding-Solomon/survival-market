package dev.shlomo.survivalmarket.coin;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class CoinSafetyGuard {
	private final AtomicBoolean tradingFrozen = new AtomicBoolean();
	private final AtomicReference<String> freezeReason = new AtomicReference<>();

	public void freezeTrading(String reason) {
		Objects.requireNonNull(reason, "reason");
		this.freezeReason.set(reason);
		this.tradingFrozen.set(true);
	}

	public boolean isTradingFrozen() {
		return this.tradingFrozen.get();
	}

	public String freezeReason() {
		return this.freezeReason.get();
	}
}
