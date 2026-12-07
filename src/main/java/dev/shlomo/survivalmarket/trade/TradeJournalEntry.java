package dev.shlomo.survivalmarket.trade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.shlomo.survivalmarket.stall.StallPrincipal;
import dev.shlomo.survivalmarket.stall.StallType;
import java.util.Objects;
import java.util.UUID;

public record TradeJournalEntry(
	UUID transactionId,
	UUID playerId,
	StallType stallType,
	String productId,
	TradeDirection direction,
	int amount,
	long totalPrice,
	long stockBefore,
	long stockAfter,
	long principalBefore,
	long principalAfter,
	long revision,
	long gameTime
) {
	private static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);
	private static final Codec<TradeDirection> DIRECTION_CODEC = Codec.STRING.xmap(
		TradeDirection::valueOf,
		TradeDirection::name
	);
	public static final Codec<TradeJournalEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		UUID_CODEC.fieldOf("transactionId").forGetter(TradeJournalEntry::transactionId),
		UUID_CODEC.fieldOf("playerId").forGetter(TradeJournalEntry::playerId),
		StallPrincipal.TYPE_CODEC.fieldOf("stallType").forGetter(TradeJournalEntry::stallType),
		Codec.STRING.fieldOf("productId").forGetter(TradeJournalEntry::productId),
		DIRECTION_CODEC.fieldOf("direction").forGetter(TradeJournalEntry::direction),
		Codec.INT.fieldOf("amount").forGetter(TradeJournalEntry::amount),
		Codec.LONG.fieldOf("totalPrice").forGetter(TradeJournalEntry::totalPrice),
		Codec.LONG.fieldOf("stockBefore").forGetter(TradeJournalEntry::stockBefore),
		Codec.LONG.fieldOf("stockAfter").forGetter(TradeJournalEntry::stockAfter),
		Codec.LONG.fieldOf("principalBefore").forGetter(TradeJournalEntry::principalBefore),
		Codec.LONG.fieldOf("principalAfter").forGetter(TradeJournalEntry::principalAfter),
		Codec.LONG.fieldOf("revision").forGetter(TradeJournalEntry::revision),
		Codec.LONG.fieldOf("gameTime").forGetter(TradeJournalEntry::gameTime)
	).apply(instance, TradeJournalEntry::new));

	public TradeJournalEntry {
		Objects.requireNonNull(transactionId, "transactionId");
		Objects.requireNonNull(playerId, "playerId");
		Objects.requireNonNull(stallType, "stallType");
		Objects.requireNonNull(direction, "direction");
		if (productId == null || productId.isBlank() || amount <= 0 || totalPrice < 0
			|| stockBefore < 0 || stockAfter < 0 || principalBefore < 0 || principalAfter < 0 || revision <= 0) {
			throw new IllegalArgumentException("Invalid trade journal entry");
		}
	}
}
