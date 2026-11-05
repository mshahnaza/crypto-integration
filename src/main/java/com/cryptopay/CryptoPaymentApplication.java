package com.cryptopay;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CryptoPaymentApplication {

    public static void main(String[] args) {
        SpringApplication.run(CryptoPaymentApplication.class, args);
    }
}
