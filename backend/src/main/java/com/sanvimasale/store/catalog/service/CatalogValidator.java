package com.sanvimasale.store.catalog.service;

import com.sanvimasale.store.catalog.exception.CatalogException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class CatalogValidator {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private static final Pattern HSN = Pattern.compile("^[0-9]{4,8}$");
    private static final Pattern LOCAL_IMAGE = Pattern.compile("^/media/(products|uploads)/[A-Za-z0-9-]+\\.(png|jpg|webp)$");
    private static final Pattern SKU = Pattern.compile("^[A-Z0-9][A-Z0-9._-]{2,63}$");

    public String slug(String requested, String name, int maxLength) {
        String candidate = requested == null || requested.isBlank() ? slugify(name) : requested.trim().toLowerCase(Locale.ROOT);
        if (!SLUG.matcher(candidate).matches() || candidate.length() > maxLength) {
            throw badRequest("slug", "Use lowercase letters, numbers and single hyphens only.");
        }
        return candidate;
    }

    public void hsn(BigDecimal gstRate, String hsnCode) {
        if (hsnCode != null && !HSN.matcher(hsnCode).matches()) {
            throw badRequest("hsnCode", "HSN code must be 4 to 8 digits.");
        }
        if (gstRate != null && gstRate.compareTo(BigDecimal.ZERO) > 0 && (hsnCode == null || hsnCode.isBlank())) {
            throw badRequest("hsnCode", "HSN code is required when GST rate is greater than zero.");
        }
    }

    public void prices(BigDecimal mrp, BigDecimal sellingPrice, String currency) {
        if (mrp == null || mrp.compareTo(BigDecimal.ZERO) <= 0) {
            throw badRequest("mrp", "MRP must be greater than zero.");
        }
        if (sellingPrice == null || sellingPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw badRequest("sellingPrice", "Selling price must be greater than zero.");
        }
        if (sellingPrice.compareTo(mrp) > 0) {
            throw badRequest("sellingPrice", "Selling price cannot exceed MRP.");
        }
        if (currency != null && !"INR".equalsIgnoreCase(currency)) {
            throw badRequest("currency", "Only INR is supported.");
        }
    }

    public void sku(String sku) {
        if (sku == null || !SKU.matcher(sku).matches()) {
            throw badRequest("sku", "SKU must start with an uppercase letter or digit and use 3-64 uppercase letters, digits, dots, underscores or hyphens.");
        }
    }

    /** Accepts images this API serves itself, or a public HTTPS URL. */
    public void imageUrl(String url) {
        if (url != null && LOCAL_IMAGE.matcher(url).matches()) {
            return;
        }
        httpsImageUrl(url);
    }

    public void httpsImageUrl(String url) {
        if (url == null || url.isBlank() || url.length() > 1024) {
            throw badRequest("url", "A valid HTTPS image URL is required.");
        }
        if (url.chars().anyMatch(Character::isISOControl)) {
            throw badRequest("url", "Image URL contains invalid characters.");
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw badRequest("url", "Image URL is malformed.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || !uri.getHost().contains(".")
                || uri.getUserInfo() != null
                || uri.getRawFragment() != null) {
            throw badRequest("url", "Image URL must be an HTTPS URL with a public hostname and no credentials or fragment.");
        }
    }

    public void version(int expected, int actual) {
        if (expected != actual) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict",
                    "This record was updated by another request. Reload and try again.");
        }
    }

    public void notFound(String entity, UUID id) {
        throw new CatalogException(HttpStatus.NOT_FOUND, "Not Found", entity + " not found: " + id);
    }

    public Map<String, Object> sanitizeSpecifications(Map<String, Object> specifications) {
        if (specifications == null || specifications.isEmpty()) return Map.of();
        if (specifications.size() > 50) {
            throw badRequest("specifications", "At most 50 specification keys are allowed.");
        }
        Map<String, Object> clean = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : specifications.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.length() > 64 || !key.matches("^[A-Za-z0-9 _.-]+$")) {
                throw badRequest("specifications", "Specification keys must be 1-64 safe characters.");
            }
            Object value = entry.getValue();
            if (value == null) continue;
            if (value instanceof String text) {
                if (text.length() > 500) throw badRequest("specifications", "Specification values must be at most 500 characters.");
                clean.put(key, text);
            } else if (value instanceof Number || value instanceof Boolean) {
                clean.put(key, value);
            } else {
                throw badRequest("specifications", "Specification values must be strings, numbers or booleans.");
            }
        }
        return clean;
    }

    public Map<String, String> sanitizeAttributes(Map<String, String> attributes) {
        if (attributes == null || attributes.isEmpty()) return Map.of();
        if (attributes.size() > 20) {
            throw badRequest("attributes", "At most 20 variant attributes are allowed.");
        }
        Map<String, String> clean = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : attributes.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || key.length() > 40 || !key.matches("^[A-Za-z0-9 _.-]+$")
                    || value == null || value.length() > 120) {
                throw badRequest("attributes", "Invalid variant attribute key or value.");
            }
            clean.put(key, value);
        }
        return clean;
    }

    public CatalogException badRequest(String field, String message) {
        return new CatalogException(HttpStatus.BAD_REQUEST, "Validation Failed",
                "One or more validation fields are invalid.", Map.of(field, message));
    }

    private String slugify(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (normalized.isEmpty()) {
            throw badRequest("slug", "Provide a slug or a name containing letters or numbers.");
        }
        return normalized;
    }
}
