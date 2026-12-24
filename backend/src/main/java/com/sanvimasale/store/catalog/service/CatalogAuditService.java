package com.sanvimasale.store.catalog.service;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.auth.service.AuthAuditService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class CatalogAuditService {

    private final AuthAuditService authAuditService;

    public CatalogAuditService(AuthAuditService authAuditService) {
        this.authAuditService = authAuditService;
    }

    public void audit(AuthUserPrincipal principal, String action, String entityType, String entityId,
                      Map<String, Object> details, HttpServletRequest request) {
        authAuditService.audit(
                principal == null ? null : principal.id(),
                principal == null ? null : principal.email(),
                action, entityType, entityId, details, request);
    }
}
