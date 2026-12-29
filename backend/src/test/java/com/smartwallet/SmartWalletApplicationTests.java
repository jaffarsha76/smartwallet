package com.smartwallet;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SmartWalletApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAccountData() {
        jdbcTemplate.update("DELETE FROM savings_transactions");
        jdbcTemplate.update("DELETE FROM savings_goals");
        jdbcTemplate.update("DELETE FROM daily_limits");
        jdbcTemplate.update("DELETE FROM expenses");
        jdbcTemplate.update("DELETE FROM incomes");
        jdbcTemplate.update("DELETE FROM users");
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/api/health").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.application").value("SmartWallet"))
                .andExpect(jsonPath("$.database").value("UP"));
    }

    @Test
    void accountWithNullPhoneCanSignInAndReadProfile() throws Exception {
        String email = "legacy@example.com";
        String password = "StrongPass123!";
        register(email, password);
        jdbcTemplate.update("UPDATE users SET phone = NULL WHERE email = ?", email);

        mockMvc.perform(get("/api/auth/me").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phone").value(nullValue()));
    }

    @Test
    void missingPhoneColumnReturnsClearJsonDatabaseError() throws Exception {
        jdbcTemplate.execute("ALTER TABLE users DROP COLUMN phone");
        try {
            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":"Missing Column","email":"missing-column@example.com","phone":"1234567890","password":"StrongPass123!"}
                                    """))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message")
                            .value("Database request failed. Verify the database schema is up to date."));
        } finally {
            jdbcTemplate.execute("ALTER TABLE users ADD COLUMN phone VARCHAR(15)");
        }
    }

    @Test
    void otherApiEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/private"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"));
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"));
        mockMvc.perform(get("/api/reports"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reports/statement").param("month", "12").param("year", "2026"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/savings-goals"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registeredAccountCanPersistAndReadIncomeAndExpense() throws Exception {
        String email = "owner@example.com";
        String password = "StrongPass123!";
        register(email, password);
        String date = LocalDate.now().toString();

        mockMvc.perform(post("/api/incomes")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source":"Salary","amount":1250.50,"date":"%s","description":"Monthly pay"}
                                """.formatted(date)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("INCOME"));

        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":1,"title":"Groceries","amount":75.00,"date":"%s","paymentMethod":"Card"}
                                """.formatted(date)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("EXPENSE"));

        mockMvc.perform(get("/api/dashboard").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyIncome").value(1250.50))
                .andExpect(jsonPath("$.monthlyExpenses").value(75.00))
                .andExpect(jsonPath("$.balance").value(1175.50))
                .andExpect(jsonPath("$.savedThisMonth").value(1175.50))
                .andExpect(jsonPath("$.categoryExpenses.length()").value(1))
                .andExpect(jsonPath("$.categoryExpenses[0].category").value("Food"))
                .andExpect(jsonPath("$.categoryExpenses[0].amount").value(75.00))
                .andExpect(jsonPath("$.transactions.length()").value(2));
    }

    @Test
    void dashboardGroupsCurrentMonthExpensesByCategory() throws Exception {
        String email = "categories@example.com";
        String password = "StrongPass123!";
        String date = LocalDate.now().toString();
        register(email, password);

        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":1,"title":"Groceries","amount":75.00,"date":"%s","paymentMethod":"Card"}
                                """.formatted(date)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":1,"title":"Lunch","amount":12.00,"date":"%s","paymentMethod":"Cash"}
                                """.formatted(date)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":2,"title":"Bus","amount":25.00,"date":"%s","paymentMethod":"Cash"}
                                """.formatted(date)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/dashboard").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryExpenses.length()").value(2))
                .andExpect(jsonPath("$.categoryExpenses[0].category").value("Food"))
                .andExpect(jsonPath("$.categoryExpenses[0].amount").value(87.00))
                .andExpect(jsonPath("$.categoryExpenses[1].category").value("Transport"))
                .andExpect(jsonPath("$.categoryExpenses[1].amount").value(25.00));
    }

    @Test
    void reportsReturnSixMonthsOfTotalsAndCurrentMonthCategoryBreakdown() throws Exception {
        String email = "reports@example.com";
        String password = "StrongPass123!";
        LocalDate currentDate = LocalDate.now();
        LocalDate previousMonthDate = YearMonth.now().minusMonths(1).atDay(10);
        register(email, password);

        mockMvc.perform(post("/api/incomes")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source":"Salary","amount":100.00,"date":"%s"}
                                """.formatted(currentDate)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/incomes")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source":"Salary","amount":200.00,"date":"%s"}
                                """.formatted(previousMonthDate)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":1,"title":"Groceries","amount":45.00,"date":"%s","paymentMethod":"Card"}
                                """.formatted(currentDate)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":2,"title":"Bus","amount":25.00,"date":"%s","paymentMethod":"Cash"}
                                """.formatted(currentDate)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/reports").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyTotals.length()").value(6))
                .andExpect(jsonPath("$.monthlyTotals[4].month").value(YearMonth.now().minusMonths(1).toString()))
                .andExpect(jsonPath("$.monthlyTotals[4].income").value(200.00))
                .andExpect(jsonPath("$.monthlyTotals[5].month").value(YearMonth.now().toString()))
                .andExpect(jsonPath("$.monthlyTotals[5].income").value(100.00))
                .andExpect(jsonPath("$.monthlyTotals[5].expenses").value(70.00))
                .andExpect(jsonPath("$.categoryExpenses.length()").value(2))
                .andExpect(jsonPath("$.categoryExpenses[0].category").value("Food"))
                .andExpect(jsonPath("$.categoryExpenses[0].amount").value(45.00))
                .andExpect(jsonPath("$.categoryExpenses[1].category").value("Transport"))
                .andExpect(jsonPath("$.categoryExpenses[1].amount").value(25.00));
    }

    @Test
    void savingsGoalsAreCreatedAndListedOnlyForTheirOwner() throws Exception {
        String ownerEmail = "goal-owner@example.com";
        String ownerPassword = "StrongPass123!";
        String otherEmail = "goal-other@example.com";
        String otherPassword = "OtherPass123!";
        LocalDate targetDate = LocalDate.now().plusMonths(6);
        register(ownerEmail, ownerPassword);
        register(otherEmail, otherPassword);

        mockMvc.perform(post("/api/savings-goals")
                        .with(httpBasic(ownerEmail, ownerPassword))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Emergency fund","targetAmount":1000.00,"savedAmount":250.00,"targetDate":"%s"}
                                """.formatted(targetDate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Emergency fund"))
                .andExpect(jsonPath("$.targetAmount").value(1000.00))
                .andExpect(jsonPath("$.savedAmount").value(250.00))
                .andExpect(jsonPath("$.targetDate").value(targetDate.toString()));

        mockMvc.perform(get("/api/savings-goals").with(httpBasic(ownerEmail, ownerPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Emergency fund"));
        mockMvc.perform(get("/api/savings-goals").with(httpBasic(otherEmail, otherPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/savings-goals")
                        .with(httpBasic(ownerEmail, ownerPassword))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Invalid goal","targetAmount":100.00,"savedAmount":150.00}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dailyLimitCanBeSetUpdatedAndReadWithTodaysSpending() throws Exception {
        String email = "limit@example.com";
        String password = "StrongPass123!";
        String date = LocalDate.now().toString();
        register(email, password);

        mockMvc.perform(put("/api/daily-limit")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":500.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectiveDate").value(date))
                .andExpect(jsonPath("$.amount").value(500.00));

        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":1,"title":"Lunch","amount":120.00,"date":"%s","paymentMethod":"Cash"}
                                """.formatted(date)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/dashboard").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimit.amount").value(500.00))
                .andExpect(jsonPath("$.dailyLimit.effectiveDate").value(date))
                .andExpect(jsonPath("$.todayExpenses").value(120.00));

        mockMvc.perform(put("/api/daily-limit")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":1000.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(1000.00));

        mockMvc.perform(get("/api/dashboard").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimit.amount").value(1000.00))
                .andExpect(jsonPath("$.todayExpenses").value(120.00));
    }

    @Test
    void accountCanOnlyReadItsOwnFinancialRecords() throws Exception {
        String firstEmail = "first@example.com";
        String firstPassword = "FirstPass123!";
        String secondEmail = "second@example.com";
        String secondPassword = "SecondPass123!";
        register(firstEmail, firstPassword);
        register(secondEmail, secondPassword);

        mockMvc.perform(post("/api/incomes")
                        .with(httpBasic(firstEmail, firstPassword))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source":"Salary","amount":50.00,"date":"%s"}
                                """.formatted(LocalDate.now())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/dashboard").with(httpBasic(secondEmail, secondPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyIncome").value(0))
                .andExpect(jsonPath("$.categoryExpenses").isEmpty())
                .andExpect(jsonPath("$.dailyLimit.amount").doesNotExist())
                .andExpect(jsonPath("$.todayExpenses").value(0))
                .andExpect(jsonPath("$.transactions").isEmpty());

        mockMvc.perform(get("/api/reports").with(httpBasic(secondEmail, secondPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyTotals[5].income").value(0))
                .andExpect(jsonPath("$.monthlyTotals[5].expenses").value(0))
                .andExpect(jsonPath("$.categoryExpenses").isEmpty());
    }

    @Test
    void registrationValidatesPasswordAndRejectsDuplicateEmail() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Weak User","email":"weak@example.com","phone":"1234567890","password":"short"}
                                """))
                .andExpect(status().isBadRequest());

        register("duplicate@example.com", "StrongPass123!");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Duplicate User","email":"duplicate@example.com","phone":"1234567890","password":"AnotherPass123!"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Bad Phone","email":"bad-phone@example.com","phone":"1234","password":"StrongPass123!"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void accountProfileCanBeReadAndPhoneUpdatedWithTenDigitValidation() throws Exception {
        String email = "profile@example.com";
        String password = "StrongPass123!";
        register(email, password);

        mockMvc.perform(get("/api/auth/me").with(httpBasic(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phone").value("1234567890"));

        mockMvc.perform(put("/api/auth/profile")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Wallet Owner","phone":"0987654321"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Wallet Owner"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phone").value("0987654321"));

        mockMvc.perform(put("/api/auth/profile")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Wallet Owner","phone":"1234"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidCredentialsDoNotTriggerBrowserBasicAuthPrompt() throws Exception {
        String email = "basic-prompt@example.com";
        register(email, "StrongPass123!");
        mockMvc.perform(get("/api/auth/me").with(httpBasic(email, "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    @Test
    void frontendAssetsArePublicWhileApiRoutesStayProtected() throws Exception {
        String indexHtml = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn()
                .getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(indexHtml)
                .contains("id=\"settings-page\"", "id=\"profile-form\"")
                .doesNotContain("bills-page", "/api/bills", "Statement history", "statement-history");
        mockMvc.perform(get("/app.js"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith("text/javascript"));
        mockMvc.perform(get("/api/reports"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void billPaymentApiRoutesHaveBeenRemoved() throws Exception {
        String email = "removed-feature@example.com";
        String password = "StrongPass123!";
        register(email, password);
        mockMvc.perform(get("/api/bills").with(httpBasic(email, password)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/bills").with(httpBasic(email, password)))
                .andExpect(status().isNotFound());
    }

    @Test
    void statementReportEndpointDownloadsMonthAndYearPdf() throws Exception {
        String email = "invoice@example.com";
        String password = "StrongPass123!";
        String otherEmail = "invoice-other@example.com";
        String otherPassword = "OtherPass123!";
        YearMonth month = YearMonth.of(2026, 12);
        String date = month.atEndOfMonth().toString();
        register(email, password);
        register(otherEmail, otherPassword);
        mockMvc.perform(post("/api/incomes")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source":"Salary","amount":2000.00,"date":"%s"}
                                """.formatted(date)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/incomes")
                        .with(httpBasic(otherEmail, otherPassword))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source":"Private other income","amount":99000.00,"date":"%s"}
                                """.formatted(date)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/expenses")
                        .with(httpBasic(email, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":1,"title":"Groceries","amount":250.00,"date":"%s","paymentMethod":"Card"}
                                """.formatted(date)))
                .andExpect(status().isOk());

        byte[] reportPdf = mockMvc.perform(get("/api/reports/statement")
                        .with(httpBasic(email, password))
                        .param("month", "12")
                        .param("year", "2026"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("SmartWallet_Statement_2026-12.pdf")))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        PdfReader reportReader = new PdfReader(reportPdf);
        String reportText = new PdfTextExtractor(reportReader).getTextFromPage(1, true);
        reportReader.close();
        org.assertj.core.api.Assertions.assertThat(reportText)
                .contains("MONTHLY STATEMENT", "INVOICE NO.", "TRANSACTION DETAILS",
                        "Test User", email, "1234567890", "Salary", "Groceries",
                        "INR 2,000.00", "INR 250.00");
        mockMvc.perform(get("/api/reports/statement")
                        .with(httpBasic(email, password))
                        .param("month", "13")
                        .param("year", "2026"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports")
                        .with(httpBasic(email, password))
                        .param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.income").value(2000.00))
                .andExpect(jsonPath("$.summary.expenses").value(250.00))
                .andExpect(jsonPath("$.categoryExpenses[0].percentage").value(100.00));
    }

    private void register(String email, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Test User","email":"%s","phone":"1234567890","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phone").value("1234567890"));
    }
}
