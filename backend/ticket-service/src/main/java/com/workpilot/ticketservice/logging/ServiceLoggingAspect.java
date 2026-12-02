package com.workpilot.ticketservice.logging;

import com.workpilot.ticketservice.exception.InsufficientRoleException;
import com.workpilot.ticketservice.exception.InvalidAssigneeException;
import com.workpilot.ticketservice.exception.InvalidQueryParameterException;
import com.workpilot.ticketservice.exception.InvalidStatusTransitionException;
import com.workpilot.ticketservice.exception.StaleTicketVersionException;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.exception.WorkspaceContextRequiredException;
import com.workpilot.ticketservice.security.AuthenticatedUser;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

@Aspect
@Component
public class ServiceLoggingAspect {

    private static final Logger logger = LoggerFactory.getLogger(ServiceLoggingAspect.class);

    @Around("execution(public * com.workpilot.ticketservice.service.*ServiceImpl.*(..))")
    public Object logServiceCall(ProceedingJoinPoint joinPoint) throws Throwable {
        long startNanos = System.nanoTime();
        try {
            Object result = joinPoint.proceed();
            logCall(joinPoint, startNanos, "OK", null,
                    joinPoint.getSignature().getName().startsWith("get")
                            || joinPoint.getSignature().getName().startsWith("list")
                            || joinPoint.getSignature().getName().startsWith("find"));
            return result;
        } catch (Throwable exception) {
            boolean rejected = isExpectedBusinessException(exception);
            logCall(joinPoint, startNanos, rejected ? "REJECTED" : "FAILED",
                    exception.getClass().getSimpleName(), false, rejected);
            throw exception;
        }
    }

    private void logCall(
            ProceedingJoinPoint joinPoint,
            long startNanos,
            String outcome,
            String reason,
            boolean readSuccess) {
        logCall(joinPoint, startNanos, outcome, reason, readSuccess, false);
    }

    private void logCall(
            ProceedingJoinPoint joinPoint,
            long startNanos,
            String outcome,
            String reason,
            boolean readSuccess,
            boolean rejected) {
        AuthenticatedUser user = authenticatedUser();
        String userId = user == null || user.userId() == null
                ? "anonymous"
                : user.userId().toString();
        String workspaceId = user == null || user.workspaceId() == null
                ? "none"
                : user.workspaceId().toString();
        String ids = Arrays.stream(joinPoint.getArgs())
                .filter(UUID.class::isInstance)
                .map(UUID.class::cast)
                .map(UUID::toString)
                .collect(Collectors.joining(","));
        String message = "action=" + joinPoint.getSignature().getName()
                + " user=" + userId
                + " workspace=" + workspaceId
                + " ids=[" + ids + "]"
                + " durationMs=" + (System.nanoTime() - startNanos) / 1_000_000
                + " outcome=" + outcome
                + (reason == null ? "" : " reason=" + reason);

        if (rejected) {
            logger.warn(message);
        } else if ("FAILED".equals(outcome)) {
            logger.error(message);
        } else if (readSuccess) {
            logger.debug(message);
        } else {
            logger.info(message);
        }
    }

    private AuthenticatedUser authenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user
                ? user
                : null;
    }

    private boolean isExpectedBusinessException(Throwable exception) {
        return exception instanceof TicketNotFoundException
                || exception instanceof InvalidStatusTransitionException
                || exception instanceof StaleTicketVersionException
                || exception instanceof InvalidAssigneeException
                || exception instanceof InsufficientRoleException
                || exception instanceof InvalidQueryParameterException
                || exception instanceof WorkspaceContextRequiredException;
    }
}
