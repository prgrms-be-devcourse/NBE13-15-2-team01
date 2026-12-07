package com.team01.ticketing.wish;

import com.team01.ticketing.performance.Performance;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WishRepository extends JpaRepository<Wish, Long> {

    boolean existsByMemberIdAndPerformanceId(Long memberId, Long performanceId);

    @Modifying
    @Query("delete from Wish w where w.memberId = :memberId and w.performanceId = :performanceId")
    int deleteWish(@Param("memberId") Long memberId, @Param("performanceId") Long performanceId);

    @Query("""
            select p from Performance p, Wish w
            where w.performanceId = p.id and w.memberId = :memberId
            order by w.id desc
            """)
    List<Performance> findWishedPerformances(@Param("memberId") Long memberId);
}
