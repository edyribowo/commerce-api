package com.playground.commerce.config;

import com.playground.commerce.config.security.AuthInterceptor;
import com.playground.commerce.config.security.CurrentUserArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Wires the authentication interceptor and the {@code @CurrentUser} resolver into MVC.
 *
 * <p>The interceptor is registered against {@code /api/**} only. Whether a given API route is
 * actually protected is decided by {@code @RequireAuth} on the handler, not here — this pattern
 * merely keeps the interceptor off Swagger and the H2 console.
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final CurrentUserArgumentResolver currentUserArgumentResolver;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor).addPathPatterns("/api/**");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(currentUserArgumentResolver);
    }
}
