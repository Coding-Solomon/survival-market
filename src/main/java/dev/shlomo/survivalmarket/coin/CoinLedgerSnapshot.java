package dev.shlomo.survivalmarket.coin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A stable ledger view suitable for audits and later persistence. */
public record CoinLedgerSnapshot(long initialTotal, long pendingGeneration, long generatedTotal, long destroyedTotal) {
	public static final Codec<CoinLedgerSnapshot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.LONG.fieldOf("initialTotal").forGetter(CoinLedgerSnapshot::initialTotal),
		Codec.LONG.fieldOf("pendingGeneration").forGetter(CoinLedgerSnapshot::pendingGeneration),
		Codec.LONG.fieldOf("generatedTotal").forGetter(CoinLedgerSnapshot::generatedTotal),
		Codec.LONG.fieldOf("destroyedTotal").forGetter(CoinLedgerSnapshot::destroyedTotal)
	).apply(instance, CoinLedgerSnapshot::new));

	public CoinLedgerSnapshot {
		new CoinLedger(initialTotal, pendingGeneration, generatedTotal, destroyedTotal);
	}

	public static CoinLedgerSnapshot from(CoinLedger ledger) {
		return ledger.snapshot();
	}

	public long currentSupply() {
		return generatedTotal - destroyedTotal;
	}
}
