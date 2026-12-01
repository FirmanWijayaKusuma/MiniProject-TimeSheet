package com.eksad.timesheet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DatabaseMigrationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayCreatesSchemaAndSeedsDemoAccountsAndProjects() {
        assertEquals(3, countRows("users"));
        assertEquals(1, countUsersByRole("ADMIN"));
        assertEquals(2, countUsersByRole("USER"));
        assertEquals(8, countRows("projects"));
        assertEquals(4, countProjectsByActive(true));
        assertEquals(4, countProjectsByActive(false));

        String adminPasswordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE email = ?",
                String.class,
                "admin@example.test"
        );
        assertTrue(new BCryptPasswordEncoder().matches("Admin123!", adminPasswordHash));
    }

    @Test
    void timesheetDurationMustBePositive() {
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?",
                Long.class,
                "user1@example.test"
        );
        Long projectId = jdbcTemplate.queryForObject(
                "SELECT id FROM projects WHERE code = ?",
                Long.class,
                "ENGINEERING"
        );

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                """
                INSERT INTO timesheets (user_id, project_id, work_date, activity, duration_minutes)
                VALUES (?, ?, ?, ?, ?)
                """,
                userId,
                projectId,
                LocalDate.of(2026, 11, 24),
                "Invalid zero-duration entry",
                0
        ));
    }

    private int countRows(String table) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Integer.class
        ));
    }

    private int countUsersByRole(String role) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE role = ?",
                Integer.class,
                role
        ));
    }

    private int countProjectsByActive(boolean active) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM projects WHERE active = ?",
                Integer.class,
                active
        ));
    }
}
