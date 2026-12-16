package pl.piomin.services.myaward.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where and how the backend calls the Keycloak admin API (client credentials of the service account). The secret
 * comes only from the environment and is left out of {@link #toString()}.
 */
@ConfigurationProperties("myaward.keycloak")
public record KeycloakAdminProperties(String adminUrl, String realm, String clientId, String clientSecret) {

    @Override
    public String toString() {
        return "KeycloakAdminProperties[adminUrl=" + adminUrl + ", realm=" + realm + ", clientId=" + clientId
                + ", clientSecret=***]";
    }
}
