package dev.shlomo.survivalmarket.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

final class GuiLayoutTest {
	@Test
	void pageCountCoversEmptyAndExactBoundaries() {
		assertEquals(1, GuiLayout.pageCount(0));
		assertEquals(1, GuiLayout.pageCount(1));
		assertEquals(1, GuiLayout.pageCount(36));
		assertEquals(2, GuiLayout.pageCount(37));
		assertEquals(3, GuiLayout.pageCount(73));
	}

	@Test
	void requestedPagesAreClampedToValidRange() {
		assertEquals(0, GuiLayout.clampPage(-5, 100));
		assertEquals(2, GuiLayout.clampPage(99, 100));
		assertEquals(0, GuiLayout.clampPage(99, 0));
		assertThrows(IllegalArgumentException.class, () -> GuiLayout.pageCount(-1));
	}

	@Test
	void pagesContain36OrderedProductsWithoutOverlap() {
		List<Integer> products = IntStream.range(0, 73).boxed().toList();
		assertEquals(36, GuiLayout.page(products, 0).size());
		assertEquals(36, GuiLayout.page(products, 1).size());
		assertEquals(List.of(72), GuiLayout.page(products, 2));
		assertEquals(36, GuiLayout.page(products, 1).getFirst());
		assertEquals(35, GuiLayout.page(products, 0).getLast());
	}

	@Test
	void menuSlotsStayInsideVanillaNineBySixInventory() {
		assertEquals(54, GuiLayout.SIZE);
		assertEquals(36, GuiLayout.PRODUCTS_PER_PAGE);
		assertEquals(45, GuiLayout.PRODUCT_START + GuiLayout.PRODUCTS_PER_PAGE);
		assertTrueAll(GuiLayout.CATEGORY_SLOTS);
		assertTrueAll(GuiLayout.BOARD_STALL_SLOTS);
	}

	private static void assertTrueAll(List<Integer> slots) {
		for (int slot : slots) {
			assertEquals(true, slot >= 0 && slot < GuiLayout.SIZE);
		}
	}
}
