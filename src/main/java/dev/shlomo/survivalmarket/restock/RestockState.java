package dev.shlomo.survivalmarket.restock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.shlomo.survivalmarket.stall.StallPrincipal;
import dev.shlomo.survivalmarket.stall.StallType;
import java.util.Objects;

/** Persistent countdown for one product. Times are absolute overworld game ticks. */
public record RestockState(
	String productId,
	StallType stallType,
	long lastRestockGameTime,
	long nextRestockGameTime
) {
	public static final Codec<RestockState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("productId").forGetter(RestockState::productId),
		StallPrincipal.TYPE_CODEC.fieldOf("stallType").forGetter(RestockState::stallType),
		Codec.LONG.fieldOf("lastRestockGameTime").forGetter(RestockState::lastRestockGameTime),
		Codec.LONG.fieldOf("nextRestockGameTime").forGetter(RestockState::nextRestockGameTime)
	).apply(instance, RestockState::new));

	public RestockState {
		if (productId == null || productId.isBlank()) {
			throw new IllegalArgumentException("Restock product ID must not be blank");
		}
		Objects.requireNonNull(stallType, "stallType");
		if (lastRestockGameTime < -1 || nextRestockGameTime < 0) {
			throw new IllegalArgumentException("Invalid restock game time");
		}
	}

	public static RestockState schedule(String productId, StallType stallType, long nextGameTime) {
		return new RestockState(productId, stallType, -1, nextGameTime);
	}
}
