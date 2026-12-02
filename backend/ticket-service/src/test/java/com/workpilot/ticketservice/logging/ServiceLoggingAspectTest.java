package com.workpilot.ticketservice.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.security.AuthenticatedUser;
import com.workpilot.ticketservice.service.AspectTestServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceLoggingAspectTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(ServiceLoggingAspect.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Level previousLevel;
    private AspectTestServiceImpl service;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        previousLevel = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        appender.setContext(logger.getLoggerContext());
        appender.start();
        logger.addAppender(appender);

        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(new AspectTestServiceImpl());
        proxyFactory.addAspect(new ServiceLoggingAspect());
        service = proxyFactory.getProxy();
    }

    @AfterEach
    void cleanUp() {
        logger.detachAppender(appender);
        appender.stop();
        logger.setLevel(previousLevel);
        SecurityContextHolder.clearContext();
    }

    @Test
    void successfulWriteLogsInfoWithActionAndOkOutcome() {
        assertThat(service.write("title", new SecretDto("dto-secret"), UUID.randomUUID()))
                .isEqualTo("written");

        ILoggingEvent event = appender.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.INFO);
        assertThat(event.getFormattedMessage())
                .contains("action=write", "outcome=OK", "user=anonymous", "workspace=none");
    }

    @Test
    void successfulGetMethodLogsAtDebug() {
        service.getRecord();

        assertThat(appender.list.get(0).getLevel()).isEqualTo(Level.DEBUG);
        assertThat(appender.list.get(0).getFormattedMessage())
                .contains("action=getRecord", "outcome=OK");
    }

    @Test
    void logsUserAndWorkspaceFromAuthenticatedPrincipal() {
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(userId, "user@example.com", workspaceId, "AGENT"),
                        "private-token"));

        service.getRecord();

        assertThat(appender.list.get(0).getFormattedMessage())
                .contains("user=" + userId, "workspace=" + workspaceId)
                .doesNotContain("user@example.com", "private-token");
    }

    @Test
    void expectedBusinessExceptionLogsRejectedWithoutThrowableAndRethrowsSameInstance() {
        TicketNotFoundException failure = new TicketNotFoundException("private detail");

        assertThatThrownBy(() -> service.reject(failure)).isSameAs(failure);

        ILoggingEvent event = appender.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getFormattedMessage())
                .contains("action=reject", "outcome=REJECTED",
                        "reason=TicketNotFoundException")
                .doesNotContain("private detail");
        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void unexpectedExceptionLogsFailedWithoutThrowableAndRethrowsSameInstance() {
        IllegalStateException failure = new IllegalStateException("private detail");

        assertThatThrownBy(() -> service.fail(failure)).isSameAs(failure);

        ILoggingEvent event = appender.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getFormattedMessage())
                .contains("action=fail", "outcome=FAILED",
                        "reason=IllegalStateException")
                .doesNotContain("private detail");
        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void logsOnlyUuidArgumentsAndNeverLogsStringOrDtoValues() {
        UUID id = UUID.randomUUID();

        service.write("secret-title", new SecretDto("dto-secret"), id);

        String message = appender.list.get(0).getFormattedMessage();
        assertThat(message).contains("ids=[" + id + "]");
        assertThat(message).doesNotContain("secret-title", "dto-secret");
    }

    private record SecretDto(String value) {
    }
}
