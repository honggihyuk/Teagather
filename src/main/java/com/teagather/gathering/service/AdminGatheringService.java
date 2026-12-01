package com.teagather.gathering.service;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.constant.AttendeeStatus;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.entity.*;
import com.teagather.gathering.repository.*;
import com.teagather.member.entity.Member;
import com.teagather.member.repository.MemberRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

// 관리자 : 모임 · 모임장/멤버 지정 · 일정 참여 인원 (InhaWorks 관리자 출퇴근 현황처럼 날짜별로 보고 체크한다)
//  관리자는 모임 안의 역할과 상관없이 모든 모임을 관리한다
//   - 모임장 지정 : 모임에 한 명. 새 모임장을 지정하면 이전 모임장은 운영진이 된다
//   - 멤버 지정   : 아이디로 넣기(나갔던 사람은 다시 활성) · 역할(운영진/멤버) · 내보내기(모임장 제외)
//   - 참여 인원   : 참석자 넣기/빼기 · 출석/불참 체크 · 정원 바꾸기 (룸 인원 · 현재 신청 수 안에서)
@Service
@RequiredArgsConstructor
public class AdminGatheringService {

    private final GatheringRepository gatheringRepository;
    private final GatheringMemberRepository memberRowRepository;
    private final GatheringPostRepository postRepository;
    private final GatheringEventRepository eventRepository;
    private final GatheringEventAttendeeRepository attendeeRepository;
    private final MemberRepository memberRepository;

    // ---------- 모임 ----------

    public record Row(Gathering gathering, long members, long posts, long events) {
    }

    @Transactional(readOnly = true)
    public List<Row> gatherings() {
        List<Gathering> list = gatheringRepository.findAll().stream()
                .sorted(Comparator.comparing(Gathering::isClosed).thenComparing(Gathering::getId, Comparator.reverseOrder())).toList();
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(Gathering::getId).toList();
        Map<Long, Long> members = GatheringService.toMap(memberRowRepository.countActiveByGathering(ids));
        Map<Long, Long> posts = GatheringService.toMap(postRepository.countByGathering(ids));
        return list.stream().map(g -> new Row(g, members.getOrDefault(g.getId(), 0L), posts.getOrDefault(g.getId(), 0L),
                eventRepository.countByGatheringIdAndCanceledFalse(g.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public Gathering gathering(Long gid) {
        return gatheringRepository.findById(gid).orElseThrow(() -> new EntityNotFoundException("모임을 찾을 수 없어요."));
    }

    @Transactional(readOnly = true)
    public List<GatheringMember> members(Long gid) {
        return memberRowRepository.findActive(gid);
    }

    // 모임장 지정 : 대상이 멤버가 아니면 먼저 넣는다. 이전 모임장 → 운영진
    @Transactional
    public void appointOwner(Long gid, Long memberId) {
        Gathering g = gathering(gid);
        GatheringMember target = ensureMember(g, customer(memberId));
        if (target.getRole() == GatheringRole.OWNER) return;
        for (GatheringMember m : memberRowRepository.findActive(gid)) {
            if (m.getRole() == GatheringRole.OWNER) m.setRole(GatheringRole.MANAGER);
        }
        target.setRole(GatheringRole.OWNER);
        g.setOwner(target.getMember());
    }

    // 멤버 넣기 (아이디) : 역할은 MANAGER / MEMBER, 모임장은 appointOwner 로
    @Transactional
    public void addMember(Long gid, String username, GatheringRole role) {
        Gathering g = gathering(gid);
        String u = username == null ? "" : username.strip();
        if (u.isEmpty()) throw new BusinessException("회원 아이디를 입력해 주세요.");
        Member m = memberRepository.findByUsername(u).orElseThrow(() -> new BusinessException("'" + u + "' 회원이 없어요."));
        if (role == GatheringRole.OWNER) {
            appointOwner(gid, m.getId());
            return;
        }
        GatheringMember row = memberRowRepository.findOne(gid, m.getId()).orElse(null);
        if (row != null && row.isActive()) throw new BusinessException(row.getDisplayName() + " 님은 이미 멤버예요.");
        GatheringMember joined = ensureMember(g, customer(m.getId()));
        joined.setRole(role == null ? GatheringRole.MEMBER : role);
    }

    @Transactional
    public void setRole(Long gid, Long rowId, GatheringRole role) {
        GatheringMember row = row(gid, rowId);
        if (role == GatheringRole.OWNER) {
            appointOwner(gid, row.getMember().getId());
            return;
        }
        if (row.getRole() == GatheringRole.OWNER) throw new BusinessException("모임장은 다른 사람을 모임장으로 지정하면 운영진이 돼요.");
        row.setRole(role);
    }

    @Transactional
    public void removeMember(Long gid, Long rowId) {
        GatheringMember row = row(gid, rowId);
        if (row.getRole() == GatheringRole.OWNER) throw new BusinessException("모임장은 내보낼 수 없어요. 다른 모임장을 먼저 지정해 주세요.");
        row.setActive(false);
        row.setRole(GatheringRole.MEMBER);
    }

    @Transactional
    public void setClosed(Long gid, boolean closed) {
        gathering(gid).setClosed(closed);
    }

    private GatheringMember ensureMember(Gathering g, Member m) {
        GatheringMember row = memberRowRepository.findOne(g.getId(), m.getId()).orElse(null);
        if (row == null) {
            row = GatheringMember.builder().gathering(g).member(m).role(GatheringRole.MEMBER).joinedAt(LocalDateTime.now()).build();
        } else if (!row.isActive()) {
            row.setActive(true);
            row.setRole(GatheringRole.MEMBER);
            row.setJoinedAt(LocalDateTime.now());
        }
        return memberRowRepository.saveAndFlush(row);
    }

    private GatheringMember row(Long gid, Long rowId) {
        return memberRowRepository.findById(rowId).filter(r -> r.getGathering().getId().equals(gid) && r.isActive())
                .orElseThrow(() -> new EntityNotFoundException("멤버를 찾을 수 없어요."));
    }

    private Member customer(Long id) {
        Member m = memberRepository.findById(id).orElseThrow(() -> new EntityNotFoundException("회원을 찾을 수 없어요."));
        if (m.isAdmin()) throw new BusinessException("관리자 계정은 모임 멤버가 될 수 없어요.");
        if (!m.isActive()) throw new BusinessException("정지된 회원이에요.");
        return m;
    }

    // ---------- 참여 인원 ----------

    public record EventLine(GatheringEvent event, long applied, long attended) {
        public boolean isFull() {
            return applied >= event.getCapacity();
        }
    }

    @Transactional(readOnly = true)
    public List<EventLine> eventsOn(LocalDate date) {
        List<GatheringEvent> events = eventRepository.findBetween(date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        if (events.isEmpty()) return List.of();
        List<Long> ids = events.stream().map(GatheringEvent::getId).toList();
        Map<Long, Long> applied = GatheringService.toMap(attendeeRepository.countByEvents(ids));
        Map<Long, Long> attended = GatheringService.toMap(attendeeRepository.countAttendedByEvents(ids));
        return events.stream().map(e -> new EventLine(e, applied.getOrDefault(e.getId(), 0L), attended.getOrDefault(e.getId(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public GatheringEvent event(Long eventId) {
        return eventRepository.findWithGathering(eventId).orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
    }

    @Transactional(readOnly = true)
    public List<GatheringEventAttendee> attendees(Long eventId) {
        return attendeeRepository.findByEvent(eventId);
    }

    // 넣을 수 있는 사람 : 그 모임의 멤버 중 아직 신청하지 않은 사람
    @Transactional(readOnly = true)
    public List<GatheringMember> candidates(GatheringEvent e) {
        Set<Long> already = new HashSet<>();
        attendeeRepository.findByEvent(e.getId()).forEach(a -> already.add(a.getMember().getId()));
        return memberRowRepository.findActive(e.getGathering().getId()).stream()
                .filter(m -> !already.contains(m.getMember().getId())).toList();
    }

    // 참석자 넣기 : 일정 행을 잠그고 정원을 확인한다 (사용자 신청과 같은 잠금)
    @Transactional
    public void addAttendee(Long eventId, Long memberId) {
        GatheringEvent e = eventRepository.findByIdForUpdate(eventId).filter(x -> !x.isCanceled())
                .orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
        GatheringMember gm = memberRowRepository.findOne(e.getGathering().getId(), memberId).filter(GatheringMember::isActive)
                .orElseThrow(() -> new BusinessException("이 모임의 멤버만 넣을 수 있어요. 모임 관리에서 먼저 멤버로 넣어 주세요."));
        if (attendeeRepository.existsByEventIdAndMemberId(eventId, memberId)) throw new BusinessException(gm.getDisplayName() + " 님은 이미 참석자예요.");
        if (attendeeRepository.countByEventId(eventId) >= e.getCapacity()) throw new BusinessException("정원(" + e.getCapacity() + "명)이 다 찼어요. 정원을 먼저 늘려 주세요.");
        attendeeRepository.save(GatheringEventAttendee.builder().event(e).member(gm.getMember()).joinedAt(LocalDateTime.now())
                .status(AttendeeStatus.APPLIED).addedByAdmin(true).build());
    }

    @Transactional
    public void removeAttendee(Long eventId, Long attendeeId) {
        GatheringEventAttendee a = attendee(eventId, attendeeId);
        attendeeRepository.delete(a);
    }

    @Transactional
    public void setStatus(Long eventId, Long attendeeId, AttendeeStatus status) {
        GatheringEventAttendee a = attendee(eventId, attendeeId);
        if (status != AttendeeStatus.APPLIED && a.getEvent().getStartAt().isAfter(LocalDateTime.now().plusHours(1))) {
            throw new BusinessException("출석·불참은 일정 시작 1시간 전부터 체크할 수 있어요.");
        }
        a.setStatus(status);
        a.setCheckedAt(status == AttendeeStatus.APPLIED ? null : LocalDateTime.now());
    }

    // 정원 : 현재 신청 수 이상, 룸 인원 이하
    @Transactional
    public void setCapacity(Long eventId, int capacity) {
        GatheringEvent e = eventRepository.findByIdForUpdate(eventId).orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
        if (capacity < 2 || capacity > 100) throw new BusinessException("정원은 2~100명이에요.");
        long applied = attendeeRepository.countByEventId(eventId);
        if (capacity < applied) throw new BusinessException("이미 " + applied + "명이 신청했어요. 그보다 작게 줄일 수 없어요.");
        if (e.getRoom() != null && capacity > e.getRoom().getCapacity()) {
            throw new BusinessException("'" + e.getRoom().getName() + "'은 " + e.getRoom().getCapacity() + "명까지예요.");
        }
        e.setCapacity(capacity);
    }

    private GatheringEventAttendee attendee(Long eventId, Long attendeeId) {
        return attendeeRepository.findById(attendeeId).filter(a -> a.getEvent().getId().equals(eventId))
                .orElseThrow(() -> new EntityNotFoundException("참석자를 찾을 수 없어요."));
    }
}
