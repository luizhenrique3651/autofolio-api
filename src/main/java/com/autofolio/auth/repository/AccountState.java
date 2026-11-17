package com.autofolio.auth.repository;

import java.time.OffsetDateTime;

/**
 * Projeção do que o validador do JWT precisa da conta: se está ativa e quando a senha mudou pela
 * última vez ({@code null} se nunca mudou).
 */
public record AccountState(boolean active, OffsetDateTime passwordChangedAt) {
}
