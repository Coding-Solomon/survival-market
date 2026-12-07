package dev.shlomo.survivalmarket.stall;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable snapshot. Product IDs, never GUI slots, are the inventory keys. */
public record StallState(
	String stallId,
	StallType type,
	long principal,
	long revision,
	Map<String, Long> inventory
) {
	public static final Codec<StallState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("stallId").forGetter(StallState::stallId),
		StallPrincipal.TYPE_CODEC.fieldOf("type").forGetter(StallState::type),
		Codec.LONG.fieldOf("principal").forGetter(StallState::principal),
		Codec.LONG.fieldOf("revision").forGetter(StallState::revision),
		Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("inventory", Map.of())
			.forGetter(StallState::inventory)
	).apply(instance, StallState::new));

	public StallState(
		String stallId,
		StallType type,
		long principal,
		long revision,
		Map<String, Long> inventory
	) {
		if (stallId == null || stallId.isBlank()) {
			throw new IllegalArgumentException("stallId must not be blank");
		}
		this.stallId = stallId;
		this.type = Objects.requireNonNull(type, "type");
		if (principal < 0) {
			throw new IllegalArgumentException("Stall principal must not be negative");
		}
		this.principal = principal;
		if (revision < 0) {
			throw new IllegalArgumentException("Stall revision must not be negative");
		}
		this.revision = revision;
		Objects.requireNonNull(inventory, "inventory");
		Map<String, Long> copy = new HashMap<>();
		for (Map.Entry<String, Long> entry : inventory.entrySet()) {
			validateProduct(entry.getKey());
			if (entry.getValue() == null || entry.getValue() < 0) {
				throw new IllegalArgumentException("Inventory amount must not be negative");
			}
			if (entry.getValue() > 0) {
				copy.put(entry.getKey(), entry.getValue());
			}
		}
		this.inventory = Map.copyOf(copy);
	}

	public static StallState initialize(String stallId, StallType type, long principal) {
		return new StallState(stallId, type, principal, 0, Map.of());
	}

	public long stock(String productId) {
		return this.inventory.getOrDefault(productId, 0L);
	}

	public StallState withStock(String productId, long amount) {
		validateProduct(productId);
		if (amount < 0) {
			throw new IllegalArgumentException("Inventory amount must not be negative");
		}
		Map<String, Long> updated = new HashMap<>(this.inventory);
		if (amount == 0) {
			updated.remove(productId);
		} else {
			updated.put(productId, amount);
		}
		return new StallState(
			this.stallId,
			this.type,
			this.principal,
			Math.addExact(this.revision, 1),
			updated
		);
	}

	public StallState withTrade(String productId, long newStock, long newPrincipal) {
		if (newStock < 0 || newPrincipal < 0) {
			throw new IllegalArgumentException("Trade result must not be negative");
		}
		Map<String, Long> updated = new HashMap<>(this.inventory);
		if (newStock == 0) {
			updated.remove(productId);
		} else {
			updated.put(productId, newStock);
		}
		return new StallState(
			this.stallId,
			this.type,
			newPrincipal,
			Math.addExact(this.revision, 1),
			updated
		);
	}

	private static void validateProduct(String productId) {
		if (productId == null || productId.isBlank()) {
			throw new IllegalArgumentException("productId must not be blank");
		}
	}
}
