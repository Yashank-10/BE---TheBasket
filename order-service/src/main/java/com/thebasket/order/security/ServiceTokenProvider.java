package com.thebasket.order.security;

import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;

/**
 * Gets the access token Order Service uses when it calls Inventory. This is the OAuth2 "client credentials"
 * flow: Order Service logs in as itself (client "order-service" + its secret), not as a shopper. The token is
 * cached and renewed automatically shortly before it expires. It works with no user request around, which is
 * why the background recovery job can call Inventory too.
 */
@Component
public class ServiceTokenProvider {

    /** Must match spring.security.oauth2.client.registration.<id> in application.yml. */
    static final String REGISTRATION_ID = "inventory-service";

    private final OAuth2AuthorizedClientManager manager;

    public ServiceTokenProvider(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService clients) {
        this.manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
    }

    /** @throws IllegalStateException if Keycloak did not give us a token (down, wrong secret, ...). */
    public String token() {
        OAuth2AuthorizeRequest request = OAuth2AuthorizeRequest
                .withClientRegistrationId(REGISTRATION_ID)
                .principal("order-service")
                .build();
        OAuth2AuthorizedClient client = manager.authorize(request);
        if (client == null || client.getAccessToken() == null) {
            throw new IllegalStateException("Could not obtain a service token from Keycloak");
        }
        return client.getAccessToken().getTokenValue();
    }
}
