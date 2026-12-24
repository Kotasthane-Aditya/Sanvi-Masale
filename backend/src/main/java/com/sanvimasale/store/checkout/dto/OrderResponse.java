package com.sanvimasale.store.checkout.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record OrderResponse(
        String orderNumber,
        String status,
        String currency,
        BigDecimal subtotal,
        BigDecimal discountTotal,
        BigDecimal taxTotal,
        BigDecimal shippingTotal,
        BigDecimal grandTotal,
        String shippingMethod,
        String paymentMethod,
        String paymentStatus,
        Map<String, Object> shippingAddress,
        List<OrderItemResponse> items,
        List<OrderStatusHistoryResponse> statusHistory,
        Instant placedAt,
        String courierName,
        String trackingNumber
) {}
