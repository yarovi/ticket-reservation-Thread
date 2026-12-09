package org.example.ticketreservation.infrastructure.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ApiTokenRepository {

  private static final String VALIDATE_TOKEN = """
            SELECT EXISTS (
                SELECT 1
                FROM security.api_tokens
                WHERE token_hash = ?
                  AND service_code = ?
                  AND active = TRUE
            )
            """;

  private final JdbcTemplate jdbcTemplate;

  public ApiTokenRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  public boolean isValid(String tokenHash, String serviceCode) {

    Boolean result = jdbcTemplate.queryForObject(
        VALIDATE_TOKEN,
        Boolean.class,
        tokenHash,
        serviceCode
    );

    return Boolean.TRUE.equals(result);
  }
}
