package dev.shlomo.survivalmarket.trade;

import dev.shlomo.survivalmarket.coin.ChangeReason;
import dev.shlomo.survivalmarket.coin.CoinAuditService;
import dev.shlomo.survivalmarket.coin.CoinLedgerSnapshot;
import dev.shlomo.survivalmarket.coin.CoinService;
import dev.shlomo.survivalmarket.price.PriceService;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.stall.RevisionConflictException;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.world.Container;

/** One synchronized server-side transaction across items, coins, stock and principal. */
public final class TradeService {
	private final MarketState marketState;
	private final ProductDefinition product;
	private final CoinService coins;
	private final ItemService items;
	private final CoinAuditService audit;
	private final PriceService prices = new PriceService();

	public TradeService(
		MarketState marketState,
		ProductDefinition product,
		CoinService coins,
		ItemService items,
		CoinAuditService audit
	) {
		this.marketState = Objects.requireNonNull(marketState, "marketState");
		this.product = Objects.requireNonNull(product, "product");
		this.coins = Objects.requireNonNull(coins, "coins");
		this.items = Objects.requireNonNull(items, "items");
		this.audit = Objects.requireNonNull(audit, "audit");
	}

	public TradeQuote quote(Container playerInventory, TradeRequest request) {
		synchronized (this.marketState) {
			if (this.audit.safetyGuard().isTradingFrozen()) {
				return failure(request, 0, 0, 0, 0, TradeFailure.TRADING_FROZEN);
			}
			if (request == null || request.requestedAmount() <= 0
				|| request.requestedAmount() % this.product.tradeUnit() != 0) {
				return failure(request, 0, 0, 0, 0, TradeFailure.INVALID_AMOUNT);
			}
			if (!this.product.productId().equals(request.productId())
				|| this.product.stallType() != request.stallType()) {
				return failure(request, 0, 0, 0, 0, TradeFailure.PRODUCT_MISMATCH);
			}
			StallState stall = this.marketState.stall(request.stallType()).orElse(null);
			if (stall == null) {
				return failure(request, 0, 0, 0, 0, TradeFailure.STALL_NOT_INITIALIZED);
			}
			long stock = stall.stock(this.product.productId());
			if (stall.revision() != request.expectedRevision()) {
				return failure(request, stock, stall.principal(), 0, 0, TradeFailure.REVISION_CONFLICT);
			}
			if (request.direction() == TradeDirection.BUY_FROM_STALL
					&& (!this.product.allowPlayerBuy() || this.product.progressionMaterial())
				|| request.direction() == TradeDirection.SELL_TO_STALL
					&& (!this.product.allowPlayerSell() || this.product.cookedOrMeal())) {
				return failure(request, stock, stall.principal(), 0, 0, TradeFailure.DIRECTION_NOT_ALLOWED);
			}
			if (request.direction() == TradeDirection.BUY_FROM_STALL && stock < this.product.tradeUnit()) {
				return failure(request, stock, stall.principal(), 0, 0, TradeFailure.OUT_OF_STOCK);
			}
			if (request.direction() == TradeDirection.SELL_TO_STALL
				&& this.product.stopBuyingStock() - stock < this.product.tradeUnit()) {
				return failure(request, stock, stall.principal(), 0, 0, TradeFailure.STOCK_FULL);
			}

			boolean buy = request.direction() == TradeDirection.BUY_FROM_STALL;
			int unit = this.product.tradeUnit();
			int limit = buy
				? (int) Math.min(request.requestedAmount(), stock - stock % unit)
				: (int) Math.min(request.requestedAmount(),
					this.product.stopBuyingStock() - stock - (this.product.stopBuyingStock() - stock) % unit);
			TradeFailure resourceFailure = TradeFailure.NONE;
			if (!buy) {
				long itemCount = this.items.count(playerInventory);
				limit = (int) Math.min(limit, itemCount - itemCount % unit);
				if (limit == 0) {
					resourceFailure = TradeFailure.INSUFFICIENT_ITEMS;
				}
			}
			long coinBalance = buy ? this.coins.countInventory(playerInventory) : 0;
			int amount = 0;
			long total = 0;
			try {
				while (amount < limit) {
					long priceStock = buy ? stock - amount : stock + amount;
					OptionalInt price = buy
						? this.prices.buyPrice(this.product, priceStock)
						: this.prices.sellPrice(this.product, priceStock);
					if (price.isEmpty()) {
						break;
					}
					long unitTotal = Math.multiplyExact(
						price.getAsInt(), (long) (unit / this.product.priceUnit())
					);
					long nextTotal = Math.addExact(total, unitTotal);
					if (buy && nextTotal > coinBalance) {
						resourceFailure = TradeFailure.INSUFFICIENT_COINS;
						break;
					}
					if (buy && !this.items.canInsert(playerInventory, amount + (long) unit)) {
						resourceFailure = TradeFailure.INSUFFICIENT_ITEM_SPACE;
						break;
					}
					if (!buy && nextTotal > stall.principal()) {
						resourceFailure = TradeFailure.INSUFFICIENT_PRINCIPAL;
						break;
					}
					if (!buy && !this.coins.canInsert(playerInventory, nextTotal)) {
						resourceFailure = TradeFailure.INSUFFICIENT_COINS;
						break;
					}
					total = nextTotal;
					amount += unit;
				}
			} catch (ArithmeticException exception) {
				return failure(request, stock, stall.principal(), 0, 0, TradeFailure.PRICE_OVERFLOW);
			}
			if (amount == 0) {
				TradeFailure reason = resourceFailure == TradeFailure.NONE
					? TradeFailure.PRICE_UNAVAILABLE : resourceFailure;
				return failure(request, stock, stall.principal(), stock, stall.principal(), reason);
			}
			long stockAfter = buy ? stock - amount : stock + amount;
			long principalAfter;
			try {
				principalAfter = buy
					? Math.addExact(stall.principal(), total)
					: Math.subtractExact(stall.principal(), total);
			} catch (ArithmeticException exception) {
				return failure(request, stock, stall.principal(), 0, 0, TradeFailure.PRICE_OVERFLOW);
			}

			return new TradeQuote(
				request.requestedAmount(), amount, total, stock, stockAfter,
				stall.principal(), principalAfter, stall.revision(), TradeFailure.NONE
			);
		}
	}

	public TradeResult execute(Container playerInventory, UUID playerId, TradeRequest request, long gameTime) {
		synchronized (this.marketState) {
			TradeQuote quote = quote(playerInventory, request);
			if (!quote.executable()) {
				return TradeResult.failure(quote);
			}
			CoinLedgerSnapshot ledgerBefore = this.marketState.ledgerSnapshot();
			boolean buy = request.direction() == TradeDirection.BUY_FROM_STALL;
			if (buy) {
				if (!this.coins.withdraw(playerInventory, quote.totalPrice(), ChangeReason.PLAYER_PURCHASE).success()) {
					return TradeResult.failure(withFailure(quote, TradeFailure.INSUFFICIENT_COINS));
				}
				if (!this.items.deposit(playerInventory, quote.executableAmount()).success()) {
					requireRollback(this.coins.deposit(playerInventory, quote.totalPrice(), ChangeReason.TRANSACTION_ROLLBACK).success());
					return TradeResult.failure(withFailure(quote, TradeFailure.INSUFFICIENT_ITEM_SPACE));
				}
			} else {
				if (!this.items.withdraw(playerInventory, quote.executableAmount()).success()) {
					return TradeResult.failure(withFailure(quote, TradeFailure.INSUFFICIENT_ITEMS));
				}
				if (!this.coins.deposit(playerInventory, quote.totalPrice(), ChangeReason.PLAYER_SALE).success()) {
					requireRollback(this.items.deposit(playerInventory, quote.executableAmount()).success());
					return TradeResult.failure(withFailure(quote, TradeFailure.INSUFFICIENT_COINS));
				}
			}

			if (!this.audit.verifyTrade(ledgerBefore, this.marketState.ledgerSnapshot()).passed()) {
				rollback(playerInventory, buy, quote);
				return TradeResult.failure(withFailure(quote, TradeFailure.TRANSACTION_FAILED));
			}

			UUID transactionId = UUID.randomUUID();
			TradeJournalEntry entry = new TradeJournalEntry(
				transactionId,
				playerId,
				request.stallType(),
				request.productId(),
				request.direction(),
				quote.executableAmount(),
				quote.totalPrice(),
				quote.stockBefore(),
				quote.stockAfter(),
				quote.principalBefore(),
				quote.principalAfter(),
				Math.addExact(quote.expectedRevision(), 1),
				gameTime
			);
			try {
				this.marketState.applyTrade(entry);
			} catch (RevisionConflictException exception) {
				rollback(playerInventory, buy, quote);
				return TradeResult.failure(withFailure(quote, TradeFailure.REVISION_CONFLICT));
			} catch (RuntimeException exception) {
				rollback(playerInventory, buy, quote);
				return TradeResult.failure(withFailure(quote, TradeFailure.TRANSACTION_FAILED));
			}
			return new TradeResult(transactionId, quote);
		}
	}

	private void rollback(Container inventory, boolean buy, TradeQuote quote) {
		boolean itemsRolledBack;
		boolean coinsRolledBack;
		try {
			itemsRolledBack = buy
				? this.items.withdraw(inventory, quote.executableAmount()).success()
				: this.items.deposit(inventory, quote.executableAmount()).success();
		} catch (RuntimeException exception) {
			itemsRolledBack = false;
		}
		try {
			coinsRolledBack = buy
				? this.coins.deposit(inventory, quote.totalPrice(), ChangeReason.TRANSACTION_ROLLBACK).success()
				: this.coins.withdraw(inventory, quote.totalPrice(), ChangeReason.TRANSACTION_ROLLBACK).success();
		} catch (RuntimeException exception) {
			coinsRolledBack = false;
		}
		requireRollback(itemsRolledBack && coinsRolledBack);
	}

	private void requireRollback(boolean success) {
		if (!success) {
			this.audit.freezeTrading("trade.rollback_failed");
			throw new IllegalStateException("Trade rollback failed; trading has been frozen");
		}
	}

	private static TradeQuote withFailure(TradeQuote quote, TradeFailure failure) {
		return new TradeQuote(
			quote.requestedAmount(), quote.executableAmount(), quote.totalPrice(), quote.stockBefore(),
			quote.stockAfter(), quote.principalBefore(), quote.principalAfter(), quote.expectedRevision(), failure
		);
	}

	private static TradeQuote failure(
		TradeRequest request,
		long stock,
		long principal,
		long stockAfter,
		long principalAfter,
		TradeFailure failure
	) {
		return new TradeQuote(
			request == null ? 0 : Math.max(0, request.requestedAmount()), 0, 0, stock, stockAfter,
			principal, principalAfter, request == null ? 0 : request.expectedRevision(), failure
		);
	}
}
