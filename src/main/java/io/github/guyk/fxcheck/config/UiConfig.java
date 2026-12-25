package io.github.guyk.fxcheck.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the UI for the addresses of its own pages, so that they can be opened or reloaded. {@code
 * /} needs no entry: Spring Boot already serves {@code index.html} there.
 */
@Configuration(proxyBeanMethods = false)
public class UiConfig implements WebMvcConfigurer {

  @Override
  public void addViewControllers(ViewControllerRegistry registry) {
    registry.addViewController("/rates").setViewName("forward:/index.html");
  }
}
