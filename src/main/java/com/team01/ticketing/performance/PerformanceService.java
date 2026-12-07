package com.team01.ticketing.performance;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;

import java.util.Collection;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PerformanceService {

    private final PerformanceRepository performanceRepository;

    public PerformanceService(PerformanceRepository performanceRepository) {
        this.performanceRepository = performanceRepository;
    }

    private static final int MAX_KEYWORD_LENGTH = 100;

    public List<Performance> getPerformances() {
        return performanceRepository.findAllByOrderByIdAsc();
    }

    public List<Performance> searchPerformances(String keyword, String genre) {
        String trimmedKeyword = keyword == null ? "" : keyword.trim();
        String trimmedGenre = genre == null ? "" : genre.trim();
        if (trimmedKeyword.isEmpty() && trimmedGenre.isEmpty()) {
            return getPerformances();
        }
        return performanceRepository.search(likePattern(trimmedKeyword), trimmedGenre);
    }

    static String likePattern(String keyword) {
        String limited = keyword.length() > MAX_KEYWORD_LENGTH ? keyword.substring(0, MAX_KEYWORD_LENGTH) : keyword;
        String escaped = limited
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    public Performance getPerformance(Long performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    public List<Performance> getPerformancesByIds(Collection<Long> performanceIds) {
        return performanceRepository.findAllById(performanceIds);
    }

    public Performance createPerformance(Performance performance) {
        validateDateRange(performance);
        return performanceRepository.save(performance);
    }

    @Transactional
    public Performance updatePerformance(Long performanceId, Performance input) {
        Performance performance = getPerformance(performanceId);
        validateDateRange(input);
        performance.updateDetails(input.getTitle(), input.getGenre(), input.getPosterUrl(),
                input.getVenueName(), input.getStartDate(), input.getEndDate());
        return performance;
    }

    private void validateDateRange(Performance performance) {
        if (performance.getStartDate() != null && performance.getEndDate() != null
                && performance.getEndDate().isBefore(performance.getStartDate())) {
            throw new BusinessException(ErrorCode.INVALID_PERFORMANCE_DATE_RANGE);
        }

    }

    @Transactional
    public void deletePerformance(Long performanceId) {
        try {
            if (performanceRepository.deletePerformance(performanceId) == 0) {
                throw new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND);
            }
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.PERFORMANCE_HAS_SCHEDULES);
        }
    }
}
