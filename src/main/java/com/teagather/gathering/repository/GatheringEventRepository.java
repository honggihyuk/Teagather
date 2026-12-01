package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface GatheringEventRepository extends JpaRepository<GatheringEvent, Long> {

    // 다가오는 일정 (가까운 순)
    @Query("select e from GatheringEvent e where e.gathering.id = :gid and e.canceled = false and e.startAt >= :from order by e.startAt, e.id")
    List<GatheringEvent> findUpcoming(@Param("gid") Long gatheringId, @Param("from") LocalDateTime from, Pageable pageable);

    // 지난 일정 (최근 순)
    @Query("select e from GatheringEvent e where e.gathering.id = :gid and e.canceled = false and e.startAt < :from order by e.startAt desc, e.id desc")
    List<GatheringEvent> findPast(@Param("gid") Long gatheringId, @Param("from") LocalDateTime from, Pageable pageable);

    long countByGatheringIdAndCanceledFalse(Long gatheringId);

    // 참석 신청 : 이 행을 잠가 같은 일정의 신청을 한 줄로 세운다 (정원 초과 방지)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from GatheringEvent e where e.id = :id and e.gathering.id = :gid")
    Optional<GatheringEvent> findForUpdate(@Param("id") Long id, @Param("gid") Long gatheringId);

    Optional<GatheringEvent> findByIdAndGatheringId(Long id, Long gatheringId);

    // 같은 룸에서 [start, end) 와 겹치는 일정 (나 자신 제외). 룸이 있는 일정은 endAt 이 항상 채워져 있다
    @Query("select e from GatheringEvent e join fetch e.gathering where e.room.id = :rid and e.canceled = false and e.id <> :self"
            + " and e.startAt < :end and e.endAt > :start order by e.startAt")
    List<GatheringEvent> findOverlaps(@Param("rid") Long roomId, @Param("start") LocalDateTime start,
                                      @Param("end") LocalDateTime end, @Param("self") Long selfId);

    // 관리자 주간표 · 날짜별 : 기간 안에 시작하는 모든 모임의 일정
    @Query("select e from GatheringEvent e join fetch e.gathering left join fetch e.room"
            + " where e.canceled = false and e.startAt >= :from and e.startAt < :to order by e.startAt, e.id")
    List<GatheringEvent> findBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from GatheringEvent e where e.id = :id")
    Optional<GatheringEvent> findByIdForUpdate(@Param("id") Long id);

    @Query("select e from GatheringEvent e join fetch e.gathering left join fetch e.room where e.id = :id")
    Optional<GatheringEvent> findWithGathering(@Param("id") Long id);
}
