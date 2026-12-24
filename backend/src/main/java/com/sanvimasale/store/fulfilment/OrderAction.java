package com.sanvimasale.store.fulfilment;

import java.util.Set;

/** The only allowed order status transitions. */
public enum OrderAction {
    CONFIRM("CONFIRMED", Set.of("PLACED"), "Order confirmed"),
    START_PICKING("PICKING", Set.of("CONFIRMED"), "Picking started"),
    PACK("PACKED", Set.of("PICKING"), "Order packed"),
    DISPATCH("DISPATCHED", Set.of("PACKED"), "Handed to courier"),
    DELIVER("DELIVERED", Set.of("DISPATCHED"), "Delivered to customer"),
    CANCEL("CANCELLED", Set.of("PLACED", "CONFIRMED", "PICKING", "PACKED"), "Order cancelled");

    private final String target;
    private final Set<String> from;
    private final String description;

    OrderAction(String target, Set<String> from, String description) {
        this.target = target;
        this.from = from;
        this.description = description;
    }

    public String target() { return target; }
    public String description() { return description; }
    public boolean allowedFrom(String status) { return from.contains(status); }
}
