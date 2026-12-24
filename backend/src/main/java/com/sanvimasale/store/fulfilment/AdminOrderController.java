package com.sanvimasale.store.fulfilment;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS')")
public class AdminOrderController {

    public record CancelRequest(@Size(max = 255) String reason) {}

    private final OrderWorkflowService workflow;

    public AdminOrderController(OrderWorkflowService workflow) {
        this.workflow = workflow;
    }

    @GetMapping
    public List<StaffOrderResponse> list(@RequestParam(required = false) List<String> status) {
        return workflow.list(status);
    }

    @GetMapping("/{orderNumber}")
    public StaffOrderResponse get(@PathVariable String orderNumber) {
        return workflow.get(orderNumber);
    }

    @PostMapping("/{orderNumber}/confirm")
    public StaffOrderResponse confirm(@PathVariable String orderNumber,
                                      @AuthenticationPrincipal AuthUserPrincipal principal,
                                      HttpServletRequest request) {
        return workflow.apply(orderNumber, OrderAction.CONFIRM, principal, "ADMIN", null, null, null, request);
    }

    @PostMapping("/{orderNumber}/cancel")
    public StaffOrderResponse cancel(@PathVariable String orderNumber, @Valid @RequestBody CancelRequest body,
                                     @AuthenticationPrincipal AuthUserPrincipal principal,
                                     HttpServletRequest request) {
        return workflow.apply(orderNumber, OrderAction.CANCEL, principal, "ADMIN", body.reason(), null, null, request);
    }
}
