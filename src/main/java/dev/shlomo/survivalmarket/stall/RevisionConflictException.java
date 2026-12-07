package dev.shlomo.survivalmarket.stall;

public final class RevisionConflictException extends IllegalStateException {
	public RevisionConflictException(StallType type, long expected, long actual) {
		super("Stall " + type + " revision conflict: expected " + expected + ", actual " + actual);
	}
}
