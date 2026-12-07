package dev.shlomo.survivalmarket.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;
import net.minecraft.core.BlockPos;

/** A completed, uniquely identified generation operation. */
public record GenerationState(String generationId, GenerationKind kind, long amount, BlockPos position) {
	public static final Codec<GenerationKind> KIND_CODEC = Codec.STRING.xmap(GenerationKind::valueOf, GenerationKind::name);
	public static final Codec<GenerationState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("generationId").forGetter(GenerationState::generationId),
		KIND_CODEC.fieldOf("kind").forGetter(GenerationState::kind),
		Codec.LONG.fieldOf("amount").forGetter(GenerationState::amount),
		BlockPos.CODEC.fieldOf("position").forGetter(GenerationState::position)
	).apply(instance, GenerationState::new));

	public GenerationState {
		if (generationId == null || generationId.isBlank()) {
			throw new IllegalArgumentException("generationId must not be blank");
		}
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(position, "position");
		if (amount < 0) {
			throw new IllegalArgumentException("Generation amount must not be negative");
		}
	}
}
