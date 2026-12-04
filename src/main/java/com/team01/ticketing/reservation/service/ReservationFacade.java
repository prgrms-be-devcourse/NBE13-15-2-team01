package com.team01.ticketing.reservation.service;

import com.team01.ticketing.reservation.dto.MyReservationDetailResponse;
import com.team01.ticketing.reservation.dto.ReservationCreateRequest;
import com.team01.ticketing.reservation.dto.ReservationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 트랜잭션 바깥에서 레디스 작업을 맡는 층. 서비스 호출이 끝나면 커밋까지 끝난 상태라, 그 뒤에 캐시를 지움
// 트랜잭션을 붙이면 순서가 깨지므로 @Transactional을 붙이지 않음
@Service
@RequiredArgsConstructor
public class ReservationFacade {

    private final ReservationService reservationService;
    private final ReservedSeatService reservedSeatService;

    public ReservationResponse reserve(Long memberId, ReservationCreateRequest request) {
        ReservationResponse response = reservationService.reserve(memberId, request);
        reservedSeatService.evict(response.scheduleId());
        return response;
    }

    public MyReservationDetailResponse cancelMyReservation(Long memberId, Long reservationId) {
        MyReservationDetailResponse response = reservationService.cancelMyReservation(memberId, reservationId);
        reservedSeatService.evict(response.scheduleId());
        return response;
    }
}
