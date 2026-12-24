package com.sanvimasale.store.analytics;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/analytics")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS')")
public class SalesAnalyticsController {

    private final SalesAnalyticsService analytics;

    public SalesAnalyticsController(SalesAnalyticsService analytics) {
        this.analytics = analytics;
    }

    /** Without {@code from} the report starts at the first order ever placed. */
    @GetMapping("/sales")
    public SalesReport sales(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate compareFrom,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate compareTo,
                             @RequestParam(defaultValue = "MONTH") Granularity granularity) {
        return analytics.report(from, to, compareFrom, compareTo, granularity);
    }
}
