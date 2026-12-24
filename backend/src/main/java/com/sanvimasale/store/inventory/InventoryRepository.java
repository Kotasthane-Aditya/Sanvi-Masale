package com.sanvimasale.store.inventory;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Stock changes are single conditional UPDATE statements, so concurrent orders cannot oversell.
 * Callers provide the transaction.
 */
@Repository
public class InventoryRepository {

    private static final String SELECT_ROWS = """
            SELECT v.id, v.sku, p.name, v.title,
                   (SELECT i.url FROM product_images i WHERE i.product_id = p.id
                    ORDER BY i.sort_order, i.created_at LIMIT 1) AS image_url,
                   COALESCE(s.on_hand, 0) AS on_hand,
                   COALESCE(s.reserved, 0) AS reserved,
                   COALESCE(s.reorder_level, 10) AS reorder_level
            FROM product_variants v
            JOIN products p ON p.id = v.product_id
            LEFT JOIN inventory s ON s.variant_id = v.id
            WHERE v.deleted_at IS NULL AND p.deleted_at IS NULL
            ORDER BY p.name, v.sku
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public InventoryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<InventoryRow> findAll() {
        return jdbc.query(SELECT_ROWS, (rs, n) -> {
            int onHand = rs.getInt("on_hand");
            int reserved = rs.getInt("reserved");
            int reorder = rs.getInt("reorder_level");
            return new InventoryRow(rs.getObject("id", UUID.class), rs.getString("sku"), rs.getString("name"),
                    rs.getString("title"), rs.getString("image_url"), onHand, reserved, onHand - reserved,
                    reorder, onHand - reserved <= reorder);
        });
    }

    /** Sellable quantity per variant; variants without a stock record are reported as zero. */
    public Map<UUID, Integer> available(Collection<UUID> variantIds) {
        Map<UUID, Integer> result = new HashMap<>();
        if (variantIds.isEmpty()) return result;
        variantIds.forEach(id -> result.put(id, 0));
        jdbc.query("SELECT variant_id, on_hand - reserved AS available FROM inventory WHERE variant_id IN (:ids)",
                new MapSqlParameterSource("ids", variantIds),
                rs -> { result.put(rs.getObject("variant_id", UUID.class), rs.getInt("available")); });
        return result;
    }

    public boolean variantExists(UUID variantId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM product_variants WHERE id = :id AND deleted_at IS NULL)",
                new MapSqlParameterSource("id", variantId), Boolean.class));
    }

    public boolean reserve(UUID variantId, int quantity) {
        return jdbc.update("""
                UPDATE inventory SET reserved = reserved + :qty, updated_at = NOW()
                WHERE variant_id = :id AND on_hand - reserved >= :qty
                """, params(variantId, quantity)) == 1;
    }

    /** Releases a reservation. Orders placed before stock tracking existed have nothing to release. */
    public boolean release(UUID variantId, int quantity) {
        return jdbc.update("""
                UPDATE inventory SET reserved = reserved - :qty, updated_at = NOW()
                WHERE variant_id = :id AND reserved >= :qty
                """, params(variantId, quantity)) == 1;
    }

    public boolean dispatch(UUID variantId, int quantity) {
        return jdbc.update("""
                UPDATE inventory SET on_hand = on_hand - :qty, reserved = reserved - :qty, updated_at = NOW()
                WHERE variant_id = :id AND reserved >= :qty AND on_hand >= :qty
                """, params(variantId, quantity)) == 1;
    }

    public void receive(UUID variantId, int quantity) {
        jdbc.update("""
                INSERT INTO inventory (variant_id, on_hand) VALUES (:id, :qty)
                ON CONFLICT (variant_id) DO UPDATE SET on_hand = inventory.on_hand + :qty, updated_at = NOW()
                """, params(variantId, quantity));
    }

    /** Sets the counted stock. Returns false when the count is below what open orders have reserved. */
    public boolean setStock(UUID variantId, int onHand, int reorderLevel) {
        jdbc.update("INSERT INTO inventory (variant_id) VALUES (:id) ON CONFLICT (variant_id) DO NOTHING",
                new MapSqlParameterSource("id", variantId));
        return jdbc.update("""
                UPDATE inventory SET on_hand = :qty, reorder_level = :reorder, updated_at = NOW()
                WHERE variant_id = :id AND reserved <= :qty
                """, params(variantId, onHand).addValue("reorder", reorderLevel)) == 1;
    }

    public void recordMovement(UUID variantId, String type, int quantity, UUID orderId, String note, UUID actorId) {
        jdbc.update("""
                INSERT INTO stock_movements (variant_id, movement_type, quantity, order_id, note, actor_id)
                VALUES (:id, :type, :qty, :orderId, :note, :actorId)
                """, params(variantId, quantity).addValue("type", type).addValue("orderId", orderId)
                .addValue("note", note).addValue("actorId", actorId));
    }

    private MapSqlParameterSource params(UUID variantId, int quantity) {
        return new MapSqlParameterSource("id", variantId).addValue("qty", quantity);
    }
}
