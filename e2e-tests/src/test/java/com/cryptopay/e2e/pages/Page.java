package com.cryptopay.e2e.pages;

import java.time.Duration;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

/** Shared actions. Each one waits for the element instead of sleeping for a fixed time. */
abstract class Page {

    private static final Duration SCREEN_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration BLOCKCHAIN_TIMEOUT = Duration.ofSeconds(90);
    private static final long SLOW_MS = Long.getLong("slow", 0);

    protected final WebDriver driver;
    protected final WebDriverWait wait;
    protected final WebDriverWait blockchainWait;

    protected Page(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, SCREEN_TIMEOUT);
        this.blockchainWait = new WebDriverWait(driver, BLOCKCHAIN_TIMEOUT);
        // The pages redraw themselves every few seconds, so an element can be replaced while we read it.
        wait.ignoring(StaleElementReferenceException.class);
        blockchainWait.ignoring(StaleElementReferenceException.class);
    }

    protected static By testId(String id) {
        return By.cssSelector("[data-testid='" + id + "']");
    }

    protected WebElement visible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    protected String text(By locator) {
        return wait.until(d -> {
            WebElement element = d.findElement(locator);
            return element.isDisplayed() ? element.getText() : null;
        });
    }

    protected void click(By locator) {
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
        pause();
    }

    protected void type(By locator, String value) {
        WebElement field = visible(locator);
        field.clear();
        field.sendKeys(value);
        pause();
    }

    /** Only for showing the tests to people: -Dslow=1000 stops for a second after every action. */
    protected static void pause() {
        if (SLOW_MS == 0) {
            return;
        }
        try {
            Thread.sleep(SLOW_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
