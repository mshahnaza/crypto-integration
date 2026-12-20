package com.cryptopay.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptopay.e2e.pages.DemoConsolePage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Demo console: cases that the wallet does not let a user do")
class DemoConsoleFlowTest extends BrowserTest {

    private DemoConsolePage console;

    @BeforeEach
    void openConsole() {
        console = new DemoConsolePage(driver).open(BASE_URL);
    }

    @Test
    @DisplayName("TC-08 Client has no wallet: the flow stops at the first check")
    void noWallet() {
        console.useKey(API_KEY).runScenario("no-wallet");

        console.waitForHttpStatus(422);
        assertThat(console.passedSteps("WALLET_NOT_FOUND"))
                .containsExactly("CREATED", "CLIENT_CHECKING", "WALLET_NOT_FOUND");
    }

    @Test
    @DisplayName("TC-09 Unknown client: the flow stops at the first check")
    void unknownClient() {
        console.useKey(API_KEY).runScenario("unknown-client");

        console.waitForHttpStatus(422);
        assertThat(console.passedSteps("CLIENT_NOT_FOUND"))
                .containsExactly("CREATED", "CLIENT_CHECKING", "CLIENT_NOT_FOUND");
    }

    @Test
    @DisplayName("TC-10 Repeated request returns the same payment")
    void repeatedRequest() {
        console.useKey(API_KEY).runScenario("success");
        console.waitForField("Idempotent-Replayed", "false");
        String first = console.field("Payment");

        console.runScenario("repeat");

        console.waitForField("Idempotent-Replayed", "true");
        assertThat(console.field("Payment")).isEqualTo(first);
    }

    @Test
    @DisplayName("TC-11 Same key with another amount is rejected")
    void sameKeyOtherAmount() {
        console.useKey(API_KEY).runScenario("success");
        console.waitForHttpStatus(202);

        console.runScenario("conflict");

        console.waitForHttpStatus(409);
        assertThat(console.field("message")).isEqualTo("DUPLICATE_REQUEST");
    }

    @Test
    @DisplayName("TC-12 Request without the API key is rejected")
    void noApiKey() {
        console.runScenario("no-key");

        console.waitForHttpStatus(401);
        assertThat(console.field("message")).isEqualTo("UNAUTHORIZED");
    }
}
