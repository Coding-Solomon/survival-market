package dev.shlomo.survivalmarket.gui;

import java.util.List;

public final class GuiLayout {
	public static final int ROWS = 6;
	public static final int SIZE = 54;
	public static final int PRODUCT_START = 9;
	public static final int PRODUCTS_PER_PAGE = 36;
	public static final int PREVIOUS = 45;
	public static final int SECONDARY_BACK = 46;
	public static final int DETAIL_PRODUCT = 22;
	public static final int DETAIL_INFO = 49;
	public static final int DETAIL_BUY_ONE = 28;
	public static final int DETAIL_BUY_STACK = 30;
	public static final int DETAIL_SELL_ONE = 32;
	public static final int DETAIL_SELL_STACK = 34;
	public static final int SEARCH = 48;
	public static final int NEXT = 53;
	public static final List<Integer> CATEGORY_SLOTS = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8);
	public static final List<Integer> BOARD_STALL_SLOTS = List.of(11, 13, 15, 29, 33);

	private GuiLayout() {
	}

	public static int pageCount(int itemCount) {
		if (itemCount < 0) {
			throw new IllegalArgumentException("Item count must not be negative");
		}
		return Math.max(1, (itemCount + PRODUCTS_PER_PAGE - 1) / PRODUCTS_PER_PAGE);
	}

	public static int clampPage(int page, int itemCount) {
		return Math.max(0, Math.min(page, pageCount(itemCount) - 1));
	}

	public static <T> List<T> page(List<T> items, int requestedPage) {
		int page = clampPage(requestedPage, items.size());
		int start = page * PRODUCTS_PER_PAGE;
		int end = Math.min(items.size(), start + PRODUCTS_PER_PAGE);
		return List.copyOf(items.subList(start, end));
	}
}
