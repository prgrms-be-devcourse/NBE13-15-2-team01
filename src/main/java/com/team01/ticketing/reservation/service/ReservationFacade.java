package com.team01.ticketing.reservation.service;

import com.team01.ticketing.error.BusinessException;
import com.team01.ticketing.error.ErrorCode;
import com.team01.ticketing.reservation.dto.MyReservationDetailResponse;
import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.dto.ReservationResponse;
import com.team01.ticketing.reservation.guard.MemberLock;
import com.team01.ticketing.reservation.guard.SeatGate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

// 트랜잭션 바깥에서 레디스 작업(회원 락, 좌석 문지기, 캐시 삭제)을 맡는 층
// 서비스 호출이 끝나면 커밋까지 끝난 상태라 그 뒤에 캐시를 지움. 그래서 @Transactional을 붙이지 않음
@Service
@RequiredArgsConstructor
public class ReservationFacade {

    private final ReservationService reservationService;
    private final ReservedSeatService reservedSeatService;
    private final SeatGate seatGate;
    private final MemberLock memberLock;

    public ReservationResponse reserve(Long memberId, ReservationCreateRequest request) {
        String token = UUID.randomUUID().toString();
        boolean memberLocked = memberLock.lock(memberId, token);
        try {
            return reserveWithSeatGate(memberId, request, token);
        } finally {
            if (memberLocked) {
                memberLock.unlock(memberId, token);
            }
        }
    }

    public MyReservationDetailResponse cancelMyReservation(Long memberId, Long reservationId) {
        MyReservationDetailResponse response = reservationService.cancelMyReservation(memberId, reservationId);
        reservedSeatService.evict(response.scheduleId());
        return response;
    }

    // 좌석을 잡은 요청만 예매로 보냄
    private ReservationResponse reserveWithSeatGate(Long memberId, ReservationCreateRequest request, String token) {
        if (seatGate.tryAcquire(request.seatIds(), token)) {
            return reserveHoldingSeats(memberId, request, token);
        }
        throw new BusinessException(ErrorCode.SEAT_ALREADY_RESERVED);
    }

    // 좌석을 잡은 채로 예매하고, 결과와 상관없이 해제
    private ReservationResponse reserveHoldingSeats(Long memberId, ReservationCreateRequest request, String token) {
        try {
            ReservationResponse response = reservationService.reserve(memberId, request);
            reservedSeatService.evict(response.scheduleId());
            return response;
        } finally {
            seatGate.release(request.seatIds(), token);
        }
    }
}
