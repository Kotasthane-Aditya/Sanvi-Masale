package com.sanvimasale.store.media;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/** Serves uploaded product images. Bundled product images are served from classpath:/static/media. */
@Configuration
public class MediaConfig implements WebMvcConfigurer {

    private final MediaProperties properties;

    public MediaConfig(MediaProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(properties.uploadDir()).toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/media/uploads/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}
