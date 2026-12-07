package com.team01.ticketing.member;

import com.jayway.jsonpath.JsonPath;
import com.team01.ticketing.global.security.JwtService;
import com.team01.ticketing.global.security.RefreshTokenStore;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class MemberApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtService jwtService;

    @Autowired
    RefreshTokenStore refreshTokenStore;

    // 각 테스트에서 사용할 회원과 그 회원의 access 토큰
    Member member;
    String accessToken;

    // 테스트마다 먼저 실행 : 회원 한 명을 저장하고 토큰을 만들어 둠
    @BeforeEach
    void setUp() {
        member = memberRepository.save(Member.create(
                "member-test@example.test",
                passwordEncoder.encode("password1!"), "기존이름"));
        // 로그인 API를 거치지 않고 토큰을 바로 발급 (로그인은 AuthApiTests에서 따로 검증)
        accessToken = jwtService.createAccess(member.getId(), member.getRole());
    }

    @Test
    @DisplayName("회원가입에 성공하면 201과 회원 정보를 돌려주고, 권한은 USER이며 비밀번호는 응답에 없다")
    void signup() throws Exception {
        signup("""
                {"email": "new-test@example.test", "password": "password1!", "name": "새회원"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("new-test@example.test"))
                .andExpect(jsonPath("$.name").value("새회원"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist());
        // 비밀번호는 원문이 아니라 BCrypt 해시로 저장된다.
        Member saved = memberRepository.findByEmail("new-test@example.test").orElseThrow();
        assertThat(saved.getPassword()).isNotEqualTo("password1!");
        assertThat(passwordEncoder.matches("password1!", saved.getPassword())).isTrue();
    }

    @Test
    @DisplayName("이미 가입된 이메일로 가입하면 409 EMAIL_DUPLICATED")
    void emailDuplicated() throws Exception {
        signup("""
                {"email": "member-test@example.test", "password": "password1!", "name": "중복"}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_DUPLICATED"));
    }

    @Test
    @DisplayName("이메일 대소문자만 다르게 가입해도 409 EMAIL_DUPLICATED")
    void emailDuplicatedIgnoringCase() throws Exception {
        signup("""
                {"email": "MEMBER-TEST@example.test", "password": "password1!", "name": "중복"}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_DUPLICATED"));
    }

    @Test
    @DisplayName("가입 입력값이 잘못되면 400 VALIDATION_ERROR, 잘못된 필드를 모두 알려준다")
    void invalidSignup() throws Exception {
        signup("""
                {"email": "not-email", "password": "short", "name": ""}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @DisplayName("토큰으로 내 정보를 조회하면 200과 토큰 회원의 정보를 돌려준다")
    void getMe() throws Exception {
        mvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.email").value(member.getEmail()))
                .andExpect(jsonPath("$.name").value(member.getName()))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("토큰 없이 내 정보를 조회·수정하면 401 UNAUTHORIZED")
    void unauthenticated() throws Exception {
        mvc.perform(get("/api/v1/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mvc.perform(put("/api/v1/members/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "새이름"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("변조된 토큰으로 내 정보를 조회하면 401 UNAUTHORIZED")
    void tamperedToken() throws Exception {
        mvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken + "x"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("내 정보를 수정하면 이름만 바뀌고, 함께 보낸 이메일과 권한은 무시된다")
    void updateMe() throws Exception {
        updateMe("""
                {"name": "새이름", "email": "hack@example.test", "role": "ADMIN"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("새이름"))
                .andExpect(jsonPath("$.email").value("member-test@example.test"))
                .andExpect(jsonPath("$.role").value("USER"));
        // 응답뿐 아니라 DB에도 이름만 바뀌어 저장된다.
        Member updated = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(updated.getName()).isEqualTo("새이름");
        assertThat(updated.getEmail()).isEqualTo("member-test@example.test");
    }

    @Test
    @DisplayName("이름을 공백으로 수정하면 400 VALIDATION_ERROR, 이름 입력 오류를 알려준다")
    void blankName() throws Exception {
        updateMe("""
                {"name": " "}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @DisplayName("현재 비밀번호가 맞으면 200, 새 비밀번호가 해시로 저장되고 이전 비밀번호는 더 이상 맞지 않는다")
    void changePassword() throws Exception {
        changePassword("""
                {"currentPassword": "password1!", "newPassword": "newpass12!"}
                """)
                .andExpect(status().isOk());

        Member updated = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("newpass12!", updated.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("password1!", updated.getPassword())).isFalse();
    }

    @Test
    @DisplayName("비밀번호를 바꾸면 새 access 토큰과 refresh 쿠키를 받고, 새 refresh 쿠키로 재발급할 수 있다")
    void changePasswordIssuesNewTokens() throws Exception {
        MvcResult result = changePassword("""
                {"currentPassword": "password1!", "newPassword": "newpass12!"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(cookie().httpOnly("refreshToken", true))
                .andReturn();

        // 새 access 토큰으로 내 정보 조회
        String newAccessToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        mvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccessToken))
                .andExpect(status().isOk());

        // 새 refresh 쿠키로 재발급 (현재 기기는 로그인 유지)
        Cookie newRefreshCookie = Objects.requireNonNull(result.getResponse().getCookie("refreshToken"));
        mvc.perform(post("/api/v1/auth/token/refresh")
                        .header(HttpHeaders.ORIGIN, "http://localhost:8080")
                        .cookie(newRefreshCookie))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("비밀번호를 바꾸면 이전에 저장된 refresh 토큰(다른 기기)으로는 재발급할 수 없다")
    void changePasswordInvalidatesOldRefreshToken() throws Exception {
        refreshTokenStore.save(member.getId(), "old-refresh-token", "old-family", Duration.ofDays(7));

        changePassword("""
                {"currentPassword": "password1!", "newPassword": "newpass12!"}
                """)
                .andExpect(status().isOk());

        // 새 토큰으로 덮어써져서 교체 실패 (재발급 401과 같은 조건)
        assertThat(refreshTokenStore.rotate(member.getId(), "old-refresh-token", "new", Duration.ofDays(7))).isFalse();
    }

    @Test
    @DisplayName("현재 비밀번호가 틀리면 400 INVALID_CURRENT_PASSWORD, 비밀번호는 바뀌지 않는다")
    void wrongCurrentPassword() throws Exception {
        changePassword("""
                {"currentPassword": "wrongpass1!", "newPassword": "newpass12!"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));

        Member notChanged = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("password1!", notChanged.getPassword())).isTrue();
    }

    @Test
    @DisplayName("새 비밀번호가 규칙에 맞지 않으면 400 VALIDATION_ERROR, 새 비밀번호 입력 오류를 알려준다")
    void invalidNewPassword() throws Exception {
        changePassword("""
                {"currentPassword": "password1!", "newPassword": "short"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.newPassword").exists());
    }

    @Test
    @DisplayName("토큰 없이 비밀번호를 변경하면 401 UNAUTHORIZED")
    void changePasswordWithoutToken() throws Exception {
        mvc.perform(put("/api/v1/members/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "password1!", "newPassword": "newpass12!"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("현재 비밀번호가 72바이트를 넘으면 500이 아니라 400 INVALID_CURRENT_PASSWORD")
    void tooLongCurrentPassword() throws Exception {
        // 한글은 1글자가 3바이트 : 30자 = 90바이트 (64자 제한은 통과)
        changePassword("""
                {"currentPassword": "%s", "newPassword": "newpass12!"}
                """.formatted("가".repeat(30)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));
    }

    // 회원가입 요청 (토큰 없이 공개 API 호출)
    private ResultActions signup(String json) throws Exception {
        return mvc.perform(post("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 로그인한 회원(토큰)으로 내 정보 수정 요청
    private ResultActions updateMe(String json) throws Exception {
        return mvc.perform(put("/api/v1/members/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    // 로그인한 회원(토큰)으로 비밀번호 변경 요청
    private ResultActions changePassword(String json) throws Exception {
        return mvc.perform(put("/api/v1/members/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
