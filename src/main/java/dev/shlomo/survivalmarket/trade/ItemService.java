package dev.shlomo.survivalmarket.trade;

import java.util.Objects;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Moves one exact item/component combination without creating items or changing stock. */
public final class ItemService {
	private final Item item;

	public ItemService(Item item) {
		this.item = Objects.requireNonNull(item, "item");
	}

	public long count(Container inventory) {
		long total = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (matches(stack)) {
				total = Math.addExact(total, stack.getCount());
			}
		}
		return total;
	}

	public boolean canInsert(Container inventory, long amount) {
		if (amount < 0) {
			throw new IllegalArgumentException("Amount must not be negative");
		}
		return capacity(inventory) >= amount;
	}

	public ItemChangeResult withdraw(Container inventory, long amount) {
		long before = count(inventory);
		if (amount < 0) {
			return withdrawalResult(ItemChangeResult.Status.INVALID_AMOUNT, amount, 0, before);
		}
		if (amount > before) {
			return withdrawalResult(ItemChangeResult.Status.INSUFFICIENT_ITEMS, amount, 0, before);
		}
		if (amount == 0) {
			return withdrawalResult(ItemChangeResult.Status.SUCCESS, 0, 0, before);
		}
		long remaining = amount;
		for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!matches(stack)) {
				continue;
			}
			int removed = (int) Math.min(remaining, stack.getCount());
			stack.shrink(removed);
			inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
			remaining -= removed;
		}
		if (remaining != 0) {
			throw new IllegalStateException("Item count changed during withdrawal");
		}
		inventory.setChanged();
		return withdrawalResult(ItemChangeResult.Status.SUCCESS, amount, amount, before);
	}

	public ItemChangeResult deposit(Container inventory, long amount) {
		long before = count(inventory);
		if (amount < 0) {
			return result(ItemChangeResult.Status.INVALID_AMOUNT, amount, 0, before);
		}
		if (amount == 0) {
			return result(ItemChangeResult.Status.SUCCESS, 0, 0, before);
		}
		if (!canInsert(inventory, amount)) {
			return result(ItemChangeResult.Status.INSUFFICIENT_SPACE, amount, 0, before);
		}
		long remaining = amount;
		ItemStack template = new ItemStack(this.item);
		for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!matches(stack) || !inventory.canPlaceItem(slot, stack)) {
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
			if (!stack.isEmpty() || !inventory.canPlaceItem(slot, template)) {
				continue;
			}
			int capacity = Math.max(0, inventory.getMaxStackSize(template));
			int added = (int) Math.min(remaining, capacity);
			if (added > 0) {
				inventory.setItem(slot, new ItemStack(this.item, added));
				remaining -= added;
			}
		}
		if (remaining != 0) {
			throw new IllegalStateException("Item capacity changed during deposit");
		}
		inventory.setChanged();
		return result(ItemChangeResult.Status.SUCCESS, amount, amount, before);
	}

	private boolean matches(ItemStack stack) {
		return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, new ItemStack(this.item));
	}

	private long capacity(Container inventory) {
		long capacity = 0;
		ItemStack template = new ItemStack(this.item);
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) {
				if (inventory.canPlaceItem(slot, template)) {
					capacity = Math.addExact(capacity, Math.max(0, inventory.getMaxStackSize(template)));
				}
			} else if (matches(stack) && inventory.canPlaceItem(slot, stack)) {
				capacity = Math.addExact(capacity, Math.max(0, inventory.getMaxStackSize(stack) - stack.getCount()));
			}
		}
		return capacity;
	}

	private static ItemChangeResult result(ItemChangeResult.Status status, long requested, long changed, long before) {
		return new ItemChangeResult(status, requested, changed, before, Math.addExact(before, changed));
	}

	private static ItemChangeResult withdrawalResult(
		ItemChangeResult.Status status,
		long requested,
		long changed,
		long before
	) {
		return new ItemChangeResult(status, requested, changed, before, Math.subtractExact(before, changed));
	}
}
