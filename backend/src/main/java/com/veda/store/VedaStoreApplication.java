package com.veda.store;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VedaStoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(VedaStoreApplication.class, args);
    }
}
