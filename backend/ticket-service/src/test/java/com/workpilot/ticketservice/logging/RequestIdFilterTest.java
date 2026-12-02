package com.workpilot.ticketservice.logging;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearRequestId() {
        MDC.remove("requestId");
    }

    @Test
    void generatesUuidWhenHeaderIsMissingAndClearsMdcAfterChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] requestIdInChain = new String[1];

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                requestIdInChain[0] = MDC.get("requestId"));

        String requestId = response.getHeader("X-Request-Id");
        assertThat(UUID.fromString(requestId)).isNotNull();
        assertThat(requestIdInChain[0]).isEqualTo(requestId);
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void echoesValidIncomingRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Request-Id", "client_request-42");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] requestIdInChain = new String[1];

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                requestIdInChain[0] = MDC.get("requestId"));

        assertThat(response.getHeader("X-Request-Id")).isEqualTo("client_request-42");
        assertThat(requestIdInChain[0]).isEqualTo("client_request-42");
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void replacesInvalidIncomingRequestIds() throws Exception {
        for (String invalidId : new String[] {
                "a".repeat(65),
                "request id",
                "request/id"
        }) {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader("X-Request-Id", invalidId);
            MockHttpServletResponse response = new MockHttpServletResponse();
            String[] requestIdInChain = new String[1];

            filter.doFilter(request, response, (servletRequest, servletResponse) ->
                    requestIdInChain[0] = MDC.get("requestId"));

            String requestId = response.getHeader("X-Request-Id");
            assertThat(UUID.fromString(requestId)).isNotNull();
            assertThat(requestId).isEqualTo(requestIdInChain[0]);
            assertThat(requestId).isNotEqualTo(invalidId);
            assertThat(MDC.get("requestId")).isNull();
        }
    }

    @Test
    void clearsMdcAndKeepsResponseHeaderWhenChainThrows() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        ServletException failure = new ServletException("expected");

        assertThatThrownBy(() -> filter.doFilter(request, response, (servletRequest, servletResponse) -> {
            assertThat(MDC.get("requestId")).isEqualTo(response.getHeader("X-Request-Id"));
            throw failure;
        })).isSameAs(failure);

        assertThat(response.getHeader("X-Request-Id")).isNotBlank();
        assertThat(MDC.get("requestId")).isNull();
    }
}
