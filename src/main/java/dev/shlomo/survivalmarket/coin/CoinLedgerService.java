package dev.shlomo.survivalmarket.coin;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Owns one world's ledger. Inventory transfers deliberately do not call this class. */
public final class CoinLedgerService {
	private final Map<String, Long> generationOperations = new HashMap<>();
	private CoinLedger ledger;

	public static CoinLedgerService restore(CoinLedgerSnapshot snapshot, Map<String, Long> generationOperations) {
		Objects.requireNonNull(snapshot, "snapshot");
		Objects.requireNonNull(generationOperations, "generationOperations");
		long generatedFromOperations = 0;
		for (Map.Entry<String, Long> entry : generationOperations.entrySet()) {
			if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null || entry.getValue() <= 0) {
				throw new IllegalArgumentException("Invalid saved generation operation");
			}
			generatedFromOperations = Math.addExact(generatedFromOperations, entry.getValue());
		}
		if (generatedFromOperations != snapshot.generatedTotal()) {
			throw new IllegalArgumentException("Saved generation operations do not match the generated total");
		}

		CoinLedgerService service = new CoinLedgerService();
		service.ledger = new CoinLedger(
			snapshot.initialTotal(),
			snapshot.pendingGeneration(),
			snapshot.generatedTotal(),
			snapshot.destroyedTotal()
		);
		service.generationOperations.putAll(generationOperations);
		return service;
	}

	public synchronized CoinLedger initializeWorld(WorldBudgetPlan plan) {
		Objects.requireNonNull(plan, "plan");
		if (this.ledger != null) {
			throw new IllegalStateException("World coin budget has already been initialized");
		}
		long total = plan.totalCoins();
		this.ledger = new CoinLedger(total, total, 0, 0);
		return this.ledger;
	}

	public synchronized LedgerChange markGenerated(String generationId, long amount) {
		CoinLedger current = requireInitialized();
		if (generationId == null || generationId.isBlank()) {
			throw new IllegalArgumentException("generationId must not be blank");
		}
		if (amount <= 0) {
			throw new IllegalArgumentException("Generated amount must be positive");
		}
		Long previousAmount = this.generationOperations.get(generationId);
		if (previousAmount != null) {
			if (previousAmount != amount) {
				throw new IllegalStateException("Generation ID was already used with a different amount");
			}
			return new LedgerChange(false, amount, current.snapshot(), "coin.generation.duplicate");
		}
		if (amount > current.pendingGeneration()) {
			throw new IllegalStateException("Generation would exceed the world's remaining coin budget");
		}

		this.generationOperations.put(generationId, amount);
		this.ledger = new CoinLedger(
			current.initialTotal(),
			current.pendingGeneration() - amount,
			Math.addExact(current.generatedTotal(), amount),
			current.destroyedTotal()
		);
		return new LedgerChange(true, amount, this.ledger.snapshot(), "coin.generation.applied");
	}

	/** Reverses an untouched legacy grant so its budget can be issued as exploration loot. */
	public synchronized void unmarkGenerated(String generationId, long amount) {
		CoinLedger current = requireInitialized();
		Long previousAmount = this.generationOperations.get(generationId);
		if (previousAmount == null || previousAmount != amount || amount <= 0) {
			throw new IllegalArgumentException("Generation grant does not match the requested reversal");
		}
		this.generationOperations.remove(generationId);
		this.ledger = new CoinLedger(
			current.initialTotal(),
			Math.addExact(current.pendingGeneration(), amount),
			Math.subtractExact(current.generatedTotal(), amount),
			current.destroyedTotal()
		);
	}

	public synchronized LedgerChange markDestroyed(DestructionSource source, long amount) {
		CoinLedger current = requireInitialized();
		Objects.requireNonNull(source, "source");
		if (amount <= 0) {
			throw new IllegalArgumentException("Destroyed amount must be positive");
		}
		if (amount > current.currentSupply()) {
			throw new IllegalStateException("Destroyed amount cannot exceed the current coin supply");
		}
		this.ledger = new CoinLedger(
			current.initialTotal(),
			current.pendingGeneration(),
			current.generatedTotal(),
			Math.addExact(current.destroyedTotal(), amount)
		);
		return new LedgerChange(true, amount, this.ledger.snapshot(), "coin.destruction.applied");
	}

	public synchronized CoinLedgerSnapshot snapshot() {
		return requireInitialized().snapshot();
	}

	private CoinLedger requireInitialized() {
		if (this.ledger == null) {
			throw new IllegalStateException("World coin budget has not been initialized");
		}
		return this.ledger;
	}
}
