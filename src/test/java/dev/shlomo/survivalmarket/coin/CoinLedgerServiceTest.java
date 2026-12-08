package dev.shlomo.survivalmarket.coin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class CoinLedgerServiceTest {
	@Test
	void worldBudgetIncludesEveryInitialSource() {
		CoinLedgerService service = new CoinLedgerService();
		CoinLedger ledger = service.initializeWorld(new WorldBudgetPlan(12, 80, 8));

		assertEquals(100, ledger.initialTotal());
		assertEquals(100, ledger.pendingGeneration());
		assertEquals(0, ledger.generatedTotal());
		assertEquals(0, ledger.currentSupply());
		assertThrows(IllegalStateException.class, () -> service.initializeWorld(WorldBudgetPlan.ZERO));
	}

	@Test
	void generationIsBoundedAndIdempotent() {
		CoinLedgerService service = initializedService(12, 80, 8);

		LedgerChange first = service.markGenerated("startup-chest", 12);
		CoinLedgerSnapshot afterFirst = first.snapshot();
		assertTrue(first.applied());
		assertEquals(100, afterFirst.initialTotal());
		assertEquals(88, afterFirst.pendingGeneration());
		assertEquals(12, afterFirst.generatedTotal());
		assertEquals(12, afterFirst.currentSupply());

		LedgerChange duplicate = service.markGenerated("startup-chest", 12);
		assertFalse(duplicate.applied());
		assertEquals(afterFirst, duplicate.snapshot());
		assertThrows(IllegalStateException.class, () -> service.markGenerated("startup-chest", 13));
		assertThrows(IllegalStateException.class, () -> service.markGenerated("buried", 89));

		service.markGenerated("buried", 80);
		LedgerChange principal = service.markGenerated("stall-principal", 8);
		assertEquals(0, principal.snapshot().pendingGeneration());
		assertEquals(100, principal.snapshot().generatedTotal());
		assertEquals(100, principal.snapshot().currentSupply());
		assertThrows(IllegalStateException.class, () -> service.markGenerated("extra", 1));
	}

	@Test
	void untouchedLegacyGrantCanReturnToPendingBudgetExactlyOnce() {
		CoinLedgerService service = initializedService(32, 256, 640);
		service.markGenerated("startup-chest", 32);

		service.unmarkGenerated("startup-chest", 32);

		assertEquals(0, service.snapshot().generatedTotal());
		assertEquals(928, service.snapshot().pendingGeneration());
		assertThrows(IllegalArgumentException.class, () -> service.unmarkGenerated("startup-chest", 32));
	}

	@Test
	void destructionReducesSupplyWithoutChangingInitialBudget() {
		CoinLedgerService service = initializedService(0, 10, 0);
		service.markGenerated("buried", 10);

		service.markDestroyed(DestructionSource.FIRE, 4);
		CoinLedgerSnapshot snapshot = service.snapshot();
		assertEquals(10, snapshot.initialTotal());
		assertEquals(10, snapshot.generatedTotal());
		assertEquals(4, snapshot.destroyedTotal());
		assertEquals(6, snapshot.currentSupply());
		assertThrows(IllegalStateException.class, () -> service.markDestroyed(DestructionSource.VOID, 7));
	}

	@Test
	void auditDetectsDuplicationAndFreezesTrading() {
		CoinLedgerService ledger = initializedService(0, 10, 0);
		ledger.markGenerated("buried", 10);
		CoinSafetyGuard guard = new CoinSafetyGuard();
		CoinAuditService audit = new CoinAuditService(guard);

		CoinAuditResult healthy = audit.audit(ledger.snapshot(), 10);
		assertTrue(healthy.healthy());
		assertFalse(guard.isTradingFrozen());

		CoinAuditResult duplicated = audit.audit(ledger.snapshot(), 11);
		assertEquals(CoinAuditResult.Status.DUPLICATION_DETECTED, duplicated.status());
		assertEquals(1, duplicated.difference());
		assertTrue(guard.isTradingFrozen());

		CoinAuditResult lost = audit.audit(ledger.snapshot(), 9);
		assertEquals(CoinAuditResult.Status.UNTRACKED_LOSS, lost.status());
		assertEquals(-1, lost.difference());
	}

	@Test
	void tradeAuditRejectsAnyLedgerMutation() {
		CoinLedgerService ledger = initializedService(2, 0, 0);
		CoinSafetyGuard guard = new CoinSafetyGuard();
		CoinAuditService audit = new CoinAuditService(guard);
		CoinLedgerSnapshot before = ledger.snapshot();

		assertTrue(audit.verifyTrade(before, ledger.snapshot()).passed());
		ledger.markGenerated("startup-chest", 2);
		AuditCheck changed = audit.verifyTrade(before, ledger.snapshot());
		assertFalse(changed.passed());
		assertTrue(guard.isTradingFrozen());
	}

	@Test
	void invalidBudgetsAreRejected() {
		assertThrows(IllegalArgumentException.class, () -> new WorldBudgetPlan(-1, 0, 0));
		assertThrows(ArithmeticException.class, () -> new WorldBudgetPlan(Long.MAX_VALUE, 1, 0));
		CoinLedgerService service = new CoinLedgerService();
		assertThrows(IllegalStateException.class, service::snapshot);
	}

	private static CoinLedgerService initializedService(long startup, long buried, long principal) {
		CoinLedgerService service = new CoinLedgerService();
		service.initializeWorld(new WorldBudgetPlan(startup, buried, principal));
		return service;
	}
}
