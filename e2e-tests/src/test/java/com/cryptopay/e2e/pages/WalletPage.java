package com.cryptopay.e2e.pages;

import java.math.BigDecimal;
import java.util.List;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;

/** The client wallet at /wallet. */
public class WalletPage extends Page {

    private static final By BALANCE = testId("balance");
    private static final By OPEN_PAY = testId("open-pay");
    private static final By SEND = testId("send");
    private static final By STATUS_SCREEN = testId("screen-status");

    public WalletPage(WebDriver driver) {
        super(driver);
    }

    public WalletPage open(String baseUrl) {
        driver.get(baseUrl + "/wallet");
        return this;
    }

    public WalletPage signIn(String apiKey, String user) {
        type(testId("api-key"), apiKey);
        click(testId("user-" + user));
        return this;
    }

    public String loginError() {
        return text(testId("login-error"));
    }

    public boolean isHomeOpen() {
        return driver.findElement(testId("screen-home")).isDisplayed();
    }

    public BigDecimal balance() {
        wait.until(ExpectedConditions.elementToBeClickable(OPEN_PAY));
        return new BigDecimal(text(BALANCE).split("\\s")[0]);
    }

    public void waitForBalanceText(String expected) {
        wait.until(ExpectedConditions.textToBe(BALANCE, expected));
    }

    public boolean canPay() {
        return visible(OPEN_PAY).isEnabled();
    }

    public String homeError() {
        return text(testId("home-error"));
    }

    public void openPayForm() {
        click(OPEN_PAY);
    }

    public void fillPayment(String amount, String reference) {
        type(testId("amount"), amount);
        type(testId("reference"), reference);
        click(testId("continue"));
    }

    public String payError() {
        return text(testId("pay-error"));
    }

    public void confirm() {
        click(SEND);
    }

    public void confirmWithDoubleClick() {
        WebElement send = wait.until(ExpectedConditions.elementToBeClickable(SEND));
        new Actions(driver).doubleClick(send).perform();
        pause();
    }

    public void pay(String amount, String reference) {
        openPayForm();
        fillPayment(amount, reference);
        confirm();
    }

    public void waitForStatus(String status) {
        wait.until(ExpectedConditions.attributeToBe(STATUS_SCREEN, "data-payment", status));
        pause();
    }

    public void waitForBlockchain(String status) {
        blockchainWait.until(ExpectedConditions.attributeToBe(STATUS_SCREEN, "data-payment", status));
        pause();
    }

    public String statusTitle() {
        return text(testId("status-title"));
    }

    public String transactionId() {
        return driver.findElement(testId("tx-id")).getText();
    }

    /** Steps the payment has really passed, in the order shown on the screen. */
    public List<String> passedSteps() {
        return wait.until(d -> d.findElements(testId("step")).stream()
                .filter(step -> !"pending".equals(step.getDomAttribute("data-state")))
                .map(step -> step.getDomAttribute("data-status"))
                .toList());
    }

    public void backToHome() {
        click(testId("to-home"));
    }

    /** Texts of the history rows with this order number. */
    public List<String> operations(String reference) {
        By rows = By.cssSelector("[data-testid='operation'][data-reference='" + reference + "']");
        return wait.until(d -> {
            List<String> texts =
                    d.findElements(rows).stream().map(WebElement::getText).toList();
            return texts.isEmpty() ? null : texts;
        });
    }
}
