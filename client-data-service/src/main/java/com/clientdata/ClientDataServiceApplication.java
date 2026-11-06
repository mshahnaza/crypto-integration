package com.clientdata;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Client data service: the external system that knows who a client is (name, e-mail, status).
 * The payment service asks it in step 2 of a charge. It runs as its own process with its own data.
 */
@SpringBootApplication
public class ClientDataServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClientDataServiceApplication.class, args);
    }
}
