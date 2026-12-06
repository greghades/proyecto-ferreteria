package com.ferreteriavm.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FerreteriaVmApplication {

    public static void main(String[] args) {
        SpringApplication.run(FerreteriaVmApplication.class, args);
    }
}
