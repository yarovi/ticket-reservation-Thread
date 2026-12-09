package org.example.ticketreservation.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;


import java.util.List;

public class ApiTokenFilter extends OncePerRequestFilter {

  private static final Pattern TOKEN_PATTERN =
      Pattern.compile("[a-f0-9]{64}");

  private final ApiTokenRepository repository;
  private final String serviceCode;

  public ApiTokenFilter(
      ApiTokenRepository repository,
      String serviceCode
  ) {
    this.repository = repository;
    this.serviceCode = serviceCode;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request,
      HttpServletResponse response,
      FilterChain filterChain
  ) throws ServletException, IOException {

    String authorization =
        request.getHeader(HttpHeaders.AUTHORIZATION);

    if (authorization == null
        || !authorization.regionMatches(
        true, 0, "Bearer ", 0, 7)) {

      unauthorized(response);
      return;
    }

    String token = authorization.substring(7);

    if (!TOKEN_PATTERN.matcher(token).matches()) {
      unauthorized(response);
      return;
    }

    String tokenHash = hashToken(token);

    boolean valid;

    try {
      valid = repository.isValid(tokenHash, serviceCode);
    } catch (DataAccessException exception) {

      logger.error(
          "Error consultando el repositorio de seguridad",
          exception
      );

      writeError(
          response,
          HttpStatus.SERVICE_UNAVAILABLE,
          "Authentication service unavailable"
      );

      return;
    }

    if (!valid) {
      unauthorized(response);
      return;
    }

    var authentication =
        UsernamePasswordAuthenticationToken.authenticated(
            serviceCode,
            null,
            List.of()
        );

    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(authentication);

    SecurityContextHolder.setContext(context);

    filterChain.doFilter(request, response);
  }

  private String hashToken(String token) {

    try {
      MessageDigest digest =
          MessageDigest.getInstance("SHA-256");

      byte[] hash = digest.digest(
          token.getBytes(StandardCharsets.UTF_8)
      );

      return HexFormat.of().formatHex(hash);

    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException(
          "SHA-256 algorithm unavailable",
          exception
      );
    }
  }

  private void unauthorized(
      HttpServletResponse response
  ) throws IOException {

    response.setHeader(
        HttpHeaders.WWW_AUTHENTICATE,
        "Bearer"
    );

    writeError(
        response,
        HttpStatus.UNAUTHORIZED,
        "Invalid or missing API token"
    );
  }

  private void writeError(
      HttpServletResponse response,
      HttpStatus status,
      String detail
  ) throws IOException {

    response.setStatus(status.value());
    response.setContentType("application/problem+json");
    response.setCharacterEncoding("UTF-8");

    response.getWriter().write("""
        {
            "type": "about:blank",
            "title": "%s",
            "status": %d,
            "detail": "%s"
        }
        """.formatted(
        status.getReasonPhrase(),
        status.value(),
        detail
    ));
  }
}
