package com.workpilot.ticketservice.client;

import com.workpilot.ticketservice.exception.MembershipCheckUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AuthServiceClientTest {

    private MockRestServiceServer mockServer;
    private AuthServiceClient authServiceClient;
    private UUID workspaceId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        authServiceClient = new AuthServiceClient(builder);
        workspaceId = UUID.randomUUID();
        userId = UUID.randomUUID();
    }

    @Test
    void memberResponse_returnsTrue() {
        expectMembershipRequest().andRespond(withSuccess());

        assertThat(authServiceClient.isWorkspaceMember(workspaceId, userId)).isTrue();
        mockServer.verify();
    }

    @Test
    void notFound_returnsFalse() {
        expectMembershipRequest().andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(authServiceClient.isWorkspaceMember(workspaceId, userId)).isFalse();
        mockServer.verify();
    }

    @Test
    void serverError_throwsUnavailableException() {
        expectMembershipRequest().andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertUnavailable();
    }

    @Test
    void unauthorized_throwsUnavailableException() {
        expectMembershipRequest().andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertUnavailable();
    }

    @Test
    void redirect_throwsUnavailableException() {
        expectMembershipRequest().andRespond(withStatus(HttpStatus.FOUND));

        assertUnavailable();
    }

    @Test
    void connectionError_throwsUnavailableException() {
        expectMembershipRequest().andRespond(withException(new IOException("Connection refused")));

        assertUnavailable();
    }

    private ResponseActions expectMembershipRequest() {
        return mockServer.expect(requestTo(
                        "http://auth-service/api/workspaces/" + workspaceId + "/members/" + userId))
                .andExpect(method(HttpMethod.GET));
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> authServiceClient.isWorkspaceMember(workspaceId, userId))
                .isInstanceOf(MembershipCheckUnavailableException.class)
                .hasCauseInstanceOf(RestClientException.class);
        mockServer.verify();
    }
}
