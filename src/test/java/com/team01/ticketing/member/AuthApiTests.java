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
        // 로그인해서 서버에 저장된 refresh 토큰을 쿠키로 받음
        Cookie refreshCookie = loginAndGetRefreshCookie();

        reissue(refreshCookie)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(cookie().exists(COOKIE_NAME))
                .andExpect(cookie().httpOnly(COOKIE_NAME, true))
                .andExpect(cookie().path(COOKIE_NAME, COOKIE_PATH));
    }

    @Test
    @DisplayName("서버에 저장되지 않은 refresh 토큰이면 서명이 올바라도 401 UNAUTHORIZED")
    void reissueWithNotStoredToken() throws Exception {
        // 로그인 API를 거치지 않고 만든 토큰 (서명·만료는 정상, 서버 저장소에는 없음)
        String notStored = jwtService.createRefresh(member.getId(), "test-family");

        reissue(new Cookie(COOKIE_NAME, notStored))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("재발급에 이미 쓴 refresh 토큰이 다시 오면 재사용으로 보고 401, 같은 로그인의 최신 토큰도 무효화된다")
    void reuseRotatedToken() throws Exception {
        Cookie oldCookie = loginAndGetRefreshCookie();
        Cookie newCookie = reissue(oldCookie)
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie(COOKIE_NAME);

        // 이미 교체된 토큰 재사용 -> 거절
        reissue(oldCookie)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        // 누가 먼저 사용했는지 알 수 없으므로 최신 토큰도 무효화 (다시 로그인해야 함)
        reissue(newCookie).andExpect(status().isUnauthorized());

        // 다시 로그인하면 정상적으로 재발급 가능
        reissue(loginAndGetRefreshCookie()).andExpect(status().isOk());
    }

    @Test
    @DisplayName("다시 로그인하면 이전 로그인의 refresh 토큰은 재발급할 수 없고, 현재 로그인은 유지된다")
    void reissueAfterNewLogin() throws Exception {
        Cookie firstCookie = loginAndGetRefreshCookie();
        Cookie secondCookie = loginAndGetRefreshCookie();

        reissue(firstCookie).andExpect(status().isUnauthorized());
        // 이전 로그인(familyId가 다름)의 토큰은 재사용으로 보지 않아 현재 로그인은 그대로
        reissue(secondCookie).andExpect(status().isOk());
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
        String refreshToken = jwtService.createRefresh(member.getId(), "test-family");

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
    @DisplayName("로그아웃하면 서버에 저장된 refresh 토큰이 지워져, 같은 토큰으로 재발급할 수 없다")
    void reissueAfterLogout() throws Exception {
        Cookie refreshCookie = loginAndGetRefreshCookie();

        logout(refreshCookie)
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(COOKIE_NAME, 0));

        // 로그아웃 전에 토큰이 유출된 경우(개발자도구, 네트워크 가로채기 등)를 흉내 냄 -> 서버에 없으므로 거절
        reissue(refreshCookie)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("예전 refresh 토큰으로 로그아웃해도 현재 로그인(최신 토큰)은 유지된다")
    void logoutWithOldToken() throws Exception {
        Cookie oldCookie = loginAndGetRefreshCookie();
        Cookie newCookie = reissue(oldCookie)
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie(COOKIE_NAME);

        // 쿠키 삭제 응답은 그대로 내보냄
        logout(oldCookie).andExpect(status().isNoContent());
        // 저장된 토큰과 달라서 서버의 토큰은 지우지 않음
        reissue(newCookie).andExpect(status().isOk());
    }

    @Test
    @DisplayName("만료·위조된 refresh 쿠키로 로그아웃해도 204, 쿠키 삭제 응답을 보낸다")
    void logoutWithInvalidToken() throws Exception {
        logout(new Cookie(COOKIE_NAME, "invalid.refresh.token"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(COOKIE_NAME, 0));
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
        String refreshToken = jwtService.createRefresh(member.getId(), "test-family");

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

    // 로그인해서 응답의 refresh 쿠키를 꺼냄 (서버 저장소에 저장된 토큰)
    private Cookie loginAndGetRefreshCookie() throws Exception {
        return login("""
                {"email": "auth-test@example.test", "password": "password1!"}
                """)
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie(COOKIE_NAME);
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

    // 지정한 Origin에서 refresh 쿠키를 붙여 로그아웃 요청
    private ResultActions logout(Cookie refreshCookie) throws Exception {
        return mvc.perform(post("/api/v1/auth/logout")
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .cookie(refreshCookie));
    }
}
