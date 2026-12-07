package com.team01.ticketing.reservation.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext) {

    // 볼 수 있는 페이지 수를 maxPages로 제한: 전체 페이지 수와 다음 페이지 여부를 그 기준으로 맞춤
    public static <T> PageResponse<T> from(Page<T> page, int maxPages) {
        int totalPages = Math.min(page.getTotalPages(), maxPages);
        boolean hasNext = page.hasNext() && page.getNumber() + 1 < maxPages;
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                totalPages,
                hasNext);
    }
}
