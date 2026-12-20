package com.cryptopay.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Static pages that use only the public REST API: /ui is the demo console, /wallet is the client wallet. */
@Configuration
public class WebUiConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/ui", "/ui/index.html");
        registry.addRedirectViewController("/ui/", "/ui/index.html");
        registry.addRedirectViewController("/wallet", "/wallet/index.html");
        registry.addRedirectViewController("/wallet/", "/wallet/index.html");
    }
}
