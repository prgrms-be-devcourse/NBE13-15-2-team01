package com.team01.ticketing.wish;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.performance.Performance;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "찜")
@RestController
@RequestMapping("/api/v1/wishes")
public class WishController {

    private final WishService wishService;

    public WishController(WishService wishService) {
        this.wishService = wishService;
    }

    @GetMapping
    @Operation(summary = "내 찜 목록 조회", description = "찜한 공연을 최근에 찜한 순서로 돌려줍니다.")
    public List<Performance> getWishes(@Parameter(hidden = true) @AuthenticationPrincipal Long memberId) {
        return wishService.getWishedPerformances(requireMember(memberId));
    }

    @PutMapping("/{performanceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "공연 찜하기", description = "이미 찜한 공연이면 아무 일도 하지 않습니다.")
    public void addWish(@Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
                        @PathVariable @Positive Long performanceId) {
        wishService.add(requireMember(memberId), performanceId);
    }

    @DeleteMapping("/{performanceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "찜 해제", description = "찜하지 않은 공연이어도 성공으로 처리합니다.")
    public void removeWish(@Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
                           @PathVariable @Positive Long performanceId) {
        wishService.remove(requireMember(memberId), performanceId);
    }

    private Long requireMember(Long memberId) {
        if (memberId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return memberId;
    }
}
