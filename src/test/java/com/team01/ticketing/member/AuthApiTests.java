package com.team01.ticketing.member;

import com.team01.ticketing.global.security.JwtService;
import com.team01.ticketing.member.entity.Member;
import com.team01.ticketing.member.repository.MemberRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class AuthApiTests {

    // 허용된 출처 (CookieOriginInterceptor의 허용 목록 중 하나)
    private static final String ORIGIN = "http://localhost:8080";
    private static final String COOKIE_NAME = "refreshToken";
    private static final String COOKIE_PATH = "/api/v1/auth";

    @Autowired
    MockMvc mvc;

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtService jwtService;

    Member member;

    @BeforeEach
    void setUp() {
        member = memberRepository.save(Member.create(
                "auth-test@example.test",
                passwordEncoder.encode("password1!"), "인증테스트"));
    }

    @Test
    @DisplayName("로그인에 성공하면 200과 access 토큰·회원 정보를 돌려주고, refresh 토큰은 HttpOnly 쿠키로 내려준다")
    void login() throws Exception {
        // 로그인은 Origin 검사 대상이 아니라 Origin 헤더 없이 보내도 성공.
        login("""
                {"email": "auth-test@example.test", "password": "password1!"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.member.id").value(member.getId()))
                .andExpect(jsonPath("$.member.email").value(member.getEmail()))
                .andExpect(jsonPath("$.member.password").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(cookie().exists(COOKIE_NAME))
                .andExpect(cookie().httpOnly(COOKIE_NAME, true))
                .andExpect(cookie().path(COOKIE_NAME, COOKIE_PATH))
                .andExpect(cookie().maxAge(COOKIE_NAME, 604800));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401 LOGIN_FAILED")
    void wrongPassword() throws Exception {
        login("""
                {"email": "auth-test@example.test", "password": "wrongpass1!"}
                """)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
    }

    @Test
    @DisplayName("가입되지 않은 이메일이면 비밀번호가 틀렸을 때와 같은 401 LOGIN_FAILED")
    void unknownEmail() throws Exception {
        login("""
                {"email": "unknown@example.test", "password": "password1!"}
                """)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
    }

    @Test
    @DisplayName("로그인 입력값이 비어 있으면 400 VALIDATION_ERROR, 잘못된 필드를 모두 알려준다")
    void invalidLogin() throws Exception {
        login("""
                {"email": "", "password": ""}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    @DisplayName("refresh 쿠키로 재발급하면 200과 새 access 토큰을 돌려주고, refresh 쿠키도 새로 내려준다")
    void reissue() throws Exception {
        // 로그인 API를 거치지 않고 refresh 토큰을 바로 발급 (브라우저가 들고 있는 쿠키 역할)
        String refreshToken = jwtService.createRefresh(member.getId());

        reissue(new Cookie(COOKIE_NAME, refreshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(cookie().exists(COOKIE_NAME))
                .andExpect(cookie().httpOnly(COOKIE_NAME, true))
                .andExpect(cookie().path(COOKIE_NAME, COOKIE_PATH));
    }

    @Test
    @DisplayName("refresh 쿠키 없이 재발급하면 401 UNAUTHORIZED")
    void reissueWithoutCookie() throws Exception {
        mvc.perform(post("/api/v1/auth/token/refresh")
                .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("refresh 쿠키에 access 토큰을 넣어 재발급하면 401 UNAUTHORIZED")
    void reissueWithAccessToken() throws Exception {
        String accessToken = jwtService.createAccess(member.getId(), member.getRole());

        reissue(new Cookie(COOKIE_NAME, accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("refresh 토큰을 Bearer 헤더에 넣어 보호된 API를 호출하면 401 UNAUTHORIZED")
    void refreshTokenAsBearer() throws Exception {
        // refresh 토큰도 access 자리에 쓸 수 없음 (JWT 필터가 비로그인으로 처리)
        String refreshToken = jwtService.createRefresh(member.getId());

        mvc.perform(get("/api/v1/members/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("로그아웃하면 204와 함께 같은 이름·경로의 refresh 쿠키를 빈 값, 유효기간 0으로 내려 삭제한다")
    void logout() throws Exception {
        logout(ORIGIN)
                .andExpect(status().isNoContent())
                .andExpect(cookie().value(COOKIE_NAME, ""))
                .andExpect(cookie().maxAge(COOKIE_NAME, 0))
                .andExpect(cookie().path(COOKIE_NAME, COOKIE_PATH));
    }

    @Test
    @DisplayName("허용되지 않은 Origin이거나 Origin 없이 로그아웃하면 403 FORBIDDEN, 쿠키 삭제 응답을 보내지 않는다")
    void logoutFromOtherOrigin() throws Exception {
        // 응답에 refresh 쿠키(삭제용 Set-Cookie)가 없어야 브라우저 쿠키가 그대로 남는다.
        logout("http://evil.example")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(cookie().doesNotExist(COOKIE_NAME));

        mvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(cookie().doesNotExist(COOKIE_NAME));
    }

    @Test
    @DisplayName("허용되지 않은 Origin으로 재발급하면 403 FORBIDDEN")
    void reissueFromOtherOrigin() throws Exception {
        String refreshToken = jwtService.createRefresh(member.getId());

        mvc.perform(post("/api/v1/auth/token/refresh")
                .header(HttpHeaders.ORIGIN, "http://evil.example")
                .cookie(new Cookie(COOKIE_NAME, refreshToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    // 로그인 요청 (Origin 검사 대상이 아니라 Origin 헤더 없이 보냄)
    private ResultActions login(String json) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 허용된 Origin에서 refresh 쿠키를 붙여 재발급 요청 (브라우저가 하는 일)
    private ResultActions reissue(Cookie refreshCookie) throws Exception {
        return mvc.perform(post("/api/v1/auth/token/refresh")
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .cookie(refreshCookie));
    }

    // 지정한 Origin에서 로그아웃 요청
    private ResultActions logout(String origin) throws Exception {
        return mvc.perform(post("/api/v1/auth/logout")
                .header(HttpHeaders.ORIGIN, origin));
    }
}
