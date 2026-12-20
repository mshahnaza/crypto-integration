package com.cryptopay.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptopay.e2e.pages.WalletPage;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Wallet: the path of a real user")
class WalletFlowTest extends BrowserTest {

    private WalletPage wallet;
    private String order;

    @BeforeEach
    void openWallet() {
        wallet = new WalletPage(driver).open(BASE_URL);
        order = "e2e-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    @DisplayName("TC-01 Successful payment goes through all steps in order")
    void successfulPayment() {
        wallet.signIn(API_KEY, "alice");
        BigDecimal before = wallet.balance();

        wallet.pay("0.001", order);

        wallet.waitForStatus("CONFIRMING");
        assertThat(wallet.passedSteps()).last().isEqualTo("CONFIRMING");
        wallet.waitForBlockchain("SUCCEEDED");
        assertThat(wallet.statusTitle()).isEqualTo("Paid");
        assertThat(wallet.passedSteps())
                .containsExactly(
                        "CREATED",
                        "CLIENT_CHECKING",
                        "CLIENT_DATA_REQUESTED",
                        "BALANCE_CHECKING",
                        "WITHDRAWING",
                        "CONFIRMING",
                        "SUCCEEDED");
        assertThat(wallet.transactionId()).matches("[0-9a-f]{64}");

        wallet.backToHome();
        assertThat(wallet.operations(order)).singleElement().asString().contains("0.001 BTC", "Paid");
        // The network fee is charged on top of the amount and is different every time.
        BigDecimal spent = before.subtract(wallet.balance());
        assertThat(spent).isBetween(new BigDecimal("0.001"), new BigDecimal("0.002"));
    }

    @Test
    @DisplayName("TC-02 Not enough money: the flow stops at the balance check")
    void notEnoughMoney() {
        wallet.signIn(API_KEY, "bob");
        BigDecimal before = wallet.balance();

        wallet.pay("0.5", order);

        wallet.waitForStatus("INSUFFICIENT_FUNDS");
        assertThat(wallet.statusTitle()).isEqualTo("Not enough money");
        assertThat(wallet.passedSteps())
                .containsExactly(
                        "CREATED", "CLIENT_CHECKING", "CLIENT_DATA_REQUESTED", "BALANCE_CHECKING", "INSUFFICIENT_FUNDS");
        assertThat(wallet.transactionId()).isEmpty();

        wallet.backToHome();
        assertThat(wallet.operations(order)).singleElement().asString().contains("Not paid");
        assertThat(wallet.balance()).isEqualByComparingTo(before);
    }

    @Test
    @DisplayName("TC-03 Blocked client: the flow stops after the client-data service")
    void blockedClient() {
        wallet.signIn(API_KEY, "dave");
        BigDecimal before = wallet.balance();

        wallet.pay("0.001", order);

        wallet.waitForStatus("FAILED");
        assertThat(wallet.statusTitle()).isEqualTo("Account is blocked");
        assertThat(wallet.passedSteps())
                .containsExactly("CREATED", "CLIENT_CHECKING", "CLIENT_DATA_REQUESTED", "FAILED");

        wallet.backToHome();
        assertThat(wallet.balance()).isEqualByComparingTo(before);
    }

    @Test
    @DisplayName("TC-04 Client without a wallet cannot start a payment")
    void clientWithoutWallet() {
        wallet.signIn(API_KEY, "carol");

        wallet.waitForBalanceText("No wallet");
        assertThat(wallet.homeError()).contains("no crypto wallet");
        assertThat(wallet.canPay()).isFalse();
    }

    @ParameterizedTest(name = "amount \"{0}\"")
    @ValueSource(strings = {"", "0", "-1", "abc", "0.000000001"})
    @DisplayName("TC-05 Wrong amount is not accepted")
    void wrongAmount(String amount) {
        wallet.signIn(API_KEY, "alice");
        wallet.openPayForm();

        wallet.fillPayment(amount, order);

        assertThat(wallet.payError()).startsWith("Enter an amount greater than zero");
    }

    @Test
    @DisplayName("TC-06 Double click on Pay now creates one payment")
    void doubleClickPaysOnce() {
        wallet.signIn(API_KEY, "alice");
        wallet.openPayForm();
        wallet.fillPayment("0.001", order);

        wallet.confirmWithDoubleClick();

        wallet.waitForBlockchain("SUCCEEDED");
        wallet.backToHome();
        assertThat(wallet.operations(order)).hasSize(1);
    }

    @Test
    @DisplayName("TC-07 Wrong store key: no access to the wallet")
    void wrongStoreKey() {
        wallet.signIn("wrong-key", "alice");

        assertThat(wallet.loginError()).isEqualTo("Wrong store key.");
        assertThat(wallet.isHomeOpen()).isFalse();
    }
}
