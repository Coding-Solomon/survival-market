package dev.shlomo.survivalmarket.coin;

import java.util.Objects;

public record AuditCheck(boolean passed, String messageKey) {
	public AuditCheck {
		Objects.requireNonNull(messageKey, "messageKey");
	}
}
