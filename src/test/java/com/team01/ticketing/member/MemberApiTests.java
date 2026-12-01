package com.team01.ticketing.member;

import com.team01.ticketing.global.security.JwtService;
import com.team01.ticketing.member.entity.Member;
import com.team01.ticketing.member.repository.MemberRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
}
