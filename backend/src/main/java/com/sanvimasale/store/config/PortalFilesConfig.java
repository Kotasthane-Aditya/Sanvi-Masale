package com.sanvimasale.store.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Serves the three portals: the shop at /, then /admin and /warehouse. The Dockerfile at the
 * repository root builds them into static/. In development they run on their own ports instead,
 * and static/ holds only the product images.
 */
@Configuration
public class PortalFilesConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Build files carry a fingerprint in their name, so a browser may keep them.
        for (String portal : List.of("", "/admin", "/warehouse")) {
            registry.addResourceHandler(portal + "/_next/static/**")
                    .addResourceLocations("classpath:/static" + portal + "/_next/static/")
                    .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        }
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new PageResolver());
    }

    /** Page addresses have no extension: /cart is cart.html and /admin is admin/index.html. */
    private static final class PageResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            String page = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
            List<String> candidates = new ArrayList<>(List.of(page, page + ".html", page + "/index.html"));
            // In the background Next.js asks for admin.txt, but writes it as admin/index.txt.
            if (page.endsWith(".txt")) {
                candidates.add(page.substring(0, page.length() - 4) + "/index.txt");
            }
            for (String candidate : candidates) {
                Resource found = super.getResource(candidate, location);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
    }
}
