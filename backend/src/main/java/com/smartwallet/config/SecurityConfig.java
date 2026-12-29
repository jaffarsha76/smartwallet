package com.smartwallet.config;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(JdbcTemplate jdbcTemplate) {
        return email -> {
            List<UserDetailsRow> users = jdbcTemplate.query(
                    "SELECT email, password_hash FROM users WHERE email = ?",
                    (result, rowNumber) -> new UserDetailsRow(
                            result.getString("email"), result.getString("password_hash")),
                    email.toLowerCase(java.util.Locale.ROOT));
            if (users.isEmpty()) {
                throw new UsernameNotFoundException("Account not found");
            }
            UserDetailsRow account = users.get(0);
            return User.withUsername(account.email())
                    .password(account.passwordHash())
                    .roles("USER")
                    .build();
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        HttpStatusEntryPoint apiAuthenticationEntryPoint = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/health").permitAll()
                        .requestMatchers("/api/auth/register").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .requestMatchers(
                                "/", "/index.html", "/app.js", "/styles.css",
                                "/translations.js", "/images/**", "/fonts/**", "/favicon.ico").permitAll()
                        .anyRequest().permitAll())
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(apiAuthenticationEntryPoint))
                .httpBasic(basic ->
                        basic.authenticationEntryPoint(apiAuthenticationEntryPoint))
                .build();
    }

    private record UserDetailsRow(String email, String passwordHash) {}
}
