package com.team01.ticketing.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PerformanceRepository extends JpaRepository<Performance, Long> {

    List<Performance> findAllByOrderByIdAsc();

    @Query("""
            select p from Performance p
            where (lower(p.title) like lower(:pattern) escape '!'
                   or lower(p.venueName) like lower(:pattern) escape '!')
              and (:genre = ''
                   or p.genre = :genre
                   or (:genre = '기타' and (p.genre is null or p.genre = '')))
            order by p.id asc
            """)
    List<Performance> search(@Param("pattern") String pattern, @Param("genre") String genre);

    Optional<Performance> findByKopisId(String kopisId);

    @Modifying
    @Query("delete from Performance p where p.id = :performanceId")
    int deletePerformance(@Param("performanceId") Long performanceId);
}
