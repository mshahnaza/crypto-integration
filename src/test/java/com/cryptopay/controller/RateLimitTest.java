package com.cryptopay.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cryptopay.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@TestPropertySource(properties = "rate-limit.requests-per-minute=3")
class RateLimitTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void requestsOverTheLimitGet429() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/v1/payments/filter").header("X-API-Key", API_KEY))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/payments/filter").header("X-API-Key", API_KEY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("RATE_LIMITED"));
    }

    @Test
    void healthIsNotLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        }
    }
}
