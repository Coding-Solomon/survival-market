package dev.shlomo.survivalmarket.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ItemServiceTest {
	private ItemService service;

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		bindStackSize(Items.BREAD);
		bindStackSize(Items.DIRT);
	}

	private static void bindStackSize(Item item) {
		item.builtInRegistryHolder().bindComponents(
			DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build()
		);
	}

	@BeforeEach
	void createService() {
		this.service = new ItemService(Items.BREAD);
	}

	@Test
	void withdrawalSpansStacksAndReportsBeforeAndAfter() {
		SimpleContainer inventory = new SimpleContainer(3);
		inventory.setItem(0, new ItemStack(Items.BREAD, 10));
		inventory.setItem(1, new ItemStack(Items.DIRT, 64));
		inventory.setItem(2, new ItemStack(Items.BREAD, 20));

		ItemChangeResult result = this.service.withdraw(inventory, 25);

		assertTrue(result.success());
		assertEquals(30, result.before());
		assertEquals(5, result.after());
		assertEquals(25, result.changedAmount());
		assertEquals(5, this.service.count(inventory));
		assertEquals(Items.DIRT, inventory.getItem(1).getItem());
	}

	@Test
	void onlyExactDefaultComponentsAreCountedOrMoved() {
		SimpleContainer inventory = new SimpleContainer(2);
		inventory.setItem(0, new ItemStack(Items.BREAD, 7));
		ItemStack renamed = new ItemStack(Items.BREAD, 9);
		renamed.set(DataComponents.CUSTOM_NAME, Component.literal("not the market product"));
		inventory.setItem(1, renamed);

		assertEquals(7, this.service.count(inventory));
		assertFalse(this.service.withdraw(inventory, 8).success());
		assertEquals(9, inventory.getItem(1).getCount());
		assertTrue(this.service.withdraw(inventory, 7).success());
		assertEquals(9, inventory.getItem(1).getCount());
	}

	@Test
	void depositMergesThenSplitsAcrossEmptySlots() {
		SimpleContainer inventory = new SimpleContainer(3);
		inventory.setItem(0, new ItemStack(Items.BREAD, 60));
		inventory.setItem(1, new ItemStack(Items.DIRT, 64));

		ItemChangeResult result = this.service.deposit(inventory, 68);

		assertTrue(result.success());
		assertEquals(128, result.after());
		assertEquals(64, inventory.getItem(0).getCount());
		assertEquals(64, inventory.getItem(2).getCount());
		assertEquals(Items.DIRT, inventory.getItem(1).getItem());
	}

	@Test
	void failedDepositAndWithdrawalAreAtomic() {
		SimpleContainer full = new SimpleContainer(new ItemStack(Items.DIRT, 64));
		ItemChangeResult noSpace = this.service.deposit(full, 1);
		assertEquals(ItemChangeResult.Status.INSUFFICIENT_SPACE, noSpace.status());
		assertEquals(Items.DIRT, full.getItem(0).getItem());
		assertEquals(64, full.getItem(0).getCount());

		ItemChangeResult insufficient = this.service.withdraw(full, 1);
		assertEquals(ItemChangeResult.Status.INSUFFICIENT_ITEMS, insufficient.status());
		assertEquals(0, insufficient.changedAmount());
		assertEquals(0, this.service.count(full));
	}
}
