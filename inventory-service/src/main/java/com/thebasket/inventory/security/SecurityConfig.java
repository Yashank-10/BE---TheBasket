package com.thebasket.inventory.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Inventory Service is an OAuth2 "resource server": it only checks the Keycloak access token sent in the
 * Authorization header. Anything not listed below is denied (fail closed).
 *
 * Two kinds of caller exist:
 *  - people, through the gateway: /api/inventory/** (customers may look, staff may also add stock);
 *  - Order Service, directly: /internal/**, using its own service token (role ORDER_SERVICE).
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        SecurityErrorHandler errors = new SecurityErrorHandler();
        http
                .csrf(csrf -> csrf.disable()) // tokens travel in a header, not a cookie: no CSRF risk
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        // Only Order Service may reserve stock. A shopper or staff token is NOT enough here.
                        .requestMatchers("/internal/**").hasRole("ORDER_SERVICE")
                        // Looking at stock levels: any signed-in person.
                        .requestMatchers(HttpMethod.GET, "/api/inventory/**")
                        .hasAnyRole("CUSTOMER", "WAREHOUSE", "OPERATIONS")
                        // Changing stock: warehouse and operations staff only.
                        .requestMatchers(HttpMethod.POST, "/api/inventory/*/replenishments")
                        .hasAnyRole("WAREHOUSE", "OPERATIONS")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(errors).accessDeniedHandler(errors));
        return http.build();
    }

    /** Verifies the signature with Keycloak's public key, then checks expiry, issuer and audience. */
    @Bean
    public JwtDecoder jwtDecoder(SecurityProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri()).build();
        decoder.setJwtValidator(TokenValidators.create(properties.issuerUri(), properties.audience()));
        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }
}
