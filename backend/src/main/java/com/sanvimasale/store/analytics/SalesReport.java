package com.sanvimasale.store.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Sales analysis for one date range. "Sales" means the total of orders placed in the range that
 * were not cancelled, including delivery charges. Product, category and pack figures exclude delivery.
 */
public record SalesReport(
        LocalDate from, LocalDate to, LocalDate compareFrom, LocalDate compareTo, Granularity granularity,
        LocalDate firstOrderDate, long sampleOrders,
        Summary summary, Summary previous,
        List<Point> series, List<Point> previousSeries,
        List<ProductRow> products, List<PackRow> variants, List<Slice> packSizes,
        List<CityRow> cities, List<TimeCell> weekdayHour, List<StatusRow> statuses,
        List<CustomerRow> topCustomers, List<Slice> orderFrequency) {

    public record Summary(BigDecimal sales, long orders, long units, BigDecimal averageOrderValue,
                          long customers, long newCustomers, long returningCustomers, long repeatCustomers,
                          long cancelledOrders, BigDecimal cancelledValue, BigDecimal collected, BigDecimal pending,
                          BigDecimal deliveryFees, BigDecimal gst, BigDecimal discount, Double hoursToDeliver) {}

    /** One bucket of a time series. {@code partial} marks buckets cut short by the range or by today. */
    public record Point(LocalDate start, boolean partial, BigDecimal sales, long orders, long units,
                        long customers, long newCustomers, long cancelledOrders, BigDecimal collected,
                        Map<String, BigDecimal> categories) {}

    public record ProductRow(UUID productId, String name, String category, long units, BigDecimal sales,
                             long previousUnits, BigDecimal previousSales) {}

    /** One sellable pack, with how long its stock lasts at the rate of the last 30 days. */
    public record PackRow(UUID variantId, String sku, String product, String pack, long units, BigDecimal sales,
                          long available, long unitsLast30Days, Integer daysOfStockLeft) {}

    public record Slice(String label, long count, BigDecimal sales) {}

    public record CityRow(String city, long orders, long customers, BigDecimal sales) {}

    /** Weekday is ISO (1 = Monday). */
    public record TimeCell(int weekday, int hour, long orders, BigDecimal sales) {}

    public record StatusRow(String status, long orders, BigDecimal value) {}

    public record CustomerRow(String name, String email, long orders, BigDecimal sales, LocalDate lastOrder) {}
}
