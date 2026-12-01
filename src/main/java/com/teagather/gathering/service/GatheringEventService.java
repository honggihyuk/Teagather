package com.teagather.gathering.service;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.dto.EventForm;
import com.teagather.gathering.dto.EventRow;
import com.teagather.gathering.entity.GatheringEvent;
import com.teagather.gathering.entity.GatheringEventAttendee;
import com.teagather.gathering.entity.GatheringMember;
import com.teagather.gathering.repository.GatheringEventAttendeeRepository;
import com.teagather.gathering.repository.GatheringEventRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 모임 일정 : 만들기(운영진) · 참석 신청/취소(멤버) · 일정 취소(운영진)
//  정원 : 참석 신청은 일정 행을 PESSIMISTIC_WRITE 로 잠근 뒤 인원을 센다 → 동시에 몰려도 정원을 넘지 않는다
@Service
@RequiredArgsConstructor
public class GatheringEventService {

    private final GatheringService gatheringService;
    private final GatheringEventRepository eventRepository;
    private final GatheringEventAttendeeRepository attendeeRepository;
    private final RoomReservationService reservationService;

    @Transactional(readOnly = true)
    public List<EventRow> upcoming(Long gid, Long meId, int limit) {
        return rows(eventRepository.findUpcoming(gid, LocalDateTime.now(), PageRequest.of(0, limit)), meId);
    }

    @Transactional(readOnly = true)
    public List<EventRow> past(Long gid, Long meId, int limit) {
        return rows(eventRepository.findPast(gid, LocalDateTime.now(), PageRequest.of(0, limit)), meId);
    }

    @Transactional(readOnly = true)
    public long count(Long gid) {
        return eventRepository.countByGatheringIdAndCanceledFalse(gid);
    }

    private List<EventRow> rows(List<GatheringEvent> events, Long meId) {
        if (events.isEmpty()) return List.of();
        List<Long> ids = events.stream().map(GatheringEvent::getId).toList();
        Map<Long, Long> counts = GatheringService.toMap(attendeeRepository.countByEvents(ids));
        Set<Long> mine = meId == null ? Set.of() : new HashSet<>(attendeeRepository.findMine(meId, ids));
        return events.stream().map(e -> new EventRow(e, counts.getOrDefault(e.getId(), 0L), mine.contains(e.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<GatheringEventAttendee> attendees(Long gid, Long eventId) {
        event(gid, eventId);
        return attendeeRepository.findByEvent(eventId);
    }

    // 룸을 고르면 룸을 잠그고 겹침·인원을 확인한 뒤 저장한다 (관리자 룸 예약과 같은 규칙)
    @Transactional
    public Long create(Long gid, Long meId, EventForm form) {
        GatheringMember me = gatheringService.requireStaff(gid, meId);
        GatheringEvent e = GatheringEvent.builder().gathering(me.getGathering())
                .title(form.getTitle().strip()).description(GatheringService.blankToNull(form.getDescription()))
                .place(GatheringService.blankToNull(form.getPlace()))
                .capacity(form.getCapacity()).createdBy(me.getMember()).created(LocalDateTime.now()).build();
        reservationService.reserve(e, form.getRoomId(), form.getStartAt(), form.getStartAt().plusMinutes(form.getDurationMinutes()));
        return eventRepository.save(e).getId();
    }

    // 참석 신청 : 잠금 → 이미 신청? → 지난 일정? → 정원? → 저장
    @Transactional
    public void attend(Long gid, Long eventId, Long meId) {
        GatheringMember me = gatheringService.requireMember(gid, meId);
        GatheringEvent e = eventRepository.findForUpdate(eventId, gid)
                .filter(x -> !x.isCanceled())
                .orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
        if (attendeeRepository.existsByEventIdAndMemberId(eventId, meId)) return;     // 두 번 눌러도 한 번
        if (!e.getStartAt().isAfter(LocalDateTime.now())) throw new BusinessException("이미 끝난 일정이에요.");
        if (attendeeRepository.countByEventId(eventId) >= e.getCapacity()) throw new BusinessException("정원이 다 찼어요.");
        attendeeRepository.save(GatheringEventAttendee.builder().event(e).member(me.getMember()).joinedAt(LocalDateTime.now())
                .status(com.teagather.gathering.constant.AttendeeStatus.APPLIED).build());
    }

    @Transactional
    public void cancelAttend(Long gid, Long eventId, Long meId) {
        gatheringService.requireMember(gid, meId);
        GatheringEvent e = eventRepository.findForUpdate(eventId, gid)
                .orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
        if (!e.getStartAt().isAfter(LocalDateTime.now())) throw new BusinessException("끝난 일정은 취소할 수 없어요.");
        attendeeRepository.deleteMine(eventId, meId);
    }

    @Transactional
    public void cancelEvent(Long gid, Long eventId, Long meId) {
        gatheringService.requireStaff(gid, meId);
        event(gid, eventId).setCanceled(true);
    }

    private GatheringEvent event(Long gid, Long eventId) {
        return eventRepository.findByIdAndGatheringId(eventId, gid).filter(e -> !e.isCanceled())
                .orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
    }
}
