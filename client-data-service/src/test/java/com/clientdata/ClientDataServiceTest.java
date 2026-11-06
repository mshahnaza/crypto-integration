package com.clientdata;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "service.api-key=test-key")
@AutoConfigureMockMvc
class ClientDataServiceTest {

    @Autowired
    MockMvc mvc;

    @Test
    void returnsKnownClients() throws Exception {
        mvc.perform(get("/clients/alice").header("X-Service-Key", "test-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Alice Smith"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/clients/dave").header("X-Service-Key", "test-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"));
    }

    @Test
    void unknownClientIsNotFound() throws Exception {
        mvc.perform(get("/clients/nobody").header("X-Service-Key", "test-key"))
                .andExpect(status().isNotFound());
    }

    @Test
    void callerWithoutTheRightKeyIsRejected() throws Exception {
        mvc.perform(get("/clients/alice")).andExpect(status().isUnauthorized());
        mvc.perform(get("/clients/alice").header("X-Service-Key", "wrong")).andExpect(status().isUnauthorized());
    }

    @Test
    void healthIsOpen() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
