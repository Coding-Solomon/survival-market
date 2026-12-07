package dev.shlomo.survivalmarket.worldgen;

public record GenerationResult(int completed, int skipped, int blocked) {
	public GenerationResult {
		if (completed < 0 || skipped < 0 || blocked < 0) {
			throw new IllegalArgumentException("Generation counters must not be negative");
		}
	}
}
