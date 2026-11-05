package com.cryptopay.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** The demo UI lives in static/ui and uses only the public REST API; /ui opens it. */
@Configuration
public class WebUiConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/ui", "/ui/index.html");
        registry.addRedirectViewController("/ui/", "/ui/index.html");
    }
}
