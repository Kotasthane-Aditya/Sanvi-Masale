package com.veda.store.fulfilment;

import com.veda.store.checkout.dto.OrderResponse;

public record StaffOrderResponse(String customerName, String customerEmail, OrderResponse order) {}
