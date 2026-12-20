package com.cryptopay.e2e.pages;

import java.util.List;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;

/** The technical demo console at /ui: shows raw API answers that the wallet hides. */
public class DemoConsolePage extends Page {

    private static final By HTTP_STATUS = testId("http-status");

    public DemoConsolePage(WebDriver driver) {
        super(driver);
    }

    public DemoConsolePage open(String baseUrl) {
        driver.get(baseUrl + "/ui");
        return this;
    }

    public DemoConsolePage useKey(String apiKey) {
        type(By.id("apiKey"), apiKey);
        click(By.id("saveKey"));
        return this;
    }

    public void runScenario(String id) {
        click(testId("scenario-" + id));
    }

    public void waitForHttpStatus(int status) {
        wait.until(ExpectedConditions.textToBe(HTTP_STATUS, String.valueOf(status)));
        pause();
    }

    public void waitForField(String name, String value) {
        wait.until(ExpectedConditions.textToBe(fieldLocator(name), value));
        pause();
    }

    public String field(String name) {
        return text(fieldLocator(name));
    }

    public List<String> passedSteps(String lastStep) {
        By last = By.cssSelector("#flow li[data-status='" + lastStep + "'][data-reached='true']");
        wait.until(ExpectedConditions.presenceOfElementLocated(last));
        return wait.until(d -> d.findElements(By.cssSelector("#flow li[data-reached='true']")).stream()
                .map(step -> step.getDomAttribute("data-status"))
                .toList());
    }

    private static By fieldLocator(String name) {
        return By.cssSelector("#result [data-field='" + name + "']");
    }
}
