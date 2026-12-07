package dev.shlomo.survivalmarket.stall;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;

public record StallPrincipal(StallType type, long amount) {
	public static final Codec<StallType> TYPE_CODEC = Codec.STRING.xmap(StallType::valueOf, StallType::name);
	public static final Codec<StallPrincipal> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		TYPE_CODEC.fieldOf("type").forGetter(StallPrincipal::type),
		Codec.LONG.fieldOf("amount").forGetter(StallPrincipal::amount)
	).apply(instance, StallPrincipal::new));

	public StallPrincipal {
		Objects.requireNonNull(type, "type");
		if (amount < 0) {
			throw new IllegalArgumentException("Stall principal must not be negative");
		}
	}
}
