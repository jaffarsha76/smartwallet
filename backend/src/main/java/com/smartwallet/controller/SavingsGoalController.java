package com.smartwallet.controller;

import com.smartwallet.entity.SavingsGoal;
import com.smartwallet.repository.SavingsGoalRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/savings-goals")
public class SavingsGoalController {

    private final SavingsGoalRepository savingsGoalRepository;
    private final JdbcTemplate jdbcTemplate;

    public SavingsGoalController(SavingsGoalRepository savingsGoalRepository, JdbcTemplate jdbcTemplate) {
        this.savingsGoalRepository = savingsGoalRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public List<SavingsGoalResponse> getGoals(Authentication authentication) {
        long userId = userId(authentication);
        return savingsGoalRepository.findAllByUserIdOrderByIdDesc(userId).stream()
                .map(SavingsGoalController::toResponse)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public SavingsGoalResponse createGoal(
            @Valid @RequestBody SavingsGoalRequest request,
            Authentication authentication) {
        if (request.savedAmount().compareTo(request.targetAmount()) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Saved amount cannot exceed the target amount");
        }

        SavingsGoal goal = savingsGoalRepository.save(new SavingsGoal(
                userId(authentication),
                request.name().trim(),
                request.targetAmount(),
                request.savedAmount(),
                request.targetDate()));
        return toResponse(goal);
    }

    private long userId(Authentication authentication) {
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?", Long.class, authentication.getName());
        if (id == null) {
            throw new IllegalStateException("Authenticated account is missing from the database");
        }
        return id;
    }

    private static SavingsGoalResponse toResponse(SavingsGoal goal) {
        return new SavingsGoalResponse(
                goal.getId(),
                goal.getName(),
                goal.getTargetAmount(),
                goal.getSavedAmount(),
                goal.getTargetDate());
    }

    public record SavingsGoalRequest(
            @NotBlank @Size(max = 160) String name,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal targetAmount,
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal savedAmount,
            LocalDate targetDate) {}

    public record SavingsGoalResponse(
            Long id, String name, BigDecimal targetAmount, BigDecimal savedAmount, LocalDate targetDate) {}
}
