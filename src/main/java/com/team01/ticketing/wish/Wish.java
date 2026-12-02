package com.team01.ticketing.wish;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "wish",
        uniqueConstraints = @UniqueConstraint(name = "uk_wish_member_performance", columnNames = {"member_id", "performance_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Wish {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "performance_id", nullable = false)
    private Long performanceId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static Wish create(Long memberId, Long performanceId, LocalDateTime now) {
        Wish wish = new Wish();
        wish.memberId = memberId;
        wish.performanceId = performanceId;
        wish.createdAt = now;
        return wish;
    }
}
