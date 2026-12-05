package com.sep.vox.infrastructure.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Proves V24__user_preferred_language.sql on a real Postgres: a nullable users.preferred_language column that
 * accepts only the codes en and vi, and leaves rows created before the migration untouched.
 */
@Testcontainers
@Tag("integration")
class UserPreferredLanguageMigrationTests {

    private static final String INSERT_USER = """
        INSERT INTO users (id, date_of_birth, created_at, updated_at, status, email, full_name, password_hash)
        VALUES (?, DATE '2000-01-01', now(), now(), 'ACTIVE', ?, 'Legacy User', 'hash')
        """;

    @Container
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18");

    private static Flyway flyway(String target) {
        return Flyway.configure()
            .dataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword())
            .locations("classpath:db/migration")
            .target(target)
            .cleanDisabled(false)
            .load();
    }

    private static JdbcTemplate jdbc() {
        return new JdbcTemplate(new SingleConnectionDataSource(
            DB.getJdbcUrl(), DB.getUsername(), DB.getPassword(), true));
    }

    @Test
    @DisplayName("an account created before V24 survives the migration with a null preferred_language")
    void legacy_row_keeps_working_with_null_preferred_language() {
        Flyway toV23 = flyway("23");
        toV23.clean();
        toV23.migrate();
        JdbcTemplate jdbc = jdbc();
        UUID id = UUID.randomUUID();
        jdbc.update(INSERT_USER, id, "legacy@example.com");
        Map<String, Object> before = jdbc.queryForMap("SELECT * FROM users WHERE id = ?", id);

        flyway("latest").migrate();

        assertThat(jdbc.queryForList(
            "SELECT preferred_language FROM users WHERE id = ?", String.class, id)).containsExactly((String) null);
        Map<String, Object> after = jdbc.queryForMap("SELECT * FROM users WHERE id = ?", id);
        after.remove("preferred_language");
        assertThat(after).isEqualTo(before);
    }

    @Test
    @DisplayName("the database rejects a language code other than en or vi and accepts null, en and vi")
    void check_constraint_limits_preferred_language_to_en_and_vi() {
        Flyway all = flyway("latest");
        all.clean();
        all.migrate();
        JdbcTemplate jdbc = jdbc();

        for (String invalid : new String[] { "fr", "EN" }) {
            assertThatThrownBy(() -> insertWithLanguage(jdbc, invalid))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_users_preferred_language_valid");
        }
        for (String valid : new String[] { null, "en", "vi" }) {
            insertWithLanguage(jdbc, valid);
        }
        assertThat(jdbc.queryForObject(
            "SELECT count(*) FROM users WHERE email LIKE 'lang-%'", Integer.class)).isEqualTo(3);
    }

    private static void insertWithLanguage(JdbcTemplate jdbc, String language) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO users (id, date_of_birth, created_at, updated_at, status, email, full_name, password_hash,
                preferred_language)
            VALUES (?, DATE '2000-01-01', now(), now(), 'ACTIVE', ?, 'Lang User', 'hash', ?)
            """, id, "lang-" + id + "@example.com", language);
    }
}
