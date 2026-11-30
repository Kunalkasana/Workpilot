package com.workpilot.ticketservice.client;

import com.workpilot.ticketservice.exception.MembershipCheckUnavailableException;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Component
public class AuthServiceClient {

    private final RestClient restClient;

    public AuthServiceClient(@LoadBalanced RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder
                .baseUrl("http://auth-service")
                .build();
    }

    public boolean isWorkspaceMember(UUID workspaceId, UUID userId) {
        try {
            ResponseEntity<Void> response = restClient.get()
                    .uri("/api/workspaces/{workspaceId}/members/{userId}", workspaceId, userId)
                    .retrieve()
                    .toBodilessEntity();
            if (response.getStatusCode().is2xxSuccessful()) {
                return true;
            }
            throw new MembershipCheckUnavailableException(
                    "Unable to verify workspace membership",
                    new RestClientException(
                            "Unexpected auth-service response status: " + response.getStatusCode()
                    )
            );
        } catch (HttpClientErrorException.NotFound exception) {
            return false;
        } catch (RestClientException | IllegalStateException exception) {
            throw new MembershipCheckUnavailableException(
                    "Unable to verify workspace membership",
                    exception
            );
        }
    }
}
