package com.sanvimasale.store.fulfilment;

import com.sanvimasale.store.inventory.InventoryRepository;
import com.sanvimasale.store.inventory.InventoryRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS')")
public class AdminDashboardController {

    public record TopProduct(String name, long quantity, BigDecimal sales) {}

    public record Dashboard(BigDecimal orderValue, BigDecimal collected, long totalOrders, long customers,
                            long activeProducts, Map<String, Long> ordersByStatus,
                            List<TopProduct> topProducts, List<InventoryRow> lowStock) {}

    public record CustomerSummary(String name, String email, long orders, BigDecimal orderValue) {}

    private static final String IS_CUSTOMER = """
            u.deleted_at IS NULL AND NOT EXISTS (
                SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE ur.user_id = u.id AND r.code <> 'CUSTOMER')
            """;

    private final JdbcTemplate jdbc;
    private final InventoryRepository inventory;

    public AdminDashboardController(JdbcTemplate jdbc, InventoryRepository inventory) {
        this.jdbc = jdbc;
        this.inventory = inventory;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) AS n FROM orders GROUP BY status",
                rs -> { byStatus.put(rs.getString("status"), rs.getLong("n")); });
        List<TopProduct> top = jdbc.query("""
                SELECT i.name_snapshot, SUM(i.quantity) AS qty, SUM(i.line_total) AS sales
                FROM order_items i JOIN orders o ON o.id = i.order_id
                WHERE o.status <> 'CANCELLED'
                GROUP BY i.name_snapshot ORDER BY qty DESC, i.name_snapshot LIMIT 5
                """, (rs, n) -> new TopProduct(rs.getString(1), rs.getLong(2), rs.getBigDecimal(3)));
        return new Dashboard(
                jdbc.queryForObject("SELECT COALESCE(SUM(grand_total), 0) FROM orders WHERE status <> 'CANCELLED'", BigDecimal.class),
                jdbc.queryForObject("SELECT COALESCE(SUM(grand_total), 0) FROM orders WHERE payment_status = 'PAID'", BigDecimal.class),
                byStatus.values().stream().mapToLong(Long::longValue).sum(),
                jdbc.queryForObject("SELECT COUNT(*) FROM users u WHERE " + IS_CUSTOMER, Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE deleted_at IS NULL AND status = 'ACTIVE'", Long.class),
                byStatus, top, inventory.findAll().stream().filter(InventoryRow::lowStock).toList());
    }

    @GetMapping("/customers")
    public List<CustomerSummary> customers() {
        return jdbc.query("""
                SELECT TRIM(COALESCE(u.first_name, '') || ' ' || COALESCE(u.last_name, '')) AS name, u.email,
                       COUNT(o.id) AS orders, COALESCE(SUM(o.grand_total), 0) AS value
                FROM users u LEFT JOIN orders o ON o.customer_id = u.id AND o.status <> 'CANCELLED'
                WHERE %s
                GROUP BY u.id ORDER BY value DESC, u.created_at DESC LIMIT 200
                """.formatted(IS_CUSTOMER),
                (rs, n) -> new CustomerSummary(rs.getString("name"), rs.getString("email"),
                        rs.getLong("orders"), rs.getBigDecimal("value")));
    }
}
