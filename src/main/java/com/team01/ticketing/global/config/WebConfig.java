package com.team01.ticketing.global.config;

import com.team01.ticketing.global.security.CookieOriginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Spring MVC 설정 (인터셉터를 어떤 경로에 적용할지 등록)
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // refresh 쿠키를 사용하거나 지우는 경로에만 Origin 검사를 적용
        registry.addInterceptor(new CookieOriginInterceptor())
                .addPathPatterns(
                        "/api/v1/auth/token/refresh",
                        "/api/v1/auth/logout");
    }
}
