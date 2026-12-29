package com.smartwallet.service.statement;

import java.math.BigDecimal;
import java.time.LocalDate;

public record StatementItem(
        long sourceTransactionId,
        LocalDate date,
        String type,
        String category,
        String description,
        String paymentMode,
        BigDecimal amount) {}
