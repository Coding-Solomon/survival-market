package dev.shlomo.survivalmarket.gui;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.price.PriceService;
import dev.shlomo.survivalmarket.product.GuiCategory;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.registry.ModItems;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.trade.TradeDirection;
import dev.shlomo.survivalmarket.trade.TradeFailure;
import dev.shlomo.survivalmarket.trade.TradeRequest;
import dev.shlomo.survivalmarket.trade.TradeResult;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;

/** Server-driven preview menu. It deliberately never delegates clicks to inventory logic. */
public final class MarketMenu extends ChestMenu {
	private final ServerPlayer player;
	private final MarketState marketState;
	private final GuiCatalogService catalog;
	private StallType stallType;
	private final BlockPos sourcePosition;
	private final Block sourceBlock;
	private final SimpleContainer display;
	private final PriceService prices = new PriceService();
	private final Map<Integer, Runnable> actions = new HashMap<>();
	private View view;
	private String categoryId;
	private ProductDefinition selectedProduct;
	private String searchQuery;
	private long detailRevision;
	private int page;

	private MarketMenu(
		int containerId,
		ServerPlayer player,
		MarketState marketState,
		GuiCatalogService catalog,
		StallType stallType,
		BlockPos sourcePosition,
		Block sourceBlock,
		SimpleContainer actualDisplay,
		String searchQuery
	) {
		super(MenuType.GENERIC_9x6, containerId, player.getInventory(), actualDisplay, GuiLayout.ROWS);
		this.display = actualDisplay;
		this.player = player;
		this.marketState = marketState;
		this.catalog = catalog;
		this.stallType = stallType;
		this.sourcePosition = sourcePosition;
		this.sourceBlock = sourceBlock;
		this.searchQuery = searchQuery;
		this.view = searchQuery != null ? View.PRODUCTS : stallType == null ? View.BOARD : View.CATEGORIES;
		refresh();
	}

	static MarketMenu create(
		int containerId,
		ServerPlayer player,
		MarketState marketState,
		GuiCatalogService catalog,
		StallType stallType,
		BlockPos sourcePosition,
		Block sourceBlock
	) {
		return new MarketMenu(containerId, player, marketState, catalog, stallType, sourcePosition, sourceBlock,
			new SimpleContainer(54), null);
	}

	static MarketMenu createSearch(
		int containerId,
		ServerPlayer player,
		MarketState marketState,
		GuiCatalogService catalog,
		BlockPos sourcePosition,
		Block sourceBlock,
		String query
	) {
		return new MarketMenu(containerId, player, marketState, catalog, null, sourcePosition, sourceBlock,
			new SimpleContainer(54), ProductSearch.normalize(query));
	}

	@Override
	public void clicked(int slot, int button, ContainerInput input, Player clickPlayer) {
		Runnable action = this.actions.get(slot);
		if (action != null) {
			action.run();
		}
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slot) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
		return false;
	}

	@Override
	public boolean canDragTo(Slot slot) {
		return false;
	}

	@Override
	public boolean stillValid(Player player) {
		return player == this.player
			&& this.catalog == MarketRuntime.catalog()
			&& this.player.distanceToSqr(
				this.sourcePosition.getX() + 0.5,
				this.sourcePosition.getY() + 0.5,
				this.sourcePosition.getZ() + 0.5
			) <= 64
			&& this.player.level().getBlockState(this.sourcePosition).is(this.sourceBlock);
	}

	View view() {
		return this.view;
	}

	int page() {
		return this.page;
	}

	private void refresh() {
		this.display.clearContent();
		this.actions.clear();
		switch (this.view) {
			case BOARD -> showBoard();
			case CATEGORIES -> showCategories();
			case PRODUCTS -> showProducts();
			case DETAIL -> showDetail();
		}
		broadcastFullState();
	}

	private void showBoard() {
		StallType[] types = StallType.values();
		Item[] icons = {Items.DIAMOND_PICKAXE, Items.IRON_PICKAXE, Items.COBBLESTONE, Items.OAK_LOG, Items.WHEAT};
		for (int index = 0; index < types.length; index++) {
			StallType type = types[index];
			StallState stall = this.marketState.stall(type).orElse(null);
			int products = this.catalog.visibleFor(this.player, type).size();
			int slot = GuiLayout.BOARD_STALL_SLOTS.get(index);
			put(slot, new ItemStack(icons[index]), stallName(type), List.of(
				"可用商品：" + products,
				"本金：" + (stall == null ? "尚未初始化" : stall.principal() + " 金币"),
				"点击进入交易"
			));
			this.actions.put(slot, () -> {
				this.stallType = type;
				this.categoryId = null;
				this.searchQuery = null;
				this.page = 0;
				this.view = View.CATEGORIES;
				refresh();
			});
		}
		put(GuiLayout.SEARCH, new ItemStack(Items.COMPASS), "搜索全部商品", List.of(
			"支持商品中文名和物品 ID", "点击后查看聊天栏中的搜索命令"
		));
		this.actions.put(GuiLayout.SEARCH, this::showSearchHelp);
	}

	private void showCategories() {
		List<ProductDefinition> visible = this.catalog.visibleFor(this.player, this.stallType);
		List<GuiCategory> categories = this.catalog.catalog().visibleCategories(visible);
		for (int index = 0; index < categories.size() && index < GuiLayout.CATEGORY_SLOTS.size(); index++) {
			GuiCategory category = categories.get(index);
			long count = visible.stream().filter(product -> product.guiCategory().equals(category.id())).count();
			int slot = GuiLayout.CATEGORY_SLOTS.get(index);
			put(slot, new ItemStack(Items.PAPER), category.title(), List.of("商品数量：" + count, "点击进入分类"));
			this.actions.put(slot, () -> {
				this.categoryId = category.id();
				this.page = 0;
				this.view = View.PRODUCTS;
				refresh();
			});
		}
		if (categories.isEmpty()) {
			put(GuiLayout.DETAIL_PRODUCT, new ItemStack(Items.BARRIER), "暂无可用商品", List.of("请安装联动模组或先完成对应进度"));
		}
		put(GuiLayout.SECONDARY_BACK, new ItemStack(Items.PAPER), "返回交易板", List.of());
		this.actions.put(GuiLayout.SECONDARY_BACK, () -> {
			this.stallType = null;
			this.selectedProduct = null;
			this.view = View.BOARD;
			refresh();
		});
		StallState stall = this.marketState.stall(this.stallType).orElse(null);
		put(GuiLayout.DETAIL_INFO, new ItemStack(Items.LECTERN), stallName(this.stallType), List.of(
			"本金：" + (stall == null ? "尚未初始化" : stall.principal() + " 金币"),
			"可用商品：" + visible.size() + " 种",
			"将鼠标移到商品上可查看库存、价格与补货时间"
		));
		put(GuiLayout.SEARCH, new ItemStack(Items.COMPASS), "搜索全部商品", List.of("点击后查看聊天栏中的搜索命令"));
		this.actions.put(GuiLayout.SEARCH, this::showSearchHelp);
	}

	private void showProducts() {
		List<ProductDefinition> visible;
		if (this.searchQuery == null) {
			visible = this.catalog.catalog().inCategory(
				this.catalog.visibleFor(this.player, this.stallType), this.categoryId
			);
		} else {
			List<ProductDefinition> allVisible = Arrays.stream(StallType.values())
				.flatMap(type -> this.catalog.visibleFor(this.player, type).stream()).toList();
			visible = ProductSearch.filter(allVisible, this.searchQuery);
			put(4, new ItemStack(Items.COMPASS), "搜索：" + this.searchQuery,
				List.of("找到 " + visible.size() + " 种商品", "覆盖全部已加载摊位"));
		}
		this.page = GuiLayout.clampPage(this.page, visible.size());
		List<ProductDefinition> pageItems = GuiLayout.page(visible, this.page);
		for (int index = 0; index < pageItems.size(); index++) {
			ProductDefinition product = pageItems.get(index);
			int slot = GuiLayout.PRODUCT_START + index;
			put(slot, productIcon(product), product.displayName(), productLore(product, false));
			this.actions.put(slot, () -> {
				this.stallType = product.stallType();
				this.selectedProduct = product;
				this.view = View.DETAIL;
				refresh();
			});
		}
		if (visible.isEmpty()) {
			put(GuiLayout.DETAIL_PRODUCT, new ItemStack(Items.BARRIER),
				this.searchQuery == null ? "此分类暂无商品" : "没有找到匹配商品", List.of("可以更换关键词重新搜索"));
		}
		navigation(visible.size());
	}

	private void showDetail() {
		if (this.selectedProduct == null) {
			this.view = View.CATEGORIES;
			refresh();
			return;
		}
		ProductDefinition product = this.selectedProduct;
		StallState stall = this.marketState.stall(this.stallType).orElse(null);
		this.detailRevision = stall == null ? -1 : stall.revision();
		long displayedRevision = this.detailRevision;
		put(GuiLayout.DETAIL_PRODUCT, productIcon(product), product.displayName(), productLore(product, true));
		boolean logger = this.stallType == StallType.LOGGER;
		boolean grouped = product.tradeUnit() > 1;
		put(GuiLayout.DETAIL_INFO, new ItemStack(Items.PAPER), "交易说明", List.of(
			"本金：" + (stall == null ? "尚未初始化" : stall.principal() + " 金币"),
			logger ? "伐木摊按 64 个／组整组交易"
				: grouped ? "成交数量：半组 32 个或一组 64 个" : "钻石工具可逐件或批量交易",
			"库存变化后旧报价不会成交"
		));
		int unit = product.tradeUnit();
		int maximumTrade = logger ? 640 : 64;
		String buyOne = logger ? "购买 1 组（64 个）" : grouped ? "购买半组（32 个）" : "购买 1 个";
		String buyStack = logger ? "购买最多 10 组" : grouped ? "购买 1 组（64 个）" : "购买最多 64 个";
		String sellOne = logger ? "出售 1 组（64 个）" : grouped ? "出售半组（32 个）" : "出售 1 个";
		String sellStack = logger ? "出售最多 10 组" : grouped ? "出售 1 组（64 个）" : "出售最多 64 个";
		if (stall != null && product.allowPlayerBuy() && !product.progressionMaterial()) {
			put(GuiLayout.DETAIL_BUY_ONE, productIcon(product), buyOne, List.of("从摊位买入，金币转入本金"));
			this.actions.put(GuiLayout.DETAIL_BUY_ONE,
				() -> trade(TradeDirection.BUY_FROM_STALL, unit, displayedRevision));
			put(GuiLayout.DETAIL_BUY_STACK, productIcon(product), buyStack, List.of("按当前报价与库存成批购买"));
			this.actions.put(GuiLayout.DETAIL_BUY_STACK,
				() -> trade(TradeDirection.BUY_FROM_STALL, maximumTrade, displayedRevision));
		}
		if (stall != null && product.allowPlayerSell() && !product.cookedOrMeal()) {
			put(GuiLayout.DETAIL_SELL_ONE, new ItemStack(ModItems.COIN), sellOne, List.of("物品交给摊位，从本金获得金币"));
			this.actions.put(GuiLayout.DETAIL_SELL_ONE,
				() -> trade(TradeDirection.SELL_TO_STALL, unit, displayedRevision));
			put(GuiLayout.DETAIL_SELL_STACK, new ItemStack(ModItems.COIN), sellStack, List.of("按当前报价与收购上限成批出售"));
			this.actions.put(GuiLayout.DETAIL_SELL_STACK,
				() -> trade(TradeDirection.SELL_TO_STALL, maximumTrade, displayedRevision));
		}
		put(GuiLayout.PREVIOUS, new ItemStack(Items.ARROW), "返回商品列表", List.of());
		this.actions.put(GuiLayout.PREVIOUS, () -> {
			this.view = View.PRODUCTS;
			refresh();
		});
		put(GuiLayout.SECONDARY_BACK, new ItemStack(Items.PAPER), "返回分类", List.of());
		this.actions.put(GuiLayout.SECONDARY_BACK, () -> {
			this.searchQuery = null;
			this.selectedProduct = null;
			this.view = View.CATEGORIES;
			refresh();
		});
	}

	private void trade(TradeDirection direction, int amount, long expectedRevision) {
		ProductDefinition product = this.selectedProduct;
		if (product == null || expectedRevision < 0 || this.catalog != MarketRuntime.catalog()) {
			message("摊位尚未初始化，暂时无法交易");
			refresh();
			return;
		}
		boolean stillVisible = this.catalog.visibleFor(this.player, this.stallType).stream()
			.anyMatch(candidate -> candidate.equals(product));
		Item item = BuiltInRegistries.ITEM.getOptional(product.itemId()).orElse(null);
		if (!stillVisible || item == null) {
			message("商品状态已变化，本次交易未执行");
			this.selectedProduct = null;
			this.view = View.CATEGORIES;
			refresh();
			return;
		}
		TradeRequest request = new TradeRequest(
			this.stallType, product.productId(), direction, amount, expectedRevision
		);
		TradeResult result = MarketRuntime.tradeService(this.marketState, product, item).execute(
			this.player.getInventory(), this.player.getUUID(), request, this.player.level().getGameTime()
		);
		if (result.success()) {
			String action = direction == TradeDirection.BUY_FROM_STALL ? "购买" : "出售";
			String coinAction = direction == TradeDirection.BUY_FROM_STALL ? "支付" : "获得";
			message(action + "成功：" + product.displayName() + " × " + result.quote().executableAmount()
				+ "，" + coinAction + " " + result.quote().totalPrice() + " 金币");
		} else {
			message(failureMessage(result.quote().failure(), direction));
		}
		refresh();
	}

	private void message(String text) {
		this.player.sendOverlayMessage(Component.literal(text));
	}

	private String failureMessage(TradeFailure failure, TradeDirection direction) {
		int unit = this.selectedProduct == null ? 0 : this.selectedProduct.tradeUnit();
		return switch (failure) {
			case INVALID_AMOUNT -> "交易数量无效";
			case PRODUCT_MISMATCH -> "商品信息不匹配，交易未执行";
			case STALL_NOT_INITIALIZED -> "摊位尚未初始化";
			case REVISION_CONFLICT -> "库存或本金已变化，请根据新报价重新点击";
			case DIRECTION_NOT_ALLOWED -> "此商品不允许该方向的交易";
			case OUT_OF_STOCK -> "库存不足：一次交易至少需要 " + unit + " 个，请等待补货";
			case STOCK_FULL -> "暂停收购：库存已达到 "
				+ (this.selectedProduct == null ? 0 : this.selectedProduct.stopBuyingStock()) + " 个上限";
			case PRICE_UNAVAILABLE -> "当前没有可用报价";
			case PRICE_OVERFLOW -> "报价超出可处理范围，交易未执行";
			case INSUFFICIENT_COINS -> direction == TradeDirection.BUY_FROM_STALL
				? "金币不足" : "背包没有足够的金币存放空间";
			case INSUFFICIENT_ITEMS -> "物品不足：一次出售需要 " + unit + " 个对应物品";
			case INSUFFICIENT_ITEM_SPACE -> "背包空间不足";
			case INSUFFICIENT_PRINCIPAL -> "摊位本金不足：请先向该摊位购买商品，让金币回流";
			case TRADING_FROZEN -> "交易已因安全检查暂停";
			case TRANSACTION_FAILED -> "交易未执行，请稍后重试";
			case NONE -> "交易未执行";
		};
	}

	private void showSearchHelp() {
		this.player.closeContainer();
		this.player.sendSystemMessage(Component.literal("商品搜索：按 T 打开聊天栏，输入 /market search 关键词"));
		this.player.sendSystemMessage(Component.literal("例如：/market search 侦测器；也可以输入 minecraft:observer"));
	}

	private void navigation(int itemCount) {
		int pages = GuiLayout.pageCount(itemCount);
		if (this.page > 0) {
			put(GuiLayout.PREVIOUS, new ItemStack(Items.ARROW), "上一页", List.of("当前 " + (this.page + 1) + " / " + pages));
			this.actions.put(GuiLayout.PREVIOUS, () -> {
				this.page--;
				refresh();
			});
		}
		put(GuiLayout.SECONDARY_BACK, new ItemStack(Items.PAPER),
			this.searchQuery == null ? "返回分类" : "返回交易板", List.of());
		this.actions.put(GuiLayout.SECONDARY_BACK, () -> {
			if (this.searchQuery != null) {
				this.searchQuery = null;
				this.stallType = null;
				this.selectedProduct = null;
				this.view = View.BOARD;
			} else {
				this.view = View.CATEGORIES;
			}
			refresh();
		});
		put(GuiLayout.SEARCH, new ItemStack(Items.COMPASS), "重新搜索", List.of("点击后查看聊天栏中的搜索命令"));
		this.actions.put(GuiLayout.SEARCH, this::showSearchHelp);
		if (this.page + 1 < pages) {
			put(GuiLayout.NEXT, new ItemStack(Items.ARROW), "下一页", List.of("当前 " + (this.page + 1) + " / " + pages));
			this.actions.put(GuiLayout.NEXT, () -> {
				this.page++;
				refresh();
			});
		}
	}

	private List<String> productLore(ProductDefinition product, boolean detail) {
		StallState stall = this.marketState.stall(product.stallType()).orElse(null);
		long stock = stall == null ? 0 : stall.stock(product.productId());
		OptionalInt buy = this.prices.buyPrice(product, stock);
		OptionalInt sell = this.prices.sellPrice(product, stock);
		List<String> lines = new ArrayList<>();
		if (this.searchQuery != null && !detail) {
			lines.add("所属摊位：" + stallName(product.stallType()));
		}
		lines.add("库存：" + stock + " / " + product.maximumStock());
		String priceUnit = product.stallType() == StallType.LOGGER ? " / 组（64 个）"
			: product.tradeUnit() == 32 ? " / 半组（32 个）" : "";
		if (buy.isPresent()) {
			lines.add("购买价格：" + buy.getAsInt() + " 金币" + priceUnit);
			if (detail && stock < product.tradeUnit()) {
				lines.add("库存不足一次成交：至少需要 " + product.tradeUnit() + " 个");
			}
			if (detail && countPlayerItem(ModItems.COIN) < buy.getAsInt()) {
				lines.add("金币不足：当前 " + countPlayerItem(ModItems.COIN) + " / 单次需要 " + buy.getAsInt());
			}
		} else if (product.progressionMaterial()) {
			lines.add("首领材料：只收购，不出售");
		} else if (!product.allowPlayerBuy()) {
			lines.add("摊位不出售此商品");
		} else if (stock < product.tradeUnit()) {
			lines.add("当前不可购买：库存不足 " + product.tradeUnit() + " 个");
		} else {
			lines.add("当前不可购买：没有可用买价");
		}
		if (sell.isPresent()) {
			lines.add("出售价格：" + sell.getAsInt() + " 金币" + priceUnit);
			if (detail && stall != null && stall.principal() < sell.getAsInt()) {
				lines.add("本金不足：当前 " + stall.principal() + " / 单次需要 " + sell.getAsInt());
			}
			if (detail && countPlayerItem(productItem(product)) < product.tradeUnit()) {
				lines.add("物品不足：当前 " + countPlayerItem(productItem(product))
					+ " / 单次需要 " + product.tradeUnit());
			}
		} else if (product.cookedOrMeal()) {
			lines.add("熟食与料理：只出售，不回购");
		} else if (!product.allowPlayerSell()) {
			lines.add("摊位不收购此商品");
		} else if (stock + product.tradeUnit() > product.stopBuyingStock()) {
			lines.add("暂停收购：库存 " + stock + " / 收购上限 " + product.stopBuyingStock());
		} else {
			lines.add("暂停收购：没有可用收购价");
		}
		if (detail && product.tradeUnit() == 32) {
			lines.add("成交数量：半组 32 个或一组 64 个");
		}
		if (product.restock().enabled()) {
			this.marketState.restock(product.productId()).ifPresentOrElse(restock -> {
				long remainingTicks = Math.max(0, restock.nextRestockGameTime() - this.player.level().getGameTime());
				lines.add("下次补货检查：约 " + (remainingTicks / 20 + (remainingTicks % 20 == 0 ? 0 : 1)) + " 秒");
			}, () -> lines.add("补货：等待调度"));
		}
		lines.add(detail ? "商品 ID：" + product.productId() : "点击查看详情与交易按钮");
		return lines;
	}

	private Item productItem(ProductDefinition product) {
		return BuiltInRegistries.ITEM.getOptional(product.itemId()).orElse(Items.BARRIER);
	}

	private long countPlayerItem(Item item) {
		long count = 0;
		for (int slot = 0; slot < this.player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = this.player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private ItemStack productIcon(ProductDefinition product) {
		Item item = BuiltInRegistries.ITEM.getOptional(product.itemId()).orElse(Items.BARRIER);
		return new ItemStack(item, product.tradeUnit());
	}

	private void put(int slot, ItemStack stack, String name, List<String> lore) {
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		stack.set(DataComponents.LORE, new ItemLore(lore.stream().<Component>map(Component::literal).toList()));
		this.display.setItem(slot, stack);
	}

	private static String stallName(StallType type) {
		return switch (type) {
			case DIAMOND_CRAFTER -> "钻石工匠台";
			case MINER -> "矿工摊";
			case QUARRY -> "采石摊";
			case LOGGER -> "伐木摊";
			case PASTURE -> "牧场摊";
		};
	}

	enum View {
		BOARD,
		CATEGORIES,
		PRODUCTS,
		DETAIL
	}
}
