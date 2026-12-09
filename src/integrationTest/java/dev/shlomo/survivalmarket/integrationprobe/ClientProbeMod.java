package dev.shlomo.survivalmarket.integrationprobe;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.exploration.ExplorationLootPlanner;
import dev.shlomo.survivalmarket.exploration.ExplorationLootService;
import dev.shlomo.survivalmarket.gui.GuiLayout;
import dev.shlomo.survivalmarket.gui.MarketMenu;
import dev.shlomo.survivalmarket.gui.MarketMenus;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.registry.ModBlocks;
import dev.shlomo.survivalmarket.registry.ModItems;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;

/** Isolated real-client rendering and Screen mouse-event regression. Never shipped in the main JAR. */
public final class ClientProbeMod implements ClientModInitializer {
	private static final int IMAGE_WIDTH = 176;
	private static final int IMAGE_HEIGHT = 222;
	private static final int MAX_TICKS = 7200;
	private static final int SETTLE_TICKS = 8;
	private static final int SCREENSHOT_TIMEOUT_TICKS = 120;

	private final Minecraft minecraft = Minecraft.getInstance();
	private final List<String> screenshots = new ArrayList<>();
	private Phase phase = Phase.WAIT_WORLD;
	private Phase afterCapture;
	private int ticks;
	private int phaseTicks;
	private int initialJournal = -1;
	private long initialGenerated = -1;
	private volatile boolean prepared;
	private volatile boolean prepareStarted;
	private volatile boolean queryStarted;
	private volatile ServerSnapshot snapshot;
	private ServerSnapshot finalSnapshot;
	private volatile Throwable serverFailure;
	private File screenshotFile;
	private String screenshotName;
	private String twilightMode;
	private int screenshotRequestTick;
	private boolean finished;

	@Override
	public void onInitializeClient() {
		MarketRuntime.verifyIntegrationCatalog();
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
		SurvivalMarketMod.LOGGER.info("Real client probe registered; isolated Screen mouse events and screenshots enabled");
	}

	private void onEndTick(Minecraft client) {
		if (this.finished) {
			return;
		}
		this.ticks++;
		this.phaseTicks++;
		if (this.ticks % 200 == 0) {
			SurvivalMarketMod.LOGGER.info("Client probe heartbeat: phase={}, player={}, screen={}",
				this.phase, this.minecraft.player != null,
				this.minecraft.gui.screen() == null ? "none" : this.minecraft.gui.screen().getClass().getName());
		}
		try {
			if (this.serverFailure != null) {
				throw this.serverFailure;
			}
			if (this.ticks > MAX_TICKS) {
				throw new IllegalStateException("Client probe timed out in phase " + this.phase);
			}
			switch (this.phase) {
				case WAIT_WORLD -> prepareWhenWorldReady();
				case OPEN_SCREEN -> waitForMarketScreen();
				case OPEN_SETTLE -> captureCategoriesWhenSettled();
				case CAPTURE -> waitForScreenshot();
				case CLICK_CATEGORY -> clickCategory();
				case WAIT_PRODUCTS -> clickTeaWhenVisible();
				case CLICK_PRODUCT -> clickTea();
				case WAIT_DETAIL -> waitForTeaDetail();
				case DECIDE -> decideTradeOrReload();
				case WAIT_BUY -> waitForPurchase();
				case CLICK_SELL -> clickSell();
				case WAIT_SELL -> waitForSale();
				case VERIFY_RELOAD -> verifyReload();
				case FINISH -> pass();
			}
		} catch (Throwable throwable) {
			fail(throwable);
		}
	}

	private void prepareWhenWorldReady() {
		if (this.minecraft.player == null || this.minecraft.getSingleplayerServer() == null) {
			return;
		}
		if (this.prepared) {
			changePhase(Phase.OPEN_SCREEN);
			return;
		}
		if (this.prepareStarted || this.phaseTicks < 20) {
			return;
		}
		this.prepareStarted = true;
		var server = this.minecraft.getSingleplayerServer();
		var playerId = this.minecraft.player.getUUID();
		server.execute(() -> {
			try {
				MarketState state = MarketStateStore.get(server);
				ServerPlayer player = server.getPlayerList().getPlayer(playerId);
				require(player != null, "Integrated-server player is missing");
				this.initialJournal = state.tradeLog().size();
				this.initialGenerated = state.ledgerSnapshot().generatedTotal();
				require(this.initialJournal == 4 || this.initialJournal == 6,
					"Expected the copied server-test journal to contain 4 or 6 entries, got " + this.initialJournal);
				StallState initial = state.stall(StallType.PASTURE).orElseThrow();
				require(initial.stock("ganyssurface_tea_leaves") == 32, "Initial persisted tea stock is not 32");
				long expectedInitialPrincipal = this.initialJournal == 6 ? 130 : 129;
				require(initial.principal() == expectedInitialPrincipal,
					"Initial persisted pasture principal is not " + expectedInitialPrincipal);

				BlockPos boardPos = player.blockPosition().relative(Direction.NORTH, 2);
				server.overworld().setBlock(boardPos, ModBlocks.TRADING_BOARD.defaultBlockState(), 3);
				player.teleportTo(boardPos.getX() + 0.5, boardPos.getY() + 1.0, boardPos.getZ() + 2.5);
				require(MarketMenus.openSearch(player, "侦测器"), "Real client world rejected the search command target");
				require(player.containerMenu instanceof MarketMenu, "Real client world did not create the search menu");
				verifyTwilightLoot(server, player, state, this.initialJournal == 6);
				this.initialGenerated = state.ledgerSnapshot().generatedTotal();
				if (this.initialJournal == 4) {
					player.getInventory().setItem(9, new ItemStack(ModItems.COIN, 64));
				}
				MarketMenus.openBoard(player, state, boardPos, ModBlocks.TRADING_BOARD);
				require(player.containerMenu instanceof MarketMenu, "Server did not create the real MarketMenu");
				this.prepared = true;
			} catch (Throwable throwable) {
				this.serverFailure = throwable;
			}
		});
	}

	private void waitForMarketScreen() {
		if (!(this.minecraft.gui.screen() instanceof ContainerScreen screen)
			|| !(screen.getMenu() instanceof ChestMenu menu)
			|| menu.getRowCount() != 6
			|| !(this.minecraft.player.containerMenu instanceof ChestMenu)) {
			if (this.phaseTicks > 200) {
				throw new IllegalStateException("Real client did not display the synchronized generic 9x6 market screen");
			}
			return;
		}
		int pastureSlot = GuiLayout.BOARD_STALL_SLOTS.get(4);
		require(menu.getSlot(pastureSlot).getItem().is(net.minecraft.world.item.Items.WHEAT),
			"Trading-board pasture icon was not synchronized to the client");
		click(pastureSlot);
		changePhase(Phase.OPEN_SETTLE);
	}

	private void captureCategoriesWhenSettled() {
		marketScreen();
		if (this.phaseTicks >= 20) {
			capture(prefix() + "categories.png", Phase.CLICK_CATEGORY);
		}
	}

	private void clickCategory() {
		if (this.phaseTicks < SETTLE_TICKS) {
			return;
		}
		click(0);
		changePhase(Phase.WAIT_PRODUCTS);
	}

	private void clickTeaWhenVisible() {
		if (this.phaseTicks < SETTLE_TICKS) {
			return;
		}
		ContainerScreen screen = marketScreen();
		Item tea = teaItem();
		for (int slot = 9; slot < 45; slot++) {
			if (screen.getMenu().getSlot(slot).getItem().is(tea)) {
				capture(prefix() + "products.png", Phase.CLICK_PRODUCT);
				return;
			}
		}
		if (this.phaseTicks > 200) {
			throw new IllegalStateException("Tea was not visible in the synchronized client product list");
		}
	}

	private void clickTea() {
		if (this.phaseTicks < SETTLE_TICKS) {
			return;
		}
		ContainerScreen screen = marketScreen();
		Item tea = teaItem();
		for (int slot = 9; slot < 45; slot++) {
			if (screen.getMenu().getSlot(slot).getItem().is(tea)) {
				click(slot);
				changePhase(Phase.WAIT_DETAIL);
				return;
			}
		}
		throw new IllegalStateException("Tea disappeared before the product click");
	}

	private void waitForTeaDetail() {
		if (this.phaseTicks < SETTLE_TICKS) {
			return;
		}
		ContainerScreen screen = marketScreen();
		Item tea = teaItem();
		if (screen.getMenu().getSlot(22).getItem().is(tea) && screen.getMenu().getSlot(28).getItem().is(tea)) {
			capture(prefix() + "detail.png", Phase.DECIDE);
		} else if (this.phaseTicks > 200) {
			throw new IllegalStateException("Tea detail and buy-one button did not synchronize");
		}
	}

	private void decideTradeOrReload() {
		if (this.phaseTicks < SETTLE_TICKS) {
			return;
		}
		if (this.initialJournal == 6) {
			changePhase(Phase.VERIFY_RELOAD);
			return;
		}
		click(28);
		requestQuery();
		changePhase(Phase.WAIT_BUY);
	}

	private void waitForPurchase() {
		ServerSnapshot current = pollServer();
		if (current == null) {
			return;
		}
		if (current.journal() == 5) {
			SurvivalMarketMod.LOGGER.info("Real client purchase snapshot: {}", current);
			require(current.stock() == 0, "Real client purchase did not reduce tea stock to 0: " + current);
			require(current.principal() == 131, "Real client purchase did not raise principal to 131: " + current);
			require(current.coins() == 62, "Real client purchase did not leave 62 player coins: " + current);
			require(current.tea() == 32, "Real client purchase did not deliver 32 tea items");
			capture("first-after-buy.png", Phase.CLICK_SELL);
		} else if (this.phaseTicks > 200) {
			throw new IllegalStateException("Purchase click did not produce the fifth server journal entry");
		}
	}

	private void clickSell() {
		if (this.phaseTicks < SETTLE_TICKS) {
			return;
		}
		ContainerScreen screen = marketScreen();
		require(screen.getMenu().getSlot(32).getItem().is(ModItems.COIN), "Sell-one button is missing after the purchase");
		click(32);
		requestQuery();
		changePhase(Phase.WAIT_SELL);
	}

	private void waitForSale() {
		ServerSnapshot current = pollServer();
		if (current == null) {
			return;
		}
		if (current.journal() == 6) {
			assertFinalState(current);
			this.finalSnapshot = current;
			capture("first-complete.png", Phase.FINISH);
		} else if (this.phaseTicks > 200) {
			throw new IllegalStateException("Sale click did not produce the sixth server journal entry");
		}
	}

	private void verifyReload() {
		ServerSnapshot current = pollServer();
		if (current == null) {
			return;
		}
		if (current.journal() == 6) {
			assertFinalState(current);
			this.finalSnapshot = current;
			capture("reload-verified.png", Phase.FINISH);
		} else if (this.phaseTicks > 200) {
			throw new IllegalStateException("Reloaded world no longer has six journal entries");
		}
	}

	private ServerSnapshot pollServer() {
		if (this.snapshot != null) {
			ServerSnapshot current = this.snapshot;
			this.snapshot = null;
			return current;
		}
		if (this.queryStarted || this.phaseTicks % 5 != 0) {
			return null;
		}
		readServerAsync();
		return null;
	}

	private void requestQuery() {
		this.snapshot = null;
		this.queryStarted = false;
	}

	private void readServerAsync() {
		this.queryStarted = true;
		var server = this.minecraft.getSingleplayerServer();
		var playerId = this.minecraft.player.getUUID();
		server.execute(() -> {
			try {
				MarketState state = MarketStateStore.get(server);
				StallState stall = state.stall(StallType.PASTURE).orElseThrow();
				ServerPlayer player = server.getPlayerList().getPlayer(playerId);
				require(player != null, "Server player disappeared during client probe");
				this.snapshot = new ServerSnapshot(
					state.tradeLog().size(), stall.stock("ganyssurface_tea_leaves"), stall.principal(),
					count(player, ModItems.COIN), count(player, teaItem()), state.ledgerSnapshot().initialTotal(),
					state.ledgerSnapshot().generatedTotal(), state.ledgerSnapshot().destroyedTotal(), state.restocks().size(),
					String.valueOf(state.tradeLog().getLast())
				);
			} catch (Throwable throwable) {
				this.serverFailure = throwable;
			} finally {
				this.queryStarted = false;
			}
		});
	}

	private void verifyTwilightLoot(
		net.minecraft.server.MinecraftServer server, ServerPlayer player, MarketState state, boolean reload
	) {
		ServerLevel twilight = server.getLevel(ResourceKey.create(
			Registries.DIMENSION, Identifier.parse("twilightforest:twilight_forest")
		));
		require(twilight != null, "The real client world has no Twilight Forest dimension");
		BlockPos position = new BlockPos(player.blockPosition().getX(), 80, player.blockPosition().getZ());
		twilight.getChunkAt(position);
		twilight.setBlock(position, Blocks.CHEST.defaultBlockState(), 3);
		RandomizableContainer chest = (RandomizableContainer) twilight.getBlockEntity(position);
		chest.clearContent();
		ResourceKey<LootTable> table = ResourceKey.create(
			Registries.LOOT_TABLE, Identifier.parse("twilightforest:chests/hill_1")
		);
		long lootSeed = -1;
		ExplorationLootPlanner.LootPlan expected = null;
		for (long candidate = 0; candidate < 1000; candidate++) {
			var plan = ExplorationLootPlanner.plan(
				"twilightforest:twilight_forest", table.identifier().toString(), position,
				twilight.getSeed(), candidate, state.ledgerSnapshot().pendingGeneration()
			);
			if (plan.amount() > 0) {
				lootSeed = candidate;
				expected = plan;
				break;
			}
		}
		require(expected != null, "No positive Twilight loot seed was found");
		chest.setLootTable(table, lootSeed);
		var before = state.ledgerSnapshot();
		if (reload) {
			require(state.generation(expected.generationId()).isPresent(),
				"Reloaded world lost the Twilight chest generation record");
			ExplorationLootService.onUseContainer(player, twilight, position);
			require(countCoins(chest) == 0, "Reloaded Twilight chest duplicated coins");
			require(state.ledgerSnapshot().equals(before), "Reloaded Twilight chest changed the coin ledger");
			this.twilightMode = "duplicate-blocked";
		} else {
			require(state.generation(expected.generationId()).isEmpty(),
				"First client run unexpectedly reused a Twilight generation record");
			ExplorationLootService.onUseContainer(player, twilight, position);
			require(expected.amount() >= 1 && expected.amount() <= 2, "Twilight reward escaped its 1-2 range");
			require(countCoins(chest) == expected.amount(), "Twilight original loot overwrote or lost the coins");
			require(chest.getLootTable() == null, "Twilight original loot table was not unpacked");
			require(hasOriginalLoot(chest), "Twilight chest contains coins but no original loot");
			require(state.ledgerSnapshot().generatedTotal() == before.generatedTotal() + expected.amount(),
				"Twilight chest issued an incorrect ledger amount");
			require(state.ledgerSnapshot().pendingGeneration() == before.pendingGeneration() - expected.amount(),
				"Twilight chest did not consume the existing exploration budget");
			this.twilightMode = "issued";
		}
		SurvivalMarketMod.LOGGER.info("Real client Twilight chest passed: mode={}, coins={}",
			this.twilightMode, expected.amount());
	}

	private static long countCoins(RandomizableContainer container) {
		long count = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.is(ModItems.COIN)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static boolean hasOriginalLoot(RandomizableContainer container) {
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (!stack.isEmpty() && !stack.is(ModItems.COIN)) {
				return true;
			}
		}
		return false;
	}

	private void click(int slotIndex) {
		ContainerScreen screen = marketScreen();
		Slot slot = screen.getMenu().getSlot(slotIndex);
		int left = (screen.width - IMAGE_WIDTH) / 2;
		int top = (screen.height - IMAGE_HEIGHT) / 2;
		double x = left + slot.x + 9;
		double y = top + slot.y + 9;
		MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
		boolean handled = screen.mouseClicked(event, false);
		screen.mouseReleased(event);
		require(handled, "ContainerScreen did not handle mouse click at slot " + slotIndex);
		SurvivalMarketMod.LOGGER.info("Real client Screen mouse click: slot={}, x={}, y={}", slotIndex, x, y);
	}

	private ContainerScreen marketScreen() {
		if (this.minecraft.gui.screen() instanceof ContainerScreen screen && screen.getMenu().getRowCount() == 6) {
			return screen;
		}
		throw new IllegalStateException("Market ContainerScreen closed or changed unexpectedly");
	}

	private void capture(String name, Phase next) {
		this.screenshotName = name;
		this.screenshotFile = new File(new File(this.minecraft.gameDirectory, "screenshots"), name);
		this.screenshotRequestTick = this.ticks;
		this.afterCapture = next;
		Screenshot.grab(this.minecraft.gameDirectory, name, this.minecraft.gameRenderer.mainRenderTarget(), 1,
			component -> SurvivalMarketMod.LOGGER.info("Client screenshot callback: {}", component.getString()));
		changePhase(Phase.CAPTURE);
	}

	private void waitForScreenshot() {
		if (this.ticks - this.screenshotRequestTick >= 5
			&& this.screenshotFile.isFile() && this.screenshotFile.length() > 0) {
			this.screenshots.add(this.screenshotName);
			changePhase(this.afterCapture);
			return;
		}
		if (this.ticks - this.screenshotRequestTick > SCREENSHOT_TIMEOUT_TICKS) {
			throw new IllegalStateException("Screenshot did not reach disk: " + this.screenshotFile);
		}
	}

	private void pass() throws IOException {
		require(this.screenshots.size() >= 3, "Not enough real client screenshots were saved");
		String mode = this.initialJournal == 6 ? "reload" : "first";
		require(this.finalSnapshot != null, "Final server snapshot is missing");
		require(this.twilightMode != null, "Twilight loot verification did not run");
		String result = "status=PASS\nmode=" + mode + "\ntwilightMode=" + this.twilightMode
			+ "\ninitialJournal=" + this.initialJournal
			+ "\nfinalJournal=" + this.finalSnapshot.journal() + "\nstock=" + this.finalSnapshot.stock()
			+ "\nprincipal=" + this.finalSnapshot.principal() + "\nplayerCoins=" + this.finalSnapshot.coins()
			+ "\nplayerTea=" + this.finalSnapshot.tea() + "\nledgerInitial=" + this.finalSnapshot.ledgerInitial()
			+ "\nledgerGenerated=" + this.finalSnapshot.ledgerGenerated() + "\nledgerDestroyed=" + this.finalSnapshot.ledgerDestroyed()
			+ "\nrestocks=" + this.finalSnapshot.restocks() + "\nscreenshots=" + String.join(",", this.screenshots)
			+ "\ninput=ContainerScreen.mouseClicked plus mouseReleased\n";
		Files.writeString(resultFile().toPath(), result, StandardCharsets.UTF_8);
		SurvivalMarketMod.LOGGER.info("CLIENT_PROBE_PASS mode={}, stock={}, principal={}, journal={}, screenshots={}",
			mode, this.finalSnapshot.stock(), this.finalSnapshot.principal(), this.finalSnapshot.journal(), this.screenshots);
		this.finished = true;
		this.minecraft.stop();
	}

	private void fail(Throwable throwable) {
		if (this.finished) {
			return;
		}
		this.finished = true;
		try {
			String result = "status=FAIL\nphase=" + this.phase + "\nerror="
				+ String.valueOf(throwable).replace('\n', ' ').replace('\r', ' ') + "\n";
			Files.writeString(resultFile().toPath(), result, StandardCharsets.UTF_8);
		} catch (IOException writeFailure) {
			throwable.addSuppressed(writeFailure);
		}
		SurvivalMarketMod.LOGGER.error("CLIENT_PROBE_FAIL", throwable);
		this.minecraft.stop();
	}

	private File resultFile() {
		return new File(this.minecraft.gameDirectory, "client-result.txt");
	}

	private String prefix() {
		return this.initialJournal == 6 ? "reload-" : "first-";
	}

	private void changePhase(Phase next) {
		SurvivalMarketMod.LOGGER.info("Client probe phase: {} -> {}", this.phase, next);
		this.phase = next;
		this.phaseTicks = 0;
		if (next == Phase.WAIT_PRODUCTS || next == Phase.WAIT_DETAIL || next == Phase.WAIT_BUY
			|| next == Phase.WAIT_SELL || next == Phase.VERIFY_RELOAD) {
			this.snapshot = null;
			this.queryStarted = false;
		}
	}

	private static Item teaItem() {
		ProductDefinition tea = MarketRuntime.catalog().catalog().find("ganyssurface_tea_leaves").orElseThrow();
		return BuiltInRegistries.ITEM.getOptional(tea.itemId()).orElseThrow();
	}

	private static long count(ServerPlayer player, Item item) {
		long count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private void assertFinalState(ServerSnapshot current) {
		require(current.stock() == 32, "Final tea stock is not 32");
		require(current.principal() == 130, "Final pasture principal is not 130");
		require(current.coins() == 63, "Final player coin balance is not 63");
		require(current.tea() == 0, "Purchased tea was not sold back");
		require(current.ledgerInitial() == 928 && current.ledgerGenerated() == initialGenerated
			&& current.ledgerDestroyed() == 0, "Fixed world coin ledger changed during client trade");
		require(current.restocks() == 618, "Expected 618 persisted restock schedules, got " + current.restocks());
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private enum Phase {
		WAIT_WORLD,
		OPEN_SCREEN,
		OPEN_SETTLE,
		CAPTURE,
		CLICK_CATEGORY,
		WAIT_PRODUCTS,
		CLICK_PRODUCT,
		WAIT_DETAIL,
		DECIDE,
		WAIT_BUY,
		CLICK_SELL,
		WAIT_SELL,
		VERIFY_RELOAD,
		FINISH
	}

	private record ServerSnapshot(
		int journal,
		long stock,
		long principal,
		long coins,
		long tea,
		long ledgerInitial,
		long ledgerGenerated,
		long ledgerDestroyed,
		int restocks,
		String lastTrade
	) {
	}
}
