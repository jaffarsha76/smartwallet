package com.smartwallet.service.statement;

import java.math.BigDecimal;

public record StatementCategory(String category, BigDecimal amount, BigDecimal percentage) {}
