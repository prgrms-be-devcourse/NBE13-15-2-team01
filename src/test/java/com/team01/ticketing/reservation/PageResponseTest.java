package com.team01.ticketing.reservation;

import com.team01.ticketing.reservation.dto.PageResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class PageResponseTest {

    private static final int SIZE = 10;
    private static final int MAX_PAGES = 10;

    @Test
    @DisplayName("전체 개수는 그대로 두고 전체 페이지 수만 최대 페이지 수(10)로 자른다")
    void totalPagesCapped() {
        PageResponse<String> response = PageResponse.from(page(0, 150), MAX_PAGES);

        assertThat(response.totalElements()).isEqualTo(150);
        assertThat(response.totalPages()).isEqualTo(10);
    }

    @Test
    @DisplayName("최대 페이지 수의 마지막 페이지에서는 뒤에 데이터가 더 있어도 다음 페이지가 없다")
    void noNextOnLastAllowedPage() {
        PageResponse<String> response = PageResponse.from(page(9, 150), MAX_PAGES);

        assertThat(response.hasNext()).isFalse();
    }

    @Test
    @DisplayName("전체 페이지가 최대 페이지 수보다 적으면 실제 페이지 수 기준으로 응답한다")
    void pagesUnderCap() {
        PageResponse<String> response = PageResponse.from(page(2, 25), MAX_PAGES);

        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.hasNext()).isFalse();
    }

    // page번째 페이지 조회 결과를 DB 없이 직접 만듦 (마지막 페이지는 남은 개수만큼만 담김)
    private Page<String> page(int page, long total) {
        int count = (int) Math.min(SIZE, total - (long) page * SIZE);
        return new PageImpl<>(Collections.nCopies(count, "예매"), PageRequest.of(page, SIZE), total);
    }
}
