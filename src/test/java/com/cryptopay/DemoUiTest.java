package com.cryptopay;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Both pages are plain static files (no API key needed to load them) that call only /api/v1. */
@AutoConfigureMockMvc
class DemoUiTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void uiIsServedAndUsesThePublicApi() throws Exception {
        mvc.perform(get("/ui")).andExpect(redirectedUrl("/ui/index.html"));
        mvc.perform(get("/ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("fetch('/api/v1'")))
                .andExpect(content().string(containsString("Idempotency-Key")));
    }

    @Test
    void walletIsServedAndUsesThePublicApi() throws Exception {
        mvc.perform(get("/wallet")).andExpect(redirectedUrl("/wallet/index.html"));
        mvc.perform(get("/wallet/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("fetch('/api/v1'")))
                .andExpect(content().string(containsString("Idempotency-Key")));
    }
}
