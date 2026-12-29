package com.smartwallet.service.statement;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

public record StatementPdfData(
        String userName,
        String email,
        String phone,
        String invoiceNumber,
        YearMonth month,
        BigDecimal income,
        BigDecimal expenses,
        BigDecimal savingsContribution,
        BigDecimal closingBalance,
        List<StatementCategory> categoryExpenses,
        List<StatementItem> items) {}
