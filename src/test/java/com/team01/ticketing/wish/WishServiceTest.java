package com.team01.ticketing.wish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.performance.Performance;
import com.team01.ticketing.performance.PerformanceRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class WishServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long PERFORMANCE_ID = 10L;

    @Mock
    private WishRepository wishRepository;

    @Mock
    private PerformanceRepository performanceRepository;

    private WishService wishService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        wishService = new WishService(wishRepository, performanceRepository, clock);
    }

    @Test
    void addSavesWishWhenPerformanceExistsAndNotWishedYet() {
        when(performanceRepository.existsById(PERFORMANCE_ID)).thenReturn(true);
        when(wishRepository.existsByMemberIdAndPerformanceId(MEMBER_ID, PERFORMANCE_ID)).thenReturn(false);

        wishService.add(MEMBER_ID, PERFORMANCE_ID);

        verify(wishRepository).saveAndFlush(any(Wish.class));
    }

    @Test
    void addDoesNothingWhenAlreadyWished() {
        when(performanceRepository.existsById(PERFORMANCE_ID)).thenReturn(true);
        when(wishRepository.existsByMemberIdAndPerformanceId(MEMBER_ID, PERFORMANCE_ID)).thenReturn(true);

        wishService.add(MEMBER_ID, PERFORMANCE_ID);

        verify(wishRepository, never()).saveAndFlush(any(Wish.class));
    }

    @Test
    void addFailsWhenPerformanceDoesNotExist() {
        when(performanceRepository.existsById(PERFORMANCE_ID)).thenReturn(false);

        assertThatThrownBy(() -> wishService.add(MEMBER_ID, PERFORMANCE_ID))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.PERFORMANCE_NOT_FOUND);
        verify(wishRepository, never()).saveAndFlush(any(Wish.class));
    }

    @Test
    void addIgnoresDuplicateInsertedByConcurrentRequest() {
        when(performanceRepository.existsById(PERFORMANCE_ID)).thenReturn(true);
        when(wishRepository.existsByMemberIdAndPerformanceId(MEMBER_ID, PERFORMANCE_ID))
                .thenReturn(false, true);
        when(wishRepository.saveAndFlush(any(Wish.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        wishService.add(MEMBER_ID, PERFORMANCE_ID);

        verify(wishRepository).saveAndFlush(any(Wish.class));
    }

    @Test
    void addRethrowsIntegrityViolationWhenWishStillMissing() {
        when(performanceRepository.existsById(PERFORMANCE_ID)).thenReturn(true);
        when(wishRepository.existsByMemberIdAndPerformanceId(MEMBER_ID, PERFORMANCE_ID)).thenReturn(false);
        when(wishRepository.saveAndFlush(any(Wish.class))).thenThrow(new DataIntegrityViolationException("fk"));

        assertThatThrownBy(() -> wishService.add(MEMBER_ID, PERFORMANCE_ID))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void removeDeletesOnlyTheMembersWish() {
        wishService.remove(MEMBER_ID, PERFORMANCE_ID);

        verify(wishRepository).deleteWish(MEMBER_ID, PERFORMANCE_ID);
    }

    @Test
    void getWishedPerformancesReturnsRepositoryResult() {
        List<Performance> wished = List.of();
        when(wishRepository.findWishedPerformances(MEMBER_ID)).thenReturn(wished);

        assertThat(wishService.getWishedPerformances(MEMBER_ID)).isSameAs(wished);
    }
}
