package com.sanvimasale.store.fulfilment;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Warehouse staff only see orders the store has confirmed. */
@RestController
@RequestMapping("/api/v1/warehouse/orders")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'WAREHOUSE_ASSOCIATE')")
public class WarehouseOrderController {

    private static final List<String> VISIBLE = List.of("CONFIRMED", "PICKING", "PACKED", "DISPATCHED", "DELIVERED");

    public record DispatchRequest(@NotBlank @Size(max = 80) String courierName,
                                  @Size(max = 80) String trackingNumber) {}

    private final OrderWorkflowService workflow;

    public WarehouseOrderController(OrderWorkflowService workflow) {
        this.workflow = workflow;
    }

    @GetMapping
    public List<StaffOrderResponse> list() {
        return workflow.list(VISIBLE);
    }

    @PostMapping("/{orderNumber}/start-picking")
    public StaffOrderResponse startPicking(@PathVariable String orderNumber,
                                           @AuthenticationPrincipal AuthUserPrincipal principal,
                                           HttpServletRequest request) {
        return move(orderNumber, OrderAction.START_PICKING, principal, request);
    }

    @PostMapping("/{orderNumber}/pack")
    public StaffOrderResponse pack(@PathVariable String orderNumber,
                                   @AuthenticationPrincipal AuthUserPrincipal principal, HttpServletRequest request) {
        return move(orderNumber, OrderAction.PACK, principal, request);
    }

    @PostMapping("/{orderNumber}/dispatch")
    public StaffOrderResponse dispatch(@PathVariable String orderNumber, @Valid @RequestBody DispatchRequest body,
                                       @AuthenticationPrincipal AuthUserPrincipal principal,
                                       HttpServletRequest request) {
        String tracking = body.trackingNumber() == null || body.trackingNumber().isBlank()
                ? null : body.trackingNumber().trim();
        return workflow.apply(orderNumber, OrderAction.DISPATCH, principal, "WAREHOUSE", null,
                body.courierName().trim(), tracking, request);
    }

    @PostMapping("/{orderNumber}/deliver")
    public StaffOrderResponse deliver(@PathVariable String orderNumber,
                                      @AuthenticationPrincipal AuthUserPrincipal principal,
                                      HttpServletRequest request) {
        return move(orderNumber, OrderAction.DELIVER, principal, request);
    }

    private StaffOrderResponse move(String orderNumber, OrderAction action, AuthUserPrincipal principal,
                                    HttpServletRequest request) {
        return workflow.apply(orderNumber, action, principal, "WAREHOUSE", null, null, null, request);
    }
}
