package com.smartwallet.service.statement;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatementService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final JdbcTemplate jdbcTemplate;
    private final StatementPdfGenerator pdfGenerator;

    public StatementService(JdbcTemplate jdbcTemplate, StatementPdfGenerator pdfGenerator) {
        this.jdbcTemplate = jdbcTemplate;
        this.pdfGenerator = pdfGenerator;
    }

    public MonthlySummary calculateMonthlySummary(long userId, int year, int month) {
        return calculateMonthlySummary(userId, YearMonth.of(year, month));
    }

    public MonthlySummary calculateMonthlySummary(long userId, YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate endExclusive = month.plusMonths(1).atDay(1);
        List<StatementItem> transactions = findMonthlyItems(userId, start, endExclusive);

        BigDecimal income = totalForType(transactions, "INCOME");
        BigDecimal expenses = totalForType(transactions, "EXPENSE");
        BigDecimal savings = totalForType(transactions, "SAVINGS_CONTRIBUTION")
                .subtract(totalForType(transactions, "SAVINGS_WITHDRAWAL"));
        BigDecimal closingBalance = sum(
                "SELECT COALESCE(SUM(amount), 0) FROM incomes WHERE user_id = ? AND income_date < ?",
                userId, endExclusive).subtract(sum(
                "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE user_id = ? AND expense_date < ?",
                userId, endExclusive));

        Map<String, BigDecimal> categoryTotals = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (StatementItem transaction : transactions) {
            if ("EXPENSE".equals(transaction.type())) {
                categoryTotals.merge(transaction.category(), transaction.amount(), BigDecimal::add);
            }
        }
        List<StatementCategory> categories = categoryTotals.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER)))
                .map(entry -> new StatementCategory(
                        entry.getKey(),
                        entry.getValue(),
                        expenses.signum() == 0
                                ? ZERO.setScale(2)
                                : entry.getValue().multiply(BigDecimal.valueOf(100))
                                        .divide(expenses, 2, RoundingMode.HALF_UP)))
                .toList();

        return new MonthlySummary(
                month.toString(), income, expenses, savings, closingBalance, categories, transactions);
    }

    @Transactional(readOnly = true)
    public byte[] generateReportPdf(long userId, YearMonth month) {
        MonthlySummary summary = calculateMonthlySummary(userId, month);
        return pdfGenerator.generate(pdfDataFor(userId, summary));
    }

    private StatementPdfData pdfDataFor(long userId, MonthlySummary summary) {
        Account account = findAccount(userId);
        return new StatementPdfData(
                account.name().isBlank() ? displayName(account.email()) : account.name(),
                account.email(),
                account.phone(),
                invoiceNumber(userId, YearMonth.parse(summary.month())),
                YearMonth.parse(summary.month()),
                summary.income(),
                summary.expenses(),
                summary.savingsContribution(),
                summary.closingBalance(),
                summary.categoryExpenses(),
                summary.transactions());
    }

    private List<StatementItem> findMonthlyItems(long userId, LocalDate start, LocalDate endExclusive) {
        return jdbcTemplate.query(
                """
                SELECT transaction_id, transaction_date, item_type, category, description,
                       payment_mode, amount
                FROM (
                    SELECT i.id AS transaction_id, i.income_date AS transaction_date,
                           'INCOME' AS item_type, i.source AS category,
                           COALESCE(NULLIF(i.description, ''), i.source) AS description,
                           '-' AS payment_mode, i.amount
                    FROM incomes i
                    WHERE i.user_id = ? AND i.income_date >= ? AND i.income_date < ?
                    UNION ALL
                    SELECT e.id AS transaction_id, e.expense_date AS transaction_date,
                           'EXPENSE' AS item_type, c.name AS category, e.title AS description,
                           e.payment_method AS payment_mode, e.amount
                    FROM expenses e
                    JOIN categories c ON c.id = e.category_id
                    WHERE e.user_id = ? AND e.expense_date >= ? AND e.expense_date < ?
                    UNION ALL
                    SELECT s.id AS transaction_id, s.transaction_date,
                           CASE s.transaction_type
                               WHEN 'CONTRIBUTION' THEN 'SAVINGS_CONTRIBUTION'
                               ELSE 'SAVINGS_WITHDRAWAL'
                           END AS item_type,
                           g.name AS category,
                           COALESCE(NULLIF(s.note, ''), s.transaction_type) AS description,
                           'Savings goal' AS payment_mode,
                           s.amount
                    FROM savings_transactions s
                    JOIN savings_goals g ON g.id = s.savings_goal_id AND g.user_id = s.user_id
                    WHERE s.user_id = ? AND s.transaction_date >= ? AND s.transaction_date < ?
                ) activity
                ORDER BY transaction_date,
                         CASE item_type
                             WHEN 'INCOME' THEN 0
                             WHEN 'EXPENSE' THEN 1
                             WHEN 'SAVINGS_CONTRIBUTION' THEN 2
                             ELSE 3
                         END,
                         transaction_id
                """,
                (result, rowNumber) -> new StatementItem(
                        result.getLong("transaction_id"),
                        result.getObject("transaction_date", LocalDate.class),
                        result.getString("item_type"),
                        result.getString("category"),
                        result.getString("description"),
                        result.getString("payment_mode"),
                        result.getBigDecimal("amount")),
                userId, start, endExclusive,
                userId, start, endExclusive,
                userId, start, endExclusive);
    }

    private Account findAccount(long userId) {
        List<Account> accounts = jdbcTemplate.query(
                "SELECT name, email, phone FROM users WHERE id = ?",
                (result, rowNumber) -> new Account(
                        result.getString("name"), result.getString("email"), result.getString("phone")),
                userId);
        if (accounts.isEmpty()) {
            throw new IllegalStateException("Authenticated account is missing from the database");
        }
        return accounts.get(0);
    }

    private BigDecimal totalForType(List<StatementItem> transactions, String type) {
        return transactions.stream()
                .filter(transaction -> type.equals(transaction.type()))
                .map(StatementItem::amount)
                .reduce(ZERO, BigDecimal::add);
    }

    private BigDecimal sum(String sql, Object... parameters) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, parameters);
        return value == null ? ZERO : value;
    }

    private static String displayName(String email) {
        String localPart = email.substring(0, email.indexOf('@')).replaceAll("[._-]+", " ").trim();
        if (localPart.isEmpty()) {
            return "Account holder";
        }
        StringBuilder name = new StringBuilder();
        for (String part : localPart.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return name.toString();
    }

    private static String invoiceNumber(long userId, YearMonth month) {
        return String.format(Locale.ROOT, "SW-%04d%02d-%d",
                month.getYear(), month.getMonthValue(), userId);
    }

    public record MonthlySummary(
            String month,
            BigDecimal income,
            BigDecimal expenses,
            BigDecimal savingsContribution,
            BigDecimal closingBalance,
            List<StatementCategory> categoryExpenses,
            List<StatementItem> transactions) {}

    private record Account(String name, String email, String phone) {}
}
