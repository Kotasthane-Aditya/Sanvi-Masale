package com.sanvimasale.store.analytics;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SalesAnalyticsService {

    private static final int MAX_POINTS = 1200;
    private static final String VALID = "o.status <> 'CANCELLED'";
    private static final String IN_RANGE = "o.placed_at >= :start AND o.placed_at < :end";
    /** Each customer's first order that was not cancelled, which separates new from returning buyers. */
    private static final String FIRSTS = """
            WITH firsts AS (
                SELECT customer_id, MIN(placed_at) AS first_at FROM orders WHERE status <> 'CANCELLED' GROUP BY customer_id)
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ZoneId zone;

    public SalesAnalyticsService(NamedParameterJdbcTemplate jdbc,
                                 @Value("${app.analytics.zone:Asia/Kolkata}") String zone) {
        this.jdbc = jdbc;
        this.zone = ZoneId.of(zone);
    }

    // Repeatable read: every figure in one report comes from the same snapshot, so totals agree.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SalesReport report(LocalDate from, LocalDate to, LocalDate compareFrom, LocalDate compareTo,
                              Granularity granularity) {
        LocalDate today = LocalDate.now(zone);
        LocalDate firstOrder = jdbc.query("SELECT (MIN(placed_at) AT TIME ZONE :zone)::date AS d FROM orders",
                new MapSqlParameterSource("zone", zone.getId()),
                rs -> rs.next() ? rs.getObject("d", LocalDate.class) : null);
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : firstOrder != null && !firstOrder.isAfter(end) ? firstOrder : end;
        if (start.isAfter(end)) {
            throw badRequest("The start date is after the end date.");
        }
        boolean compare = compareFrom != null && compareTo != null;
        if (compare && compareFrom.isAfter(compareTo)) {
            throw badRequest("The comparison start date is after its end date.");
        }

        MapSqlParameterSource range = range(start, end);
        // With no comparison, an empty range yields zeros for the "previous" columns.
        MapSqlParameterSource earlier = compare ? range(compareFrom, compareTo) : range(start, start.minusDays(1));

        return new SalesReport(start, end, compare ? compareFrom : null, compare ? compareTo : null, granularity,
                firstOrder,
                count("SELECT COUNT(*) FROM orders o WHERE " + IN_RANGE + " AND o.order_number LIKE 'SAMPLE-%'", range),
                summary(range), compare ? summary(earlier) : null,
                series(start, end, today, granularity, range),
                compare ? series(compareFrom, compareTo, today, granularity, earlier) : List.of(),
                products(range, earlier), packs(range, today), packSizes(range), cities(range), times(range),
                statuses(range), topCustomers(range), frequency(range));
    }

    private MapSqlParameterSource range(LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("zone", zone.getId())
                .addValue("start", from.atStartOfDay(zone).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC))
                .addValue("end", to.plusDays(1).atStartOfDay(zone).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC));
    }

    private long count(String sql, MapSqlParameterSource params) {
        Long value = jdbc.queryForObject(sql, params, Long.class);
        return value == null ? 0 : value;
    }

    private SalesReport.Summary summary(MapSqlParameterSource params) {
        long units = count("SELECT COALESCE(SUM(i.quantity), 0) FROM order_items i JOIN orders o ON o.id = i.order_id WHERE "
                + IN_RANGE + " AND " + VALID, params);
        long repeat = count("SELECT COUNT(*) FROM (SELECT o.customer_id FROM orders o WHERE " + IN_RANGE + " AND " + VALID
                + " GROUP BY o.customer_id HAVING COUNT(*) > 1) r", params);
        Double hours = jdbc.queryForObject("""
                SELECT AVG(EXTRACT(EPOCH FROM (h.created_at - o.placed_at)) / 3600.0)
                FROM orders o JOIN order_status_history h ON h.order_id = o.id AND h.to_status = 'DELIVERED'
                WHERE %s""".formatted(IN_RANGE), params, Double.class);
        return jdbc.queryForObject(FIRSTS + """
                SELECT COALESCE(SUM(o.grand_total) FILTER (WHERE %1$s), 0) AS sales,
                       COUNT(*) FILTER (WHERE %1$s) AS orders,
                       COUNT(DISTINCT o.customer_id) FILTER (WHERE %1$s) AS customers,
                       COUNT(DISTINCT o.customer_id) FILTER (WHERE %1$s AND f.first_at >= :start) AS new_customers,
                       COUNT(*) FILTER (WHERE o.status = 'CANCELLED') AS cancelled,
                       COALESCE(SUM(o.grand_total) FILTER (WHERE o.status = 'CANCELLED'), 0) AS cancelled_value,
                       COALESCE(SUM(o.grand_total) FILTER (WHERE %1$s AND o.payment_status = 'PAID'), 0) AS collected,
                       COALESCE(SUM(o.shipping_total) FILTER (WHERE %1$s), 0) AS delivery,
                       COALESCE(SUM(o.tax_total) FILTER (WHERE %1$s), 0) AS gst,
                       COALESCE(SUM(o.discount_total) FILTER (WHERE %1$s), 0) AS discount
                FROM orders o LEFT JOIN firsts f ON f.customer_id = o.customer_id
                WHERE %2$s""".formatted(VALID, IN_RANGE), params, (rs, n) -> {
            BigDecimal sales = rs.getBigDecimal("sales");
            long orders = rs.getLong("orders");
            long customers = rs.getLong("customers");
            long fresh = rs.getLong("new_customers");
            return new SalesReport.Summary(sales, orders, units,
                    orders == 0 ? BigDecimal.ZERO : sales.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP),
                    customers, fresh, customers - fresh, repeat,
                    rs.getLong("cancelled"), rs.getBigDecimal("cancelled_value"),
                    rs.getBigDecimal("collected"), sales.subtract(rs.getBigDecimal("collected")),
                    rs.getBigDecimal("delivery"), rs.getBigDecimal("gst"), rs.getBigDecimal("discount"), hours);
        });
    }

    private List<SalesReport.Point> series(LocalDate from, LocalDate to, LocalDate today, Granularity granularity,
                                           MapSqlParameterSource params) {
        List<LocalDate> starts = new ArrayList<>();
        for (LocalDate day = granularity.startOf(from); !day.isAfter(to); day = granularity.next(day)) {
            starts.add(day);
            if (starts.size() > MAX_POINTS) {
                throw badRequest("Too many points for this range. Choose a longer grouping.");
            }
        }
        // The unit comes from the enum, never from the request text, so it is safe to inline.
        String bucket = "date_trunc('" + granularity.unit() + "', o.placed_at AT TIME ZONE :zone)::date";

        record Units(long units, Map<String, BigDecimal> categories) {}
        Map<LocalDate, Units> items = new HashMap<>();
        jdbc.query("""
                SELECT %s AS bucket, c.name AS category, SUM(i.quantity) AS units, SUM(i.line_total) AS sales
                FROM order_items i JOIN orders o ON o.id = i.order_id
                JOIN products p ON p.id = i.product_id JOIN categories c ON c.id = p.category_id
                WHERE %s AND %s
                GROUP BY 1, 2 ORDER BY 2""".formatted(bucket, IN_RANGE, VALID), params, rs -> {
            LocalDate key = rs.getObject("bucket", LocalDate.class);
            Units current = items.getOrDefault(key, new Units(0, new LinkedHashMap<>()));
            current.categories().put(rs.getString("category"), rs.getBigDecimal("sales"));
            items.put(key, new Units(current.units() + rs.getLong("units"), current.categories()));
        });

        Map<LocalDate, SalesReport.Point> found = new HashMap<>();
        jdbc.query(FIRSTS + """
                SELECT %1$s AS bucket,
                       COALESCE(SUM(o.grand_total) FILTER (WHERE %2$s), 0) AS sales,
                       COUNT(*) FILTER (WHERE %2$s) AS orders,
                       COUNT(DISTINCT o.customer_id) FILTER (WHERE %2$s) AS customers,
                       COUNT(DISTINCT o.customer_id) FILTER (WHERE %2$s AND f.first_at >= :start
                           AND date_trunc('%3$s', f.first_at AT TIME ZONE :zone)::date = %1$s) AS new_customers,
                       COUNT(*) FILTER (WHERE o.status = 'CANCELLED') AS cancelled,
                       COALESCE(SUM(o.grand_total) FILTER (WHERE %2$s AND o.payment_status = 'PAID'), 0) AS collected
                FROM orders o LEFT JOIN firsts f ON f.customer_id = o.customer_id
                WHERE %4$s GROUP BY 1""".formatted(bucket, VALID, granularity.unit(), IN_RANGE), params, rs -> {
            LocalDate key = rs.getObject("bucket", LocalDate.class);
            Units units = items.getOrDefault(key, new Units(0, Map.of()));
            found.put(key, new SalesReport.Point(key, false, rs.getBigDecimal("sales"), rs.getLong("orders"),
                    units.units(), rs.getLong("customers"), rs.getLong("new_customers"), rs.getLong("cancelled"),
                    rs.getBigDecimal("collected"), units.categories()));
        });

        return starts.stream().map(day -> {
            LocalDate last = granularity.next(day).minusDays(1);
            boolean partial = day.isBefore(from) || last.isAfter(to) || (!today.isBefore(day) && !today.isAfter(last));
            SalesReport.Point p = found.get(day);
            return p == null
                    ? new SalesReport.Point(day, partial, BigDecimal.ZERO, 0, 0, 0, 0, 0, BigDecimal.ZERO, Map.of())
                    : new SalesReport.Point(day, partial, p.sales(), p.orders(), p.units(), p.customers(),
                            p.newCustomers(), p.cancelledOrders(), p.collected(), p.categories());
        }).toList();
    }

    /** Every product on sale, including those that sold nothing, so slow movers are visible. */
    private List<SalesReport.ProductRow> products(MapSqlParameterSource range, MapSqlParameterSource earlier) {
        MapSqlParameterSource params = new MapSqlParameterSource(range.getValues())
                .addValue("previousStart", earlier.getValue("start"))
                .addValue("previousEnd", earlier.getValue("end"));
        String previous = "o.placed_at >= :previousStart AND o.placed_at < :previousEnd";
        RowMapper<SalesReport.ProductRow> mapper = (rs, n) -> new SalesReport.ProductRow(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("category"),
                rs.getLong("units"), rs.getBigDecimal("sales"),
                rs.getLong("previous_units"), rs.getBigDecimal("previous_sales"));
        return jdbc.query("""
                SELECT p.id, p.name, c.name AS category,
                       COALESCE(SUM(s.quantity) FILTER (WHERE s.current), 0) AS units,
                       COALESCE(SUM(s.line_total) FILTER (WHERE s.current), 0) AS sales,
                       COALESCE(SUM(s.quantity) FILTER (WHERE s.previous), 0) AS previous_units,
                       COALESCE(SUM(s.line_total) FILTER (WHERE s.previous), 0) AS previous_sales
                FROM products p
                JOIN categories c ON c.id = p.category_id
                LEFT JOIN (
                    SELECT i.product_id, i.quantity, i.line_total,
                           (%1$s) AS current, (%2$s) AS previous
                    FROM order_items i JOIN orders o ON o.id = i.order_id
                    WHERE %3$s AND ((%1$s) OR (%2$s))
                ) s ON s.product_id = p.id
                GROUP BY p.id, p.name, c.name
                HAVING (p.deleted_at IS NULL AND p.status = 'ACTIVE') OR COUNT(s.product_id) > 0
                ORDER BY sales DESC, p.name""".formatted(IN_RANGE, previous, VALID), params, mapper);
    }

    private List<SalesReport.PackRow> packs(MapSqlParameterSource range, LocalDate today) {
        MapSqlParameterSource params = new MapSqlParameterSource(range.getValues())
                .addValue("recent", range(today.minusDays(29), today).getValue("start"));
        return jdbc.query("""
                SELECT v.id, v.sku, p.name, v.title,
                       COALESCE(SUM(i.quantity) FILTER (WHERE %1$s), 0) AS units,
                       COALESCE(SUM(i.line_total) FILTER (WHERE %1$s), 0) AS sales,
                       COALESCE(MAX(s.on_hand - s.reserved), 0) AS available,
                       COALESCE(SUM(i.quantity) FILTER (WHERE o.placed_at >= :recent), 0) AS recent_units
                FROM product_variants v
                JOIN products p ON p.id = v.product_id
                LEFT JOIN inventory s ON s.variant_id = v.id
                LEFT JOIN (order_items i JOIN orders o ON o.id = i.order_id AND %2$s) ON i.variant_id = v.id
                WHERE v.deleted_at IS NULL AND p.deleted_at IS NULL
                GROUP BY v.id, v.sku, p.name, v.title
                ORDER BY sales DESC, p.name, v.title""".formatted(IN_RANGE, VALID), params, (rs, n) -> {
            long available = rs.getLong("available");
            long recent = rs.getLong("recent_units");
            Integer daysLeft = recent == 0 ? null : (int) Math.floor(available * 30.0 / recent);
            return new SalesReport.PackRow(rs.getObject("id", UUID.class), rs.getString("sku"), rs.getString("name"),
                    rs.getString("title"), rs.getLong("units"), rs.getBigDecimal("sales"), available, recent, daysLeft);
        });
    }

    private List<SalesReport.Slice> packSizes(MapSqlParameterSource params) {
        return jdbc.query("""
                SELECT i.variant_title_snapshot AS label, SUM(i.quantity) AS n, SUM(i.line_total) AS sales
                FROM order_items i JOIN orders o ON o.id = i.order_id
                WHERE %s AND %s GROUP BY 1 ORDER BY sales DESC""".formatted(IN_RANGE, VALID), params,
                (rs, n) -> new SalesReport.Slice(rs.getString("label"), rs.getLong("n"), rs.getBigDecimal("sales")));
    }

    private List<SalesReport.CityRow> cities(MapSqlParameterSource params) {
        return jdbc.query("""
                SELECT INITCAP(TRIM(o.shipping_address_snapshot->>'city')) AS city, COUNT(*) AS orders,
                       COUNT(DISTINCT o.customer_id) AS customers, SUM(o.grand_total) AS sales
                FROM orders o WHERE %s AND %s GROUP BY 1 ORDER BY sales DESC LIMIT 50""".formatted(IN_RANGE, VALID), params,
                (rs, n) -> new SalesReport.CityRow(rs.getString("city"), rs.getLong("orders"),
                        rs.getLong("customers"), rs.getBigDecimal("sales")));
    }

    private List<SalesReport.TimeCell> times(MapSqlParameterSource params) {
        return jdbc.query("""
                SELECT EXTRACT(ISODOW FROM o.placed_at AT TIME ZONE :zone)::int AS weekday,
                       EXTRACT(HOUR FROM o.placed_at AT TIME ZONE :zone)::int AS hour,
                       COUNT(*) AS orders, SUM(o.grand_total) AS sales
                FROM orders o WHERE %s AND %s GROUP BY 1, 2 ORDER BY 1, 2""".formatted(IN_RANGE, VALID), params,
                (rs, n) -> new SalesReport.TimeCell(rs.getInt("weekday"), rs.getInt("hour"),
                        rs.getLong("orders"), rs.getBigDecimal("sales")));
    }

    private List<SalesReport.StatusRow> statuses(MapSqlParameterSource params) {
        return jdbc.query("SELECT o.status, COUNT(*) AS orders, SUM(o.grand_total) AS value FROM orders o WHERE "
                        + IN_RANGE + " GROUP BY o.status", params,
                (rs, n) -> new SalesReport.StatusRow(rs.getString("status"), rs.getLong("orders"), rs.getBigDecimal("value")));
    }

    private List<SalesReport.CustomerRow> topCustomers(MapSqlParameterSource params) {
        return jdbc.query("""
                SELECT TRIM(COALESCE(u.first_name, '') || ' ' || COALESCE(u.last_name, '')) AS name, u.email,
                       COUNT(*) AS orders, SUM(o.grand_total) AS sales,
                       (MAX(o.placed_at) AT TIME ZONE :zone)::date AS last_order
                FROM orders o JOIN users u ON u.id = o.customer_id
                WHERE %s AND %s GROUP BY u.id ORDER BY sales DESC LIMIT 20""".formatted(IN_RANGE, VALID), params,
                (rs, n) -> new SalesReport.CustomerRow(rs.getString("name"), rs.getString("email"),
                        rs.getLong("orders"), rs.getBigDecimal("sales"), rs.getObject("last_order", LocalDate.class)));
    }

    private List<SalesReport.Slice> frequency(MapSqlParameterSource params) {
        return jdbc.query("""
                SELECT CASE WHEN n = 1 THEN '1 order' WHEN n = 2 THEN '2 orders' WHEN n <= 5 THEN '3 to 5 orders'
                            WHEN n <= 9 THEN '6 to 9 orders' ELSE '10 or more' END AS label,
                       COUNT(*) AS customers, SUM(value) AS sales
                FROM (SELECT o.customer_id, COUNT(*) AS n, SUM(o.grand_total) AS value
                      FROM orders o WHERE %s AND %s GROUP BY o.customer_id) c
                GROUP BY 1 ORDER BY MIN(n)""".formatted(IN_RANGE, VALID), params,
                (rs, n) -> new SalesReport.Slice(rs.getString("label"), rs.getLong("customers"), rs.getBigDecimal("sales")));
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
