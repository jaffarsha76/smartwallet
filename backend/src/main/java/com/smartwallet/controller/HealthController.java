package com.smartwallet.controller;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/api/health")
    public Map<String, String> health() {
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Long.class);
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM categories", Long.class);
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM incomes", Long.class);
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM expenses", Long.class);
        return Map.of("status", "UP", "application", "SmartWallet", "database", "UP");
    }
}
