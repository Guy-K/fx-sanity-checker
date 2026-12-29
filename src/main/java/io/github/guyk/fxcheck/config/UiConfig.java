package io.github.guyk.fxcheck.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Serves the UI for the addresses of its own pages, so that they can be opened or reloaded. {@code
 * /} needs no entry: Spring Boot already serves {@code index.html} there.
 */
@Configuration(proxyBeanMethods = false)
public class UiConfig implements WebMvcConfigurer {

  private static final String INDEX = "/index.html";
  private static final ModelAndView NOT_HANDLED = null;

  @Override
  public void addViewControllers(ViewControllerRegistry registry) {
    registry.addViewController("/rates").setViewName("forward:" + INDEX);
    registry.addRedirectViewController("/rates/", "/rates").setKeepQueryParams(true);
  }

  /**
   * Opens the UI, which has a "page not found" page, for a user who opens an unknown address. It
   * goes before the API's own handler, which answers everyone else with a problem detail.
   */
  @Override
  public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
    resolvers.addFirst((request, response, handler, exception) ->
        exception instanceof NoResourceFoundException && opensAPage(request)
            ? new ModelAndView("forward:" + INDEX, HttpStatus.NOT_FOUND)
            : NOT_HANDLED);
  }

  private static boolean opensAPage(HttpServletRequest request) {
    String path = request.getRequestURI();
    String accept = request.getHeader(HttpHeaders.ACCEPT);
    return HttpMethod.GET.matches(request.getMethod())
        && accept != null
        && accept.contains(MediaType.TEXT_HTML_VALUE)
        && !isUnder("/api", path)
        && !isUnder("/actuator", path)
        // A jar without the UI does not have it, and would look for it for ever.
        && !path.equals(INDEX);
  }

  private static boolean isUnder(String root, String path) {
    return path.equals(root) || path.startsWith(root + "/");
  }
}
