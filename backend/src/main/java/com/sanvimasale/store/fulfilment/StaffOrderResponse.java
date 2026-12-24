package com.sanvimasale.store.fulfilment;

import com.sanvimasale.store.checkout.dto.OrderResponse;

public record StaffOrderResponse(String customerName, String customerEmail, OrderResponse order) {}
