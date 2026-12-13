package com.thebasket.gateway.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * The gateway is the front door, so it rejects bad requests early: no token or an invalid token gets 401, a
 * token with the wrong role gets 403, and the request never reaches a backend service. The services check the
 * token again themselves (defence in depth), because they can also be called without the gateway.
 *
 * The valid Authorization header is passed on to the service unchanged. Anything not listed is denied.
 */
@Configuration
@EnableWebFluxSecurity
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        SecurityErrorHandler errors = new SecurityErrorHandler();
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable) // tokens travel in a header, not a cookie
                .authorizeExchange(auth -> auth
                        .pathMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        // Internal APIs are never public. Even a valid token gets 403 here.
                        .pathMatchers("/internal/**").denyAll()
                        .pathMatchers("/api/orders", "/api/orders/**").hasRole("CUSTOMER")
                        .pathMatchers(HttpMethod.GET, "/api/inventory/**")
                        .hasAnyRole("CUSTOMER", "WAREHOUSE", "OPERATIONS")
                        .pathMatchers(HttpMethod.POST, "/api/inventory/*/replenishments")
                        .hasAnyRole("WAREHOUSE", "OPERATIONS")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(errors).accessDeniedHandler(errors));
        return http.build();
    }

    /** Verifies the signature with Keycloak's public key, then checks expiry, issuer and audience. */
    @Bean
    public ReactiveJwtDecoder jwtDecoder(SecurityProperties properties) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(properties.jwkSetUri()).build();
        decoder.setJwtValidator(TokenValidators.create(properties.issuerUri(), properties.audience()));
        return decoder;
    }

    private ReactiveJwtAuthenticationConverterAdapter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }
}
