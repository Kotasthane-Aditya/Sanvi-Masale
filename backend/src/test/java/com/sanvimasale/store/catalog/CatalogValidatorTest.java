package com.sanvimasale.store.catalog;

import com.sanvimasale.store.catalog.exception.CatalogException;
import com.sanvimasale.store.catalog.service.CatalogValidator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogValidatorTest {

    private final CatalogValidator validator = new CatalogValidator();

    @Test
    void acceptsOnlyHttpsImageUrlsWithPublicHostname() {
        validator.httpsImageUrl("https://cdn.example.com/images/sanvi-sofa.jpg?v=2");
        for (String invalid : new String[]{
                "http://example.com/a.jpg",
                "javascript:alert(1)",
                "https://user:pass@example.com/a.jpg",
                "https://localhost/a.jpg",
                "https://example.com/a.jpg#frag",
                "https:///a.jpg",
                "not-a-url",
                "https://example.com/a\nb.jpg"
        }) {
            assertThatThrownBy(() -> validator.httpsImageUrl(invalid))
                    .as("should reject %s", invalid)
                    .isInstanceOf(CatalogException.class);
        }
    }

    @Test
    void generatesSlugAndEnforcesHsnAndPrices() {
        assertThat(validator.slug(null, "Sanvi Wooden Chair!", 220)).isEqualTo("sanvi-wooden-chair");
        assertThatThrownBy(() -> validator.slug("Bad_Slug", "Name", 220))
                .isInstanceOf(CatalogException.class);
        assertThatThrownBy(() -> validator.hsn(new BigDecimal("18"), null))
                .isInstanceOf(CatalogException.class);
        validator.hsn(new BigDecimal("18"), "940360");
        assertThatThrownBy(() -> validator.prices(new BigDecimal("100"), new BigDecimal("120"), "INR"))
                .isInstanceOf(CatalogException.class);
        assertThatThrownBy(() -> validator.sanitizeSpecifications(Map.of("color", "x".repeat(600))))
                .isInstanceOf(CatalogException.class);
        assertThatThrownBy(() -> validator.sanitizeAttributes(Map.of("size", "x".repeat(200))))
                .isInstanceOf(CatalogException.class);
    }
}
