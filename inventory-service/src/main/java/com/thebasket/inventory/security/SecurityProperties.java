package com.thebasket.inventory.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under thebasket.security in application.yml. They describe which Keycloak realm we trust. */
@ConfigurationProperties(prefix = "thebasket.security")
public record SecurityProperties(
        /** The "iss" claim every token must carry. Must match the realm URL exactly. */
        @DefaultValue("http://localhost:8180/realms/fulfillment") String issuerUri,
        /** Where Keycloak publishes its public signing keys. Fetched lazily, so we can start without Keycloak. */
        @DefaultValue("http://localhost:8180/realms/fulfillment/protocol/openid-connect/certs") String jwkSetUri,
        /** The "aud" claim every token must contain: proof the token was meant for The Basket APIs. */
        @DefaultValue("thebasket-api") String audience) {
}
