package com.team01.ticketing.global.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

// 스프링 없이 메모리 저장소만 확인하는 단위 테스트.
// 저장 여부는 rotate 성공 여부로 확인 (저장된 토큰과 같아야만 교체에 성공하므로)
class InMemoryRefreshTokenStoreTest {

    private static final Instant NOW = Instant.parse("2026-12-01T03:00:00Z");
    private static final Duration TTL = Duration.ofHours(1);
    private static final String FAMILY = "family";

    InMemoryRefreshTokenStore store;

    @BeforeEach
    void setUp() {
        // 시간이 흐르지 않는 고정 시계
        store = new InMemoryRefreshTokenStore(Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("저장된 토큰과 같으면 교체에 성공하고, 예전 토큰으로는 다시 교체할 수 없다")
    void rotate() {
        store.save(1L, "old", FAMILY, TTL);

        assertThat(store.rotate(1L, "old", "new", TTL)).isTrue();
        assertThat(store.rotate(1L, "old", "other", TTL)).isFalse();
        assertThat(store.rotate(1L, "new", "newer", TTL)).isTrue();
    }

    @Test
    @DisplayName("저장된 토큰이 없으면 교체에 실패한다")
    void rotateWithoutSaved() {
        assertThat(store.rotate(1L, "token", "new", TTL)).isFalse();
    }

    @Test
    @DisplayName("다시 저장하면 이전 토큰을 덮어쓴다")
    void saveOverwrites() {
        store.save(1L, "first", FAMILY, TTL);
        store.save(1L, "second", FAMILY, TTL);

        assertThat(store.rotate(1L, "first", "new", TTL)).isFalse();
        assertThat(store.rotate(1L, "second", "new", TTL)).isTrue();
    }

    @Test
    @DisplayName("저장된 토큰과 같을 때만 삭제한다")
    void delete() {
        store.save(1L, "current", FAMILY, TTL);

        store.delete(1L, "old");
        assertThat(store.rotate(1L, "current", "new", TTL)).isTrue();

        store.delete(1L, "new");
        assertThat(store.rotate(1L, "new", "newer", TTL)).isFalse();
    }

    @Test
    @DisplayName("만료된 토큰은 교체할 수 없다")
    void rotateExpired() {
        // 저장하는 순간 만료 (만료 시각 = 현재 시각)
        store.save(1L, "expired", FAMILY, Duration.ZERO);

        assertThat(store.rotate(1L, "expired", "new", TTL)).isFalse();
    }

    @Test
    @DisplayName("만료 시각 직전(1나노초 전)에는 교체할 수 있다")
    void rotateJustBeforeExpiry() {
        store.save(1L, "almost", FAMILY, Duration.ofNanos(1));

        assertThat(store.rotate(1L, "almost", "new", TTL)).isTrue();
    }

    @Test
    @DisplayName("정리 작업은 만료 시각이 지난 토큰만 지운다")
    void removeExpired() {
        store.save(1L, "short", FAMILY, Duration.ofHours(1));
        store.save(2L, "long", FAMILY, Duration.ofHours(3));

        // 2시간 뒤 기준으로 정리 -> 1번 회원 토큰만 만료
        store.removeExpiredAt(NOW.plus(Duration.ofHours(2)));

        assertThat(store.rotate(1L, "short", "new", TTL)).isFalse();
        assertThat(store.rotate(2L, "long", "new", TTL)).isTrue();
    }

    @Test
    @DisplayName("정리 작업은 만료 시각 정각의 토큰은 지우고, 1나노초 남은 토큰은 남긴다")
    void removeExpiredBoundary() {
        store.save(1L, "atExpiry", FAMILY, TTL);
        store.save(2L, "beforeExpiry", FAMILY, TTL.plusNanos(1));

        store.removeExpiredAt(NOW.plus(TTL));

        assertThat(store.rotate(1L, "atExpiry", "new", TTL)).isFalse();
        assertThat(store.rotate(2L, "beforeExpiry", "new", TTL)).isTrue();
    }

    @Test
    @DisplayName("교체하면 새 토큰의 유효기간으로 만료 시각이 다시 정해진다")
    void rotateRenewsExpiry() {
        store.save(1L, "old", FAMILY, TTL);

        assertThat(store.rotate(1L, "old", "new", Duration.ofHours(3))).isTrue();

        store.removeExpiredAt(NOW.plus(Duration.ofHours(2)));

        assertThat(store.rotate(1L, "new", "newer", TTL)).isTrue();
    }

    @Test
    @DisplayName("revokeFamily는 저장된 토큰이 같은 familyId일 때만 삭제하고, 교체해도 familyId는 유지된다")
    void revokeFamily() {
        store.save(1L, "old", FAMILY, TTL);
        store.rotate(1L, "old", "new", TTL);

        // 다른 familyId(예전 로그인)로는 지워지지 않음
        store.revokeFamily(1L, "other-family");
        assertThat(store.rotate(1L, "new", "newer", TTL)).isTrue();

        // 교체된 토큰도 처음 familyId로 지워짐
        store.revokeFamily(1L, FAMILY);
        assertThat(store.rotate(1L, "newer", "newest", TTL)).isFalse();
    }
}
