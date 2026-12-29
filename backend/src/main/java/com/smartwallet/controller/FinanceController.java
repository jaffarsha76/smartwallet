package com.smartwallet.controller;

import com.smartwallet.service.statement.StatementService;
import com.smartwallet.service.statement.StatementCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class FinanceController {

    private final JdbcTemplate jdbcTemplate;
    private final StatementService statementService;

    public FinanceController(JdbcTemplate jdbcTemplate, StatementService statementService) {
        this.jdbcTemplate = jdbcTemplate;
        this.statementService = statementService;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return jdbcTemplate.query(
                "SELECT id, name FROM categories ORDER BY name",
                (result, rowNumber) -> new CategoryResponse(
                        result.getLong("id"), result.getString("name")));
    }

    @PutMapping("/daily-limit")
    public DailyLimitResponse setDailyLimit(
            @Valid @RequestBody DailyLimitRequest request,
            Authentication authentication) {
        long userId = userId(authentication);
        LocalDate today = LocalDate.now();
        jdbcTemplate.update(
                """
                INSERT INTO daily_limits (user_id, effective_date, amount) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE amount = ?
                """,
                userId,
                today,
                request.amount(),
                request.amount());
        return new DailyLimitResponse(today, request.amount());
    }

    @GetMapping("/reports")
    public ReportsResponse reports(
            @RequestParam(required = false) String month,
            Authentication authentication) {
        long userId = userId(authentication);
        YearMonth selectedMonth;
        try {
            selectedMonth = month == null || month.isBlank()
                    ? YearMonth.now()
                    : YearMonth.parse(month);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid month", exception);
        }

        List<MonthlyReportResponse> monthlyTotals = new ArrayList<>();
        for (YearMonth monthPeriod = selectedMonth.minusMonths(5);
                !monthPeriod.isAfter(selectedMonth);
                monthPeriod = monthPeriod.plusMonths(1)) {
            StatementService.MonthlySummary summary =
                    statementService.calculateMonthlySummary(userId, monthPeriod);
            monthlyTotals.add(new MonthlyReportResponse(
                    summary.month(),
                    summary.income(),
                    summary.expenses(),
                    summary.savingsContribution(),
                    summary.closingBalance()));
        }

        StatementService.MonthlySummary selectedSummary =
                statementService.calculateMonthlySummary(userId, selectedMonth);
        return new ReportsResponse(
                selectedSummary,
                monthlyTotals,
                selectedSummary.categoryExpenses());
    }

    @GetMapping("/reports/statement")
    public ResponseEntity<byte[]> statementPdf(
            @RequestParam int month,
            @RequestParam int year,
            Authentication authentication) {
        if (month < 1 || month > 12 || year < 1 || year > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid month and year");
        }
        YearMonth period = YearMonth.of(year, month);
        String filename = "SmartWallet_Statement_%04d-%02d.pdf".formatted(year, month);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(statementService.generateReportPdf(userId(authentication), period));
    }

    @PostMapping("/incomes")
    public TransactionResponse addIncome(
            @Valid @RequestBody IncomeRequest request,
            Authentication authentication) {
        long userId = userId(authentication);
        jdbcTemplate.update(
                "INSERT INTO incomes (user_id, source, amount, income_date, description) VALUES (?, ?, ?, ?, ?)",
                userId,
                request.source().trim(),
                request.amount(),
                request.date(),
                blankToNull(request.description()));
        return new TransactionResponse(
                "INCOME", request.source().trim(), request.amount(), request.date(), request.description());
    }

    @PostMapping("/expenses")
    public TransactionResponse addExpense(
            @Valid @RequestBody ExpenseRequest request,
            Authentication authentication) {
        Long categoryExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE id = ?", Long.class, request.categoryId());
        if (categoryExists == null || categoryExists == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid expense category");
        }

        jdbcTemplate.update(
                "INSERT INTO expenses (user_id, category_id, title, amount, expense_date, payment_method, notes) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                userId(authentication),
                request.categoryId(),
                request.title().trim(),
                request.amount(),
                request.date(),
                request.paymentMethod().trim(),
                blankToNull(request.notes()));
        return new TransactionResponse(
                "EXPENSE", request.title().trim(), request.amount(), request.date(), request.notes());
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(Authentication authentication) {
        long userId = userId(authentication);
        YearMonth month = YearMonth.now();
        LocalDate start = month.atDay(1);
        LocalDate end = month.plusMonths(1).atDay(1);
        LocalDate today = LocalDate.now();
        BigDecimal monthlyIncome = sum(
                "SELECT COALESCE(SUM(amount), 0) FROM incomes WHERE user_id = ? AND income_date >= ? AND income_date < ?",
                userId, start, end);
        BigDecimal monthlyExpenses = sum(
                "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE user_id = ? AND expense_date >= ? AND expense_date < ?",
                userId, start, end);
        BigDecimal todayExpenses = sum(
                "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE user_id = ? AND expense_date = ?",
                userId, today);
        DailyLimitResponse dailyLimit = findDailyLimit(userId, today);
        BigDecimal allIncome = sum(
                "SELECT COALESCE(SUM(amount), 0) FROM incomes WHERE user_id = ?", userId);
        BigDecimal allExpenses = sum(
                "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE user_id = ?", userId);
        BigDecimal balance = allIncome.subtract(allExpenses);

        List<CategoryExpenseResponse> categoryExpenses = categoryExpensesFor(userId, start, end);

        List<TransactionResponse> transactions = jdbcTemplate.query(
                """
                SELECT id, type, title, amount, transaction_date, detail
                FROM (
                    SELECT i.id, 'INCOME' AS type, i.source AS title, i.amount,
                           i.income_date AS transaction_date, i.description AS detail, i.created_at
                    FROM incomes i WHERE i.user_id = ?
                    UNION ALL
                    SELECT e.id, 'EXPENSE' AS type, e.title, e.amount,
                           e.expense_date AS transaction_date, c.name AS detail, e.created_at
                    FROM expenses e JOIN categories c ON c.id = e.category_id WHERE e.user_id = ?
                ) activity
                ORDER BY created_at DESC, id DESC
                LIMIT 10
                """,
                (result, rowNumber) -> new TransactionResponse(
                        result.getString("type"),
                        result.getString("title"),
                        result.getBigDecimal("amount"),
                        result.getObject("transaction_date", LocalDate.class),
                        result.getString("detail")),
                userId,
                userId);
        return new DashboardResponse(monthlyIncome, monthlyExpenses, balance,
                monthlyIncome.subtract(monthlyExpenses), categoryExpenses,
                dailyLimit, todayExpenses, transactions);
    }

    private List<CategoryExpenseResponse> categoryExpensesFor(
            long userId, LocalDate start, LocalDate end) {
        return jdbcTemplate.query(
                """
                SELECT c.name AS category, SUM(e.amount) AS amount
                FROM expenses e
                JOIN categories c ON c.id = e.category_id
                WHERE e.user_id = ? AND e.expense_date >= ? AND e.expense_date < ?
                GROUP BY c.id, c.name
                ORDER BY SUM(e.amount) DESC, c.name
                """,
                (result, rowNumber) -> new CategoryExpenseResponse(
                        result.getString("category"), result.getBigDecimal("amount")),
                userId,
                start,
                end);
    }

    private DailyLimitResponse findDailyLimit(long userId, LocalDate today) {
        List<DailyLimitResponse> limits = jdbcTemplate.query(
                """
                SELECT effective_date, amount
                FROM daily_limits
                WHERE user_id = ? AND effective_date <= ?
                ORDER BY effective_date DESC
                LIMIT 1
                """,
                (result, rowNumber) -> new DailyLimitResponse(
                        result.getObject("effective_date", LocalDate.class),
                        result.getBigDecimal("amount")),
                userId,
                today);
        return limits.isEmpty() ? new DailyLimitResponse(null, null) : limits.get(0);
    }

    private long userId(Authentication authentication) {
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?", Long.class, authentication.getName());
        if (id == null) {
            throw new IllegalStateException("Authenticated account is missing from the database");
        }
        return id;
    }

    private BigDecimal sum(String sql, Object... parameters) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, parameters);
        return value == null ? BigDecimal.ZERO : value;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record CategoryResponse(long id, String name) {}

    public record DailyLimitRequest(
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {}

    public record DailyLimitResponse(LocalDate effectiveDate, BigDecimal amount) {}

    public record MonthlyReportResponse(
            String month, BigDecimal income, BigDecimal expenses,
            BigDecimal savingsContribution, BigDecimal closingBalance) {}

    public record ReportsResponse(
            StatementService.MonthlySummary summary,
            List<MonthlyReportResponse> monthlyTotals,
            List<StatementCategory> categoryExpenses) {}

    public record IncomeRequest(
            @NotBlank @Size(max = 120) String source,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @NotNull LocalDate date,
            @Size(max = 1000) String description) {}

    public record ExpenseRequest(
            @NotNull Long categoryId,
            @NotBlank @Size(max = 160) String title,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @NotNull LocalDate date,
            @NotBlank @Size(max = 60) String paymentMethod,
            @Size(max = 2000) String notes) {}

    public record TransactionResponse(
            String type, String title, BigDecimal amount, LocalDate date, String detail) {}

    public record CategoryExpenseResponse(String category, BigDecimal amount) {}

    public record DashboardResponse(
            BigDecimal monthlyIncome,
            BigDecimal monthlyExpenses,
            BigDecimal balance,
            BigDecimal savedThisMonth,
            List<CategoryExpenseResponse> categoryExpenses,
            DailyLimitResponse dailyLimit,
            BigDecimal todayExpenses,
            List<TransactionResponse> transactions) {}
}
