package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringEventAttendee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface GatheringEventAttendeeRepository extends JpaRepository<GatheringEventAttendee, Long> {

    long countByEventId(Long eventId);

    boolean existsByEventIdAndMemberId(Long eventId, Long memberId);

    @Modifying(flushAutomatically = true)
    @Query("delete from GatheringEventAttendee a where a.event.id = :eid and a.member.id = :mid")
    int deleteMine(@Param("eid") Long eventId, @Param("mid") Long memberId);

    @Query("select a.event.id, count(a) from GatheringEventAttendee a where a.event.id in :ids group by a.event.id")
    List<Object[]> countByEvents(@Param("ids") Collection<Long> eventIds);

    @Query("select a.event.id from GatheringEventAttendee a where a.member.id = :mid and a.event.id in :ids")
    List<Long> findMine(@Param("mid") Long memberId, @Param("ids") Collection<Long> eventIds);

    @Query("select a.event.id, count(a) from GatheringEventAttendee a where a.status = com.teagather.gathering.constant.AttendeeStatus.ATTENDED"
            + " and a.event.id in :ids group by a.event.id")
    List<Object[]> countAttendedByEvents(@Param("ids") Collection<Long> eventIds);

    @Query("select a from GatheringEventAttendee a join fetch a.member where a.event.id = :eid order by a.joinedAt, a.id")
    List<GatheringEventAttendee> findByEvent(@Param("eid") Long eventId);
}
