package com.smartwallet.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public AuthController(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/register")
    public ResponseEntity<AccountResponse> register(@Valid @RequestBody RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        try {
            jdbcTemplate.update(
                    "INSERT INTO users (name, email, phone, password_hash) VALUES (?, ?, ?, ?)",
                    request.name().trim(),
                    email,
                    request.phone(),
                    passwordEncoder.encode(request.password()));
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(accountByEmail(email));
    }

    @GetMapping("/me")
    public AccountResponse currentAccount(Authentication authentication) {
        return accountByEmail(authentication.getName());
    }

    @PutMapping("/profile")
    public AccountResponse updateProfile(
            @Valid @RequestBody ProfileRequest request, Authentication authentication) {
        jdbcTemplate.update(
                "UPDATE users SET name = ?, phone = ? WHERE email = ?",
                request.name().trim(),
                request.phone(),
                authentication.getName());
        return accountByEmail(authentication.getName());
    }

    private AccountResponse accountByEmail(String email) {
        List<AccountResponse> accounts = jdbcTemplate.query(
                "SELECT name, email, phone FROM users WHERE email = ?",
                (result, rowNumber) -> {
                    String emailAddress = result.getString("email");
                    String name = result.getString("name");
                    return new AccountResponse(
                            name == null || name.isBlank() ? displayName(emailAddress) : name,
                            emailAddress,
                            result.getString("phone"));
                },
                email);
        if (accounts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }
        return accounts.get(0);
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

    public record RegisterRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "[0-9]{10}") String phone,
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record ProfileRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Pattern(regexp = "[0-9]{10}") String phone) {}

    public record AccountResponse(String name, String email, String phone) {}
}
