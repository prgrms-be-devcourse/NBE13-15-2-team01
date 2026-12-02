package com.team01.ticketing.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false, unique = true)
    private Long reservationId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false)
    private int amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "card_last4", nullable = false, length = 4)
    private String cardLast4;

    @Column(name = "paid_at", nullable = false)
    private LocalDateTime paidAt;

    public static Payment paid(Long reservationId, Long memberId, int amount, String cardNumber, LocalDateTime now) {
        Payment payment = new Payment();
        payment.reservationId = reservationId;
        payment.memberId = memberId;
        payment.amount = amount;
        payment.status = PaymentStatus.PAID;
        payment.cardLast4 = cardNumber.substring(cardNumber.length() - 4);
        payment.paidAt = now;
        return payment;
    }

    public String maskedCardNumber() {
        return "**** **** **** " + cardLast4;
    }
}
