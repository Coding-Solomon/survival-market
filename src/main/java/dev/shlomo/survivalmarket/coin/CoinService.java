package dev.shlomo.survivalmarket.coin;

import dev.shlomo.survivalmarket.registry.ModItems;
import java.util.Objects;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Moves existing coin items. This class has no ledger mutation or coin issuance API. */
public final class CoinService {
	private final Item coinItem;

	public CoinService(Item coinItem) {
		this.coinItem = Objects.requireNonNull(coinItem, "coinItem");
	}

	public static CoinService survivalMarketCoins() {
		return new CoinService(ModItems.COIN);
	}

	public long countInventory(Container inventory) {
		Objects.requireNonNull(inventory, "inventory");
		long total = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.isEmpty() && stack.getItem() == this.coinItem) {
				total = Math.addExact(total, stack.getCount());
			}
		}
		return total;
	}

	public boolean canInsert(Container inventory, long amount) {
		Objects.requireNonNull(inventory, "inventory");
		if (amount < 0) {
			throw new IllegalArgumentException("Amount must not be negative");
		}
		return insertionCapacity(inventory) >= amount;
	}

	public CoinChangeResult withdraw(Container inventory, long amount, ChangeReason reason) {
		Objects.requireNonNull(inventory, "inventory");
		Objects.requireNonNull(reason, "reason");
		long before = countInventory(inventory);
		if (amount < 0) {
			return result(CoinChangeResult.Status.INVALID_AMOUNT, amount, 0, before, reason);
		}
		if (amount > before) {
			return result(CoinChangeResult.Status.INSUFFICIENT_COINS, amount, 0, before, reason);
		}
		if (amount == 0) {
			return result(CoinChangeResult.Status.SUCCESS, amount, 0, before, reason);
		}

		long remaining = amount;
		for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty() || stack.getItem() != this.coinItem) {
				continue;
			}
			int removed = (int) Math.min(remaining, stack.getCount());
			stack.shrink(removed);
			inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
			remaining -= removed;
		}
		if (remaining != 0) {
			throw new IllegalStateException("Coin count changed during withdrawal");
		}
		inventory.setChanged();
		return new CoinChangeResult(
			CoinChangeResult.Status.SUCCESS, amount, amount, before, before - amount, reason
		);
	}

	public CoinChangeResult deposit(Container inventory, long amount, ChangeReason reason) {
		Objects.requireNonNull(inventory, "inventory");
		Objects.requireNonNull(reason, "reason");
		long before = countInventory(inventory);
		if (amount < 0) {
			return result(CoinChangeResult.Status.INVALID_AMOUNT, amount, 0, before, reason);
		}
		if (amount == 0) {
			return result(CoinChangeResult.Status.SUCCESS, amount, 0, before, reason);
		}
		if (!canInsert(inventory, amount)) {
			return result(CoinChangeResult.Status.INSUFFICIENT_SPACE, amount, 0, before, reason);
		}

		long remaining = amount;
		ItemStack coinTemplate = new ItemStack(this.coinItem);
		for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty() || stack.getItem() != this.coinItem || !inventory.canPlaceItem(slot, stack)) {
				continue;
			}
			int capacity = Math.max(0, inventory.getMaxStackSize(stack) - stack.getCount());
			int added = (int) Math.min(remaining, capacity);
			if (added > 0) {
				stack.grow(added);
				inventory.setItem(slot, stack);
				remaining -= added;
			}
		}
		for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.isEmpty() || !inventory.canPlaceItem(slot, coinTemplate)) {
				continue;
			}
			int capacity = Math.max(0, inventory.getMaxStackSize(coinTemplate));
			int added = (int) Math.min(remaining, capacity);
			if (added > 0) {
				inventory.setItem(slot, new ItemStack(this.coinItem, added));
				remaining -= added;
			}
		}
		if (remaining != 0) {
			throw new IllegalStateException("Coin capacity changed during deposit");
		}
		inventory.setChanged();
		return result(CoinChangeResult.Status.SUCCESS, amount, amount, before, reason);
	}

	public CoinTransferResult transfer(
		Container source,
		Container target,
		long amount,
		ChangeReason reason
	) {
		Objects.requireNonNull(source, "source");
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(reason, "reason");
		long sourceBefore = countInventory(source);
		long targetBefore = countInventory(target);
		if (amount < 0) {
			return transferResult(CoinChangeResult.Status.INVALID_AMOUNT, amount, 0, sourceBefore, targetBefore, reason);
		}
		if (amount > sourceBefore) {
			return transferResult(CoinChangeResult.Status.INSUFFICIENT_COINS, amount, 0, sourceBefore, targetBefore, reason);
		}
		if (amount == 0) {
			return transferResult(CoinChangeResult.Status.SUCCESS, amount, 0, sourceBefore, targetBefore, reason);
		}
		if (source == target) {
			return new CoinTransferResult(
				CoinChangeResult.Status.SUCCESS,
				amount,
				0,
				sourceBefore,
				sourceBefore,
				targetBefore,
				targetBefore,
				reason
			);
		}
		if (!canInsert(target, amount)) {
			return transferResult(CoinChangeResult.Status.INSUFFICIENT_SPACE, amount, 0, sourceBefore, targetBefore, reason);
		}

		CoinChangeResult withdrawal = withdraw(source, amount, reason);
		if (!withdrawal.success()) {
			return transferResult(withdrawal.status(), amount, 0, sourceBefore, targetBefore, reason);
		}
		CoinChangeResult deposit = deposit(target, amount, reason);
		if (!deposit.success()) {
			CoinChangeResult rollback = deposit(source, amount, ChangeReason.TRANSACTION_ROLLBACK);
			if (!rollback.success()) {
				throw new IllegalStateException("Failed to roll back an interrupted coin transfer");
			}
			return transferResult(deposit.status(), amount, 0, sourceBefore, targetBefore, reason);
		}
		return transferResult(CoinChangeResult.Status.SUCCESS, amount, amount, sourceBefore, targetBefore, reason);
	}

	private long insertionCapacity(Container inventory) {
		long capacity = 0;
		ItemStack coinTemplate = new ItemStack(this.coinItem);
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) {
				if (inventory.canPlaceItem(slot, coinTemplate)) {
					capacity = Math.addExact(capacity, Math.max(0, inventory.getMaxStackSize(coinTemplate)));
				}
			} else if (stack.getItem() == this.coinItem && inventory.canPlaceItem(slot, stack)) {
				capacity = Math.addExact(capacity, Math.max(0, inventory.getMaxStackSize(stack) - stack.getCount()));
			}
		}
		return capacity;
	}

	private CoinChangeResult result(
		CoinChangeResult.Status status,
		long requested,
		long changed,
		long before,
		ChangeReason reason
	) {
		return new CoinChangeResult(status, requested, changed, before, Math.addExact(before, changed), reason);
	}

	private CoinTransferResult transferResult(
		CoinChangeResult.Status status,
		long requested,
		long transferred,
		long sourceBefore,
		long targetBefore,
		ChangeReason reason
	) {
		return new CoinTransferResult(
			status,
			requested,
			transferred,
			sourceBefore,
			sourceBefore - transferred,
			targetBefore,
			Math.addExact(targetBefore, transferred),
			reason
		);
	}
}
