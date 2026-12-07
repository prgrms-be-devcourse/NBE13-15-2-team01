package com.team01.ticketing.global.security;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

// refresh 쿠키를 다루는 요청(재발급, 로그아웃)이 우리 사이트에서 온 것인지 Origin 헤더로 확인
// 다른 사이트가 사용자 브라우저로 몰래 요청을 보내는 공격(CSRF)을 막음.
// 예) 다른 사이트의 숨은 form이 로그아웃 API를 호출해 강제로 로그아웃시키는 것.
public class CookieOriginInterceptor implements HandlerInterceptor {

    private static final Set<String> ALLOWED_ORIGINS = Set.of(
            "http://localhost:8080",
            "http://127.0.0.1:8080");

    // 컨트롤러 실행 전에 호출됨. true면 컨트롤러로 진행, 예외를 던지면 컨트롤러를 실행하지 않음.
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 브라우저가 자동으로 붙이는 요청 출처 (JS로 위조할 수 없음)
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        // 출처가 없거나 허용 목록에 없으면 403
        // 예외는 @RestControllerAdvice가 우리 에러 형식으로 응답
        if (origin == null || !ALLOWED_ORIGINS.contains(origin)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return true;
    }
}
