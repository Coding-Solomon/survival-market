package dev.shlomo.survivalmarket.coin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CoinServiceTest {
	private CoinService service;

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		bindStackSize(Items.EMERALD);
		bindStackSize(Items.DIRT);
	}

	private static void bindStackSize(Item item) {
		item.builtInRegistryHolder().bindComponents(
			DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build()
		);
	}

	@BeforeEach
	void createService() {
		this.service = new CoinService(Items.EMERALD);
	}

	@Test
	void countsOnlyCoinsAcrossAllContainerSlots() {
		SimpleContainer inventory = new SimpleContainer(4);
		inventory.setItem(0, coins(20));
		inventory.setItem(1, new ItemStack(Items.DIRT, 64));
		inventory.setItem(3, coins(7));

		assertEquals(27, service.countInventory(inventory));
	}

	@Test
	void withdrawalSpansStacksAndReportsTheCorrectBalance() {
		SimpleContainer inventory = new SimpleContainer(3);
		inventory.setItem(0, coins(10));
		inventory.setItem(1, coins(20));
		inventory.setItem(2, new ItemStack(Items.DIRT));

		CoinChangeResult result = service.withdraw(inventory, 25, ChangeReason.PLAYER_PURCHASE);
		assertTrue(result.success());
		assertEquals(30, result.balanceBefore());
		assertEquals(5, result.balanceAfter());
		assertEquals(25, result.changedAmount());
		assertEquals(5, service.countInventory(inventory));
		assertEquals(Items.DIRT, inventory.getItem(2).getItem());
	}

	@Test
	void failedWithdrawalDoesNotChangeInventory() {
		SimpleContainer inventory = new SimpleContainer(coins(5));
		CoinChangeResult insufficient = service.withdraw(inventory, 6, ChangeReason.PLAYER_PURCHASE);
		CoinChangeResult invalid = service.withdraw(inventory, -1, ChangeReason.PLAYER_PURCHASE);

		assertEquals(CoinChangeResult.Status.INSUFFICIENT_COINS, insufficient.status());
		assertEquals(CoinChangeResult.Status.INVALID_AMOUNT, invalid.status());
		assertEquals(5, service.countInventory(inventory));
	}

	@Test
	void depositMergesStacksAndChecksCapacityBeforeChangingAnything() {
		SimpleContainer inventory = new SimpleContainer(2);
		inventory.setItem(0, coins(60));
		inventory.setItem(1, new ItemStack(Items.DIRT));

		assertTrue(service.canInsert(inventory, 4));
		assertFalse(service.canInsert(inventory, 5));
		CoinChangeResult rejected = service.deposit(inventory, 5, ChangeReason.PLAYER_SALE);
		assertEquals(CoinChangeResult.Status.INSUFFICIENT_SPACE, rejected.status());
		assertEquals(60, service.countInventory(inventory));

		CoinChangeResult accepted = service.deposit(inventory, 4, ChangeReason.PLAYER_SALE);
		assertTrue(accepted.success());
		assertEquals(64, accepted.balanceAfter());
		assertEquals(64, inventory.getItem(0).getCount());
	}

	@Test
	void depositCanSplitCoinsAcrossEmptySlots() {
		SimpleContainer inventory = new SimpleContainer(2);
		CoinChangeResult result = service.deposit(inventory, 70, ChangeReason.CONTAINER_TRANSFER);

		assertTrue(result.success());
		assertEquals(64, inventory.getItem(0).getCount());
		assertEquals(6, inventory.getItem(1).getCount());
		assertEquals(70, service.countInventory(inventory));
	}

	@Test
	void transferOnlyMovesExistingCoinsAndLeavesLedgerUnchanged() {
		CoinLedgerService ledger = new CoinLedgerService();
		ledger.initializeWorld(new WorldBudgetPlan(40, 60, 0));
		ledger.markGenerated("startup-chest", 40);
		CoinLedgerSnapshot beforeLedger = ledger.snapshot();

		SimpleContainer player = new SimpleContainer(coins(40));
		SimpleContainer stall = new SimpleContainer(2);
		stall.setItem(0, coins(60));
		long totalBefore = service.countInventory(player) + service.countInventory(stall);

		CoinTransferResult result = service.transfer(player, stall, 20, ChangeReason.PLAYER_PURCHASE);
		assertTrue(result.success());
		assertEquals(20, result.sourceBalanceAfter());
		assertEquals(80, result.targetBalanceAfter());
		assertEquals(20, service.countInventory(player));
		assertEquals(80, service.countInventory(stall));
		assertEquals(totalBefore, service.countInventory(player) + service.countInventory(stall));
		assertEquals(beforeLedger, ledger.snapshot());
		assertTrue(new CoinAuditService(new CoinSafetyGuard()).verifyTrade(beforeLedger, ledger.snapshot()).passed());
	}

	@Test
	void failedTransferIsAtomic() {
		SimpleContainer player = new SimpleContainer(coins(40));
		SimpleContainer fullStall = new SimpleContainer(new ItemStack(Items.DIRT));

		CoinTransferResult result = service.transfer(player, fullStall, 20, ChangeReason.PLAYER_PURCHASE);
		assertEquals(CoinChangeResult.Status.INSUFFICIENT_SPACE, result.status());
		assertEquals(0, result.transferredAmount());
		assertEquals(40, service.countInventory(player));
		assertEquals(Items.DIRT, fullStall.getItem(0).getItem());
	}

	@Test
	void transferToTheSameContainerIsANoOp() {
		SimpleContainer inventory = new SimpleContainer(coins(40));
		CoinTransferResult result = service.transfer(inventory, inventory, 20, ChangeReason.CONTAINER_TRANSFER);

		assertTrue(result.success());
		assertEquals(0, result.transferredAmount());
		assertEquals(40, result.sourceBalanceAfter());
		assertEquals(40, result.targetBalanceAfter());
		assertEquals(40, service.countInventory(inventory));
	}

	private static ItemStack coins(int count) {
		return new ItemStack(Items.EMERALD, count);
	}
}
