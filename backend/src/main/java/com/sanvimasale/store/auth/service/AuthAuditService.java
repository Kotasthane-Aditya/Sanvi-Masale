package com.sanvimasale.store.auth.service;

import com.sanvimasale.store.auth.entity.AuditLog;
import com.sanvimasale.store.auth.entity.LoginActivity;
import com.sanvimasale.store.auth.repository.AuditLogRepository;
import com.sanvimasale.store.auth.repository.LoginActivityRepository;
import com.sanvimasale.store.auth.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuthAuditService {

    private final LoginActivityRepository loginActivityRepository;
    private final AuditLogRepository auditLogRepository;
    private final ClientIpResolver clientIpResolver;

    public AuthAuditService(LoginActivityRepository loginActivityRepository, AuditLogRepository auditLogRepository,
                            ClientIpResolver clientIpResolver) {
        this.loginActivityRepository = loginActivityRepository;
        this.auditLogRepository = auditLogRepository;
        this.clientIpResolver = clientIpResolver;
    }

    @Transactional
    public void recordLogin(UUID userId, String email, String eventType, boolean success, String failureReason, HttpServletRequest request) {
        LoginActivity activity = new LoginActivity();
        activity.setUserId(userId);
        activity.setEmail(email == null ? "" : email.toLowerCase());
        activity.setEventType(eventType);
        activity.setSuccess(success);
        activity.setFailureReason(failureReason);
        if (request != null) {
            activity.setIpAddress(clientIpResolver.resolve(request));
            activity.setUserAgent(trim(request.getHeader("User-Agent"), 512));
        }
        loginActivityRepository.save(activity);
    }

    @Transactional
    public void audit(UUID actorUserId, String actorEmail, String action, String entityType, String entityId, Map<String, Object> details, HttpServletRequest request) {
        AuditLog log = new AuditLog();
        log.setActorUserId(actorUserId);
        log.setActorEmail(actorEmail);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details);
        if (request != null) {
            log.setIpAddress(clientIpResolver.resolve(request));
            log.setUserAgent(trim(request.getHeader("User-Agent"), 512));
        }
        auditLogRepository.save(log);
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }
}
