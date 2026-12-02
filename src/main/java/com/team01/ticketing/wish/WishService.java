package com.team01.ticketing.wish;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.performance.Performance;
import com.team01.ticketing.performance.PerformanceRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WishService {

    private final WishRepository wishRepository;
    private final PerformanceRepository performanceRepository;
    private final Clock clock;

    public WishService(WishRepository wishRepository, PerformanceRepository performanceRepository, Clock clock) {
        this.wishRepository = wishRepository;
        this.performanceRepository = performanceRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Performance> getWishedPerformances(Long memberId) {
        return wishRepository.findWishedPerformances(memberId);
    }

    @Transactional
    public void add(Long memberId, Long performanceId) {
        if (!performanceRepository.existsById(performanceId)) {
            throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
        }
        if (wishRepository.existsByMemberIdAndPerformanceId(memberId, performanceId)) {
            return;
        }
        try {
            wishRepository.saveAndFlush(Wish.create(memberId, performanceId, LocalDateTime.now(clock)));
        } catch (DataIntegrityViolationException ex) {
            if (!wishRepository.existsByMemberIdAndPerformanceId(memberId, performanceId)) {
                throw ex;
            }
        }
    }

    @Transactional
    public void remove(Long memberId, Long performanceId) {
        wishRepository.deleteWish(memberId, performanceId);
    }
}
