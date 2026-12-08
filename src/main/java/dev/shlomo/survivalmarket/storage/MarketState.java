package dev.shlomo.survivalmarket.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.shlomo.survivalmarket.coin.CoinLedgerService;
import dev.shlomo.survivalmarket.coin.CoinLedgerSnapshot;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.stall.RevisionConflictException;
import dev.shlomo.survivalmarket.stall.StallPrincipal;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.restock.RestockState;
import dev.shlomo.survivalmarket.trade.TradeJournalEntry;
import dev.shlomo.survivalmarket.worldgen.GenerationKind;
import dev.shlomo.survivalmarket.worldgen.GenerationState;
import dev.shlomo.survivalmarket.worldgen.MarketLayout;
import dev.shlomo.survivalmarket.worldgen.WorldBudgetService;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.saveddata.SavedData;

/** The single persistent source of truth for budget, principal and stall inventory. */
public final class MarketState extends SavedData {
	public static final int CURRENT_SCHEMA_VERSION = 4;
	public static final Codec<MarketState> CODEC = Data.CODEC.xmap(Data::toState, MarketState::toData);

	private WorldBudgetPlan budget;
	private CoinLedgerService ledger;
	private final Map<String, GenerationState> generations = new HashMap<>();
	private final EnumMap<StallType, StallState> stalls = new EnumMap<>(StallType.class);
	private final List<TradeJournalEntry> tradeLog = new ArrayList<>();
	private final Map<String, RestockState> restocks = new HashMap<>();

	public MarketState() {
	}

	private MarketState(
		WorldBudgetPlan budget,
		CoinLedgerSnapshot snapshot,
		List<GenerationState> savedGenerations,
		List<StallPrincipal> legacyPrincipals,
		List<StallState> savedStalls,
		List<TradeJournalEntry> savedTradeLog,
		List<RestockState> savedRestocks
	) {
		this.budget = Objects.requireNonNull(budget, "budget");
		Map<String, Long> operations = new HashMap<>();
		for (GenerationState generation : savedGenerations) {
			if (this.generations.putIfAbsent(generation.generationId(), generation) != null) {
				throw new IllegalArgumentException("Duplicate generation ID: " + generation.generationId());
			}
			if (generation.amount() > 0) {
				operations.put(generation.generationId(), generation.amount());
			}
		}
		for (StallPrincipal principal : legacyPrincipals) {
			if (principal.amount() <= 0) {
				throw new IllegalArgumentException("Invalid legacy stall principal: " + principal.type());
			}
			StallState state = StallState.initialize(
				MarketLayout.stall(principal.type()).id(),
				principal.type(),
				principal.amount()
			);
			if (this.stalls.putIfAbsent(principal.type(), state) != null) {
				throw new IllegalArgumentException("Duplicate legacy stall principal: " + principal.type());
			}
		}
		for (StallState stall : savedStalls) {
			StallState expected = StallState.initialize(
				MarketLayout.stall(stall.type()).id(),
				stall.type(),
				stall.principal()
			);
			if (!expected.stallId().equals(stall.stallId()) || this.stalls.putIfAbsent(stall.type(), stall) != null) {
				throw new IllegalArgumentException("Invalid or duplicate saved stall: " + stall.type());
			}
		}
		for (GenerationState generation : this.generations.values()) {
			if (generation.kind() != GenerationKind.STALL_PRINCIPAL) {
				continue;
			}
			StallType type = stallTypeForGeneration(generation.generationId());
			if (type == null) {
				throw new IllegalArgumentException("Unknown stall principal generation: " + generation.generationId());
			}
			this.stalls.computeIfAbsent(type, key -> StallState.initialize(
				MarketLayout.stall(key).id(),
				key,
				generation.amount()
			));
		}
		for (StallState stall : this.stalls.values()) {
			GenerationState generation = this.generations.get(MarketLayout.principalId(stall.type()));
			if (generation == null || generation.kind() != GenerationKind.STALL_PRINCIPAL) {
				throw new IllegalArgumentException("Stall is missing its one-time principal grant: " + stall.type());
			}
		}
		Set<UUID> transactionIds = new HashSet<>();
		for (TradeJournalEntry entry : savedTradeLog) {
			if (!transactionIds.add(entry.transactionId())) {
				throw new IllegalArgumentException("Duplicate trade transaction ID: " + entry.transactionId());
			}
			this.tradeLog.add(entry);
		}
		for (RestockState restock : savedRestocks) {
			StallState stall = this.stalls.get(restock.stallType());
			if (stall == null || this.restocks.putIfAbsent(restock.productId(), restock) != null) {
				throw new IllegalArgumentException("Invalid or duplicate restock state: " + restock.productId());
			}
		}
		this.ledger = CoinLedgerService.restore(Objects.requireNonNull(snapshot, "snapshot"), operations);
		WorldBudgetService.validate(this.budget, this.ledger.snapshot());
	}

	private static StallType stallTypeForGeneration(String generationId) {
		for (StallType type : StallType.values()) {
			if (MarketLayout.principalId(type).equals(generationId)) {
				return type;
			}
		}
		return null;
	}

	public synchronized boolean initializeIfAbsent(WorldBudgetPlan plan) {
		Objects.requireNonNull(plan, "plan");
		if (this.budget != null) {
			return false;
		}
		CoinLedgerService newLedger = new CoinLedgerService();
		newLedger.initializeWorld(plan);
		this.budget = plan;
		this.ledger = newLedger;
		setDirty();
		return true;
	}

	public synchronized boolean isInitialized() {
		return this.budget != null;
	}

	public synchronized WorldBudgetPlan budget() {
		return requireBudget();
	}

	public synchronized CoinLedgerSnapshot ledgerSnapshot() {
		return requireLedger().snapshot();
	}

	public synchronized Optional<GenerationState> generation(String generationId) {
		return Optional.ofNullable(this.generations.get(generationId));
	}

	public synchronized Map<String, GenerationState> generations() {
		return Map.copyOf(this.generations);
	}

	public synchronized Map<StallType, Long> stallPrincipals() {
		EnumMap<StallType, Long> result = new EnumMap<>(StallType.class);
		this.stalls.forEach((type, state) -> result.put(type, state.principal()));
		return Map.copyOf(result);
	}

	public synchronized Optional<StallState> stall(StallType type) {
		return Optional.ofNullable(this.stalls.get(type));
	}

	public synchronized Map<StallType, StallState> stalls() {
		return Map.copyOf(this.stalls);
	}

	public synchronized boolean completeGeneration(String generationId, GenerationKind kind, long amount, BlockPos position) {
		requireLedger();
		if (this.generations.containsKey(generationId)) {
			return false;
		}
		GenerationState state = new GenerationState(generationId, kind, amount, position);
		if (amount > 0) {
			requireLedger().markGenerated(generationId, amount);
		}
		this.generations.put(generationId, state);
		setDirty();
		return true;
	}

	public synchronized boolean reverseLegacyGeneration(String generationId) {
		GenerationState generation = this.generations.get(generationId);
		if (generation == null || generation.kind() != GenerationKind.STARTUP_CHEST
			&& generation.kind() != GenerationKind.BURIED_CHEST) {
			return false;
		}
		if (generation.amount() > 0) {
			requireLedger().unmarkGenerated(generationId, generation.amount());
		}
		this.generations.remove(generationId);
		setDirty();
		return true;
	}

	public synchronized boolean completeStallPrincipal(
		String generationId,
		StallType type,
		long amount,
		BlockPos position
	) {
		return completeStallPrincipal(generationId, type, amount, position, Map.of());
	}

	public synchronized boolean completeStallPrincipal(
		String generationId,
		StallType type,
		long amount,
		BlockPos position,
		Map<String, Long> initialStock
	) {
		requireLedger();
		Objects.requireNonNull(initialStock, "initialStock");
		Objects.requireNonNull(type, "type");
		if (amount < 0) {
			throw new IllegalArgumentException("Stall principal must not be negative");
		}
		if (!MarketLayout.principalId(type).equals(generationId)
			|| this.generations.containsKey(generationId) || this.stalls.containsKey(type)) {
			return false;
		}
		if (amount > 0) {
			requireLedger().markGenerated(generationId, amount);
		}
		this.generations.put(generationId, new GenerationState(
			generationId,
			GenerationKind.STALL_PRINCIPAL,
			amount,
			position
		));
		this.stalls.put(type, new StallState(
			MarketLayout.stall(type).id(), type, amount, 0, initialStock
		));
		setDirty();
		return true;
	}

	public synchronized StallState setStallStock(
		StallType type,
		long expectedRevision,
		String productId,
		long amount
	) {
		StallState current = this.stall(type)
			.orElseThrow(() -> new IllegalStateException("Stall has not been initialized: " + type));
		if (current.revision() != expectedRevision) {
			throw new RevisionConflictException(type, expectedRevision, current.revision());
		}
		if (current.stock(productId) == amount) {
			return current;
		}
		StallState updated = current.withStock(productId, amount);
		this.stalls.put(type, updated);
		setDirty();
		return updated;
	}

	public synchronized List<TradeJournalEntry> tradeLog() {
		return List.copyOf(this.tradeLog);
	}

	public synchronized Map<String, RestockState> restocks() {
		return Map.copyOf(this.restocks);
	}

	public synchronized Optional<RestockState> restock(String productId) {
		return Optional.ofNullable(this.restocks.get(productId));
	}

	public synchronized RestockState scheduleRestock(RestockState schedule) {
		Objects.requireNonNull(schedule, "schedule");
		this.stall(schedule.stallType())
			.orElseThrow(() -> new IllegalStateException("Stall has not been initialized: " + schedule.stallType()));
		if (schedule.lastRestockGameTime() != -1) {
			throw new IllegalArgumentException("Invalid initial restock schedule");
		}
		RestockState existing = this.restocks.putIfAbsent(schedule.productId(), schedule);
		if (existing != null) {
			return existing;
		}
		setDirty();
		return schedule;
	}

	public synchronized RestockState shortenRestockSchedule(
		RestockState updatedSchedule,
		long expectedPreviousNextGameTime
	) {
		Objects.requireNonNull(updatedSchedule, "updatedSchedule");
		RestockState current = this.restocks.get(updatedSchedule.productId());
		if (current == null || current.stallType() != updatedSchedule.stallType()
			|| current.nextRestockGameTime() != expectedPreviousNextGameTime
			|| updatedSchedule.lastRestockGameTime() < 0
			|| updatedSchedule.nextRestockGameTime() <= updatedSchedule.lastRestockGameTime()
			|| updatedSchedule.nextRestockGameTime() >= expectedPreviousNextGameTime) {
			throw new RevisionConflictException(
				updatedSchedule.stallType(), expectedPreviousNextGameTime,
				current == null ? -1 : current.nextRestockGameTime()
			);
		}
		this.restocks.put(updatedSchedule.productId(), updatedSchedule);
		setDirty();
		return updatedSchedule;
	}

	public synchronized RestockState applyRestock(
		RestockState updatedSchedule,
		long expectedPreviousNextGameTime,
		long expectedStock,
		long newStock
	) {
		Objects.requireNonNull(updatedSchedule, "updatedSchedule");
		RestockState currentSchedule = this.restocks.get(updatedSchedule.productId());
		if (currentSchedule == null || currentSchedule.stallType() != updatedSchedule.stallType()
			|| currentSchedule.nextRestockGameTime() != expectedPreviousNextGameTime
			|| updatedSchedule.lastRestockGameTime() < 0
			|| updatedSchedule.nextRestockGameTime() <= expectedPreviousNextGameTime) {
			throw new RevisionConflictException(
				updatedSchedule.stallType(), expectedPreviousNextGameTime,
				currentSchedule == null ? -1 : currentSchedule.nextRestockGameTime()
			);
		}
		StallState current = this.stall(updatedSchedule.stallType())
			.orElseThrow(() -> new IllegalStateException("Stall has not been initialized"));
		if (current.stock(updatedSchedule.productId()) != expectedStock || newStock < expectedStock) {
			throw new RevisionConflictException(updatedSchedule.stallType(), expectedStock,
				current.stock(updatedSchedule.productId()));
		}
		StallState updated = newStock == expectedStock
			? current : current.withStock(updatedSchedule.productId(), newStock);
		this.stalls.put(updatedSchedule.stallType(), updated);
		this.restocks.put(updatedSchedule.productId(), updatedSchedule);
		setDirty();
		return updatedSchedule;
	}

	public synchronized StallState applyTrade(TradeJournalEntry entry) {
		Objects.requireNonNull(entry, "entry");
		if (this.tradeLog.stream().anyMatch(saved -> saved.transactionId().equals(entry.transactionId()))) {
			throw new IllegalArgumentException("Duplicate trade transaction ID: " + entry.transactionId());
		}
		StallState current = this.stall(entry.stallType())
			.orElseThrow(() -> new IllegalStateException("Stall has not been initialized: " + entry.stallType()));
		long expectedRevision;
		try {
			expectedRevision = Math.addExact(current.revision(), 1);
		} catch (ArithmeticException exception) {
			throw new IllegalStateException("Stall revision overflow", exception);
		}
		if (expectedRevision != entry.revision()
			|| current.stock(entry.productId()) != entry.stockBefore()
			|| current.principal() != entry.principalBefore()) {
			throw new RevisionConflictException(entry.stallType(), Math.subtractExact(entry.revision(), 1), current.revision());
		}
		StallState updated = current.withTrade(entry.productId(), entry.stockAfter(), entry.principalAfter());
		this.stalls.put(entry.stallType(), updated);
		this.tradeLog.add(entry);
		setDirty();
		return updated;
	}

	private WorldBudgetPlan requireBudget() {
		if (this.budget == null) {
			throw new IllegalStateException("Market state has not been initialized");
		}
		return this.budget;
	}

	private CoinLedgerService requireLedger() {
		if (this.ledger == null) {
			throw new IllegalStateException("Market state has not been initialized");
		}
		return this.ledger;
	}

	private synchronized Data toData() {
		return new Data(
			CURRENT_SCHEMA_VERSION,
			Optional.ofNullable(this.budget),
			this.ledger == null ? Optional.empty() : Optional.of(this.ledger.snapshot()),
			List.copyOf(this.generations.values()),
			List.of(),
			List.copyOf(this.stalls.values()),
			List.copyOf(this.tradeLog),
			List.copyOf(this.restocks.values())
		);
	}

	private record Data(
		int schemaVersion,
		Optional<WorldBudgetPlan> budget,
		Optional<CoinLedgerSnapshot> ledger,
		List<GenerationState> generations,
		List<StallPrincipal> legacyStallPrincipals,
		List<StallState> stalls,
		List<TradeJournalEntry> tradeLog,
		List<RestockState> restocks
	) {
		private static final Codec<Data> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("schemaVersion").forGetter(Data::schemaVersion),
			WorldBudgetPlan.CODEC.optionalFieldOf("budget").forGetter(Data::budget),
			CoinLedgerSnapshot.CODEC.optionalFieldOf("ledger").forGetter(Data::ledger),
			GenerationState.CODEC.listOf().optionalFieldOf("generations", List.of()).forGetter(Data::generations),
			StallPrincipal.CODEC.listOf().optionalFieldOf("stallPrincipals", List.of())
				.forGetter(Data::legacyStallPrincipals),
			StallState.CODEC.listOf().optionalFieldOf("stalls", List.of()).forGetter(Data::stalls),
			TradeJournalEntry.CODEC.listOf().optionalFieldOf("tradeLog", List.of()).forGetter(Data::tradeLog),
			RestockState.CODEC.listOf().optionalFieldOf("restocks", List.of()).forGetter(Data::restocks)
		).apply(instance, Data::new));

		private MarketState toState() {
			if (this.schemaVersion < 1 || this.schemaVersion > CURRENT_SCHEMA_VERSION) {
				throw new IllegalArgumentException("Unsupported market state schema: " + this.schemaVersion);
			}
			if (this.schemaVersion == 1 && (!this.stalls.isEmpty() || !this.tradeLog.isEmpty() || !this.restocks.isEmpty())
				|| this.schemaVersion == 2 && (!this.tradeLog.isEmpty() || !this.restocks.isEmpty())
				|| this.schemaVersion == 3 && !this.restocks.isEmpty()
				|| this.schemaVersion >= 2 && !this.legacyStallPrincipals.isEmpty()) {
				throw new IllegalArgumentException("Mixed or invalid market save schema");
			}
			if (this.budget.isEmpty() || this.ledger.isEmpty()) {
				if (this.budget.isPresent() || this.ledger.isPresent()
					|| !this.generations.isEmpty() || !this.legacyStallPrincipals.isEmpty()
					|| !this.stalls.isEmpty() || !this.tradeLog.isEmpty() || !this.restocks.isEmpty()) {
					throw new IllegalArgumentException("Incomplete market state");
				}
				return new MarketState();
			}
			return new MarketState(
				this.budget.get(),
				this.ledger.get(),
				this.generations,
				this.legacyStallPrincipals,
				this.stalls,
				this.tradeLog,
				this.restocks
			);
		}
	}
}
