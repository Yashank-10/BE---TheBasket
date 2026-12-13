package com.thebasket.order.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

/** Unit tests for the token checks that do not need Keycloak: role mapping, audience, issuer, expiry. */
class TokenRulesTest {

    private static final String ISSUER = "http://localhost:8180/realms/fulfillment";
    private static final String AUDIENCE = "thebasket-api";

    private static Jwt token(String issuer, List<String> audience, Instant expiresAt, Map<String, Object> extra) {
        Jwt.Builder builder = Jwt.withTokenValue("t").header("alg", "RS256").subject("user-1")
                .issuedAt(expiresAt.minusSeconds(300)).expiresAt(expiresAt);
        if (issuer != null) {
            builder.issuer(issuer);
        }
        if (audience != null) {
            builder.audience(audience);
        }
        extra.forEach(builder::claim);
        return builder.build();
    }

    private final OAuth2TokenValidator<Jwt> validator = TokenValidators.create(ISSUER, AUDIENCE);

    @Test
    void realmRoles_becomeRoleAuthorities() {
        Jwt jwt = token(ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(60),
                Map.of("realm_access", Map.of("roles", List.of("CUSTOMER", "WAREHOUSE"))));

        List<String> authorities = new KeycloakRealmRoleConverter().convert(jwt).stream()
                .map(GrantedAuthority::getAuthority).toList();

        assertThat(authorities).containsExactlyInAnyOrder("ROLE_CUSTOMER", "ROLE_WAREHOUSE");
    }

    @Test
    void tokenWithoutRoles_hasNoAuthorities() {
        Jwt jwt = token(ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(60), Map.of());
        assertThat(new KeycloakRealmRoleConverter().convert(jwt)).isEmpty();
    }

    @Test
    void malformedRealmAccess_isIgnored_notACrash() {
        Jwt jwt = token(ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(60),
                Map.of("realm_access", "not-a-map"));
        assertThat(new KeycloakRealmRoleConverter().convert(jwt)).isEmpty();
    }

    @Test
    void goodToken_passes() {
        assertThat(validator.validate(token(ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(60), Map.of()))
                .hasErrors()).isFalse();
    }

    @Test
    void wrongAudience_isRejected() {
        assertThat(validator.validate(token(ISSUER, List.of("some-other-api"), Instant.now().plusSeconds(60), Map.of()))
                .hasErrors()).isTrue();
    }

    @Test
    void missingAudience_isRejected() {
        assertThat(validator.validate(token(ISSUER, null, Instant.now().plusSeconds(60), Map.of()))
                .hasErrors()).isTrue();
    }

    @Test
    void wrongIssuer_isRejected() {
        assertThat(validator.validate(token("http://evil.example/realms/fulfillment", List.of(AUDIENCE),
                Instant.now().plusSeconds(60), Map.of())).hasErrors()).isTrue();
    }

    @Test
    void expiredToken_isRejected() {
        assertThat(validator.validate(token(ISSUER, List.of(AUDIENCE), Instant.now().minusSeconds(600), Map.of()))
                .hasErrors()).isTrue();
    }

    @Test
    void errorBodyEscapesHostilePaths() {
        assertThat(SecurityErrorHandler.escape("/a\"b\\c\nd")).isEqualTo("/a\\\"b\\\\c\\u000ad");
    }
}
