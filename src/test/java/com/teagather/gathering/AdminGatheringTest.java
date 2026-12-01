package com.teagather.gathering;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.constant.AttendeeStatus;
import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.dto.EventForm;
import com.teagather.gathering.dto.GatheringForm;
import com.teagather.gathering.entity.CafeRoom;
import com.teagather.gathering.entity.GatheringEvent;
import com.teagather.gathering.entity.GatheringMember;
import com.teagather.gathering.repository.CafeRoomRepository;
import com.teagather.gathering.repository.GatheringEventAttendeeRepository;
import com.teagather.gathering.repository.GatheringEventRepository;
import com.teagather.gathering.service.*;
import com.teagather.member.constant.MemberRole;
import com.teagather.member.entity.Member;
import com.teagather.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 관리자 모임 기능 : 룸 겹침 · 룸 인원 · 동시 예약 · 모임장/멤버 지정 · 참여 인원 · 관리자 화면
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gadmin;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.seed.enabled=false",
        "app.analysis.run-on-startup=false",
        "app.analysis.cron=-",
        "app.gathering.upload-dir=build/test-uploads/gathering"
})
class AdminGatheringTest {

    @Autowired WebApplicationContext context;
    @Autowired GatheringService gatheringService;
    @Autowired GatheringEventService eventService;
    @Autowired RoomReservationService reservationService;
    @Autowired AdminGatheringService adminService;
    @Autowired MemberRepository memberRepository;
    @Autowired CafeRoomRepository roomRepository;
    @Autowired GatheringEventRepository eventRepository;
    @Autowired GatheringEventAttendeeRepository attendeeRepository;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    Member member(String prefix) {
        return memberRepository.save(Member.builder().username(prefix + UUID.randomUUID().toString().substring(0, 8)).password("x")
                .name(prefix).role(MemberRole.CUSTOMER).created(LocalDateTime.now()).build());
    }

    CafeRoom room(int capacity) {
        return roomRepository.save(CafeRoom.builder().name("룸" + UUID.randomUUID().toString().substring(0, 6)).capacity(capacity).sortOrder(0).build());
    }

    Long gathering(Member owner) {
        GatheringForm f = new GatheringForm();
        f.setName("모임");
        f.setCategory(GatheringCategory.HOBBY);
        return gatheringService.create(owner.getId(), f);
    }

    LocalDateTime day(int plusDays, int hour, int minute) {
        return LocalDate.now().plusDays(plusDays).atTime(LocalTime.of(hour, minute));
    }

    Long event(Long gid, Member owner, Long roomId, LocalDateTime start, int minutes, int capacity) {
        EventForm f = new EventForm();
        f.setTitle("일정");
        f.setStartAt(start);
        f.setDurationMinutes(minutes);
        f.setCapacity(capacity);
        f.setRoomId(roomId);
        return eventService.create(gid, owner.getId(), f);
    }

    @Test
    void 같은_룸_같은_시간은_겹치면_거절하고_맞닿으면_허용() {
        Member owner = member("own");
        Long gid = gathering(owner);
        CafeRoom r = room(10);
        event(gid, owner, r.getId(), day(3, 14, 0), 120, 8);                     // 14:00–16:00

        assertThatThrownBy(() -> event(gid, owner, r.getId(), day(3, 15, 0), 120, 8))   // 15:00–17:00 겹침
                .isInstanceOf(BusinessException.class).hasMessageContaining("이미 예약");
        assertThatThrownBy(() -> event(gid, owner, r.getId(), day(3, 13, 0), 300, 8))   // 13:00–18:00 감쌈
                .isInstanceOf(BusinessException.class);
        assertThat(event(gid, owner, r.getId(), day(3, 16, 0), 60, 8)).isNotNull();   // 16:00 시작 : 맞닿음은 괜찮다
        assertThat(event(gid, owner, room(10).getId(), day(3, 14, 30), 60, 8)).isNotNull();   // 다른 룸은 괜찮다
        assertThat(event(gid, owner, null, day(3, 14, 30), 60, 8)).isNotNull();       // 룸 없이는 괜찮다
    }

    @Test
    void 일정_정원이_룸_인원보다_크면_배정할_수_없다() {
        Member owner = member("own");
        Long gid = gathering(owner);
        Long eid = event(gid, owner, null, day(2, 10, 0), 60, 12);
        CafeRoom small = room(8);
        assertThatThrownBy(() -> reservationService.assign(eid, small.getId(), day(2, 10, 0), day(2, 11, 0)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("8명까지");
        assertThatThrownBy(() -> reservationService.assign(eid, room(20).getId(), day(2, 11, 0), day(2, 10, 0)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("늦어야");
    }

    @Test
    void 같은_룸을_동시에_잡아도_하나만_된다() throws Exception {
        Member owner = member("own");
        Long gid = gathering(owner);
        CafeRoom r = room(10);
        List<Long> events = new ArrayList<>();
        for (int i = 0; i < 6; i++) events.add(event(gid, owner, null, day(5, 9, 0), 60, 5));

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger(), rejected = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (Long eid : events) {
            fs.add(pool.submit(() -> {
                go.await();
                try {
                    reservationService.assign(eid, r.getId(), day(5, 19, 0), day(5, 21, 0));
                    ok.incrementAndGet();
                } catch (BusinessException e) {
                    rejected.incrementAndGet();
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : fs) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(ok.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(5);
        assertThat(eventRepository.findOverlaps(r.getId(), day(5, 19, 0), day(5, 21, 0), -1L)).hasSize(1);
    }

    @Test
    void 저장된_데이터의_겹침을_주간표에서_찾아낸다() {
        CafeRoom r = CafeRoom.builder().id(1L).name("룸").capacity(10).build();
        GatheringEvent a = GatheringEvent.builder().id(1L).room(r).startAt(day(1, 14, 0)).endAt(day(1, 16, 0)).build();
        GatheringEvent b = GatheringEvent.builder().id(2L).room(r).startAt(day(1, 15, 0)).endAt(day(1, 17, 0)).build();
        GatheringEvent c = GatheringEvent.builder().id(3L).room(r).startAt(day(1, 17, 0)).endAt(day(1, 18, 0)).build();
        assertThat(RoomReservationService.conflictIds(List.of(a, b, c))).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void 월별_캘린더는_월요일부터_6주_안에_그달_예약을_센다() {
        Member owner = member("own");
        Long gid = gathering(owner);
        CafeRoom r = room(10);
        java.time.YearMonth ym = java.time.YearMonth.now().plusMonths(2);
        event(gid, owner, r.getId(), ym.atDay(10).atTime(14, 0), 60, 5);
        event(gid, owner, null, ym.atDay(11).atTime(14, 0), 60, 5);
        event(gid, owner, r.getId(), ym.plusMonths(1).atDay(1).atTime(14, 0), 60, 5);   // 다음 달 : 마지막 주 칸에 보일 수는 있지만 세지 않는다

        RoomReservationService.Month all = reservationService.month(ym, null);
        assertThat(all.weeks()).allSatisfy(w -> assertThat(w).hasSize(7));
        assertThat(all.weeks().get(0).get(0).date().getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);
        assertThat(all.total()).isEqualTo(2);
        assertThat(all.unassigned()).isEqualTo(1);
        assertThat(reservationService.month(ym, r.getId()).total()).isEqualTo(1);   // 룸 필터 : 미배정 제외
    }

    @Test
    void 관리자가_모임장과_멤버를_지정한다() {
        Member owner = member("own");
        Member next = member("next");
        Member m = member("mem");
        Long gid = gathering(owner);

        adminService.addMember(gid, m.getUsername(), GatheringRole.MANAGER);
        assertThat(gatheringService.requireMember(gid, m.getId()).getRole()).isEqualTo(GatheringRole.MANAGER);
        assertThatThrownBy(() -> adminService.addMember(gid, m.getUsername(), GatheringRole.MEMBER)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> adminService.addMember(gid, "없는아이디", GatheringRole.MEMBER)).isInstanceOf(BusinessException.class);

        // 멤버가 아닌 사람을 모임장으로 : 넣으면서 지정, 이전 모임장은 운영진
        adminService.addMember(gid, next.getUsername(), GatheringRole.OWNER);
        assertThat(adminService.gathering(gid).getOwner().getId()).isEqualTo(next.getId());
        assertThat(gatheringService.requireMember(gid, owner.getId()).getRole()).isEqualTo(GatheringRole.MANAGER);
        assertThat(adminService.members(gid).stream().filter(x -> x.getRole() == GatheringRole.OWNER)).hasSize(1);

        GatheringMember ownerRow = gatheringService.requireMember(gid, next.getId());
        assertThatThrownBy(() -> adminService.removeMember(gid, ownerRow.getId())).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> adminService.setRole(gid, ownerRow.getId(), GatheringRole.MEMBER)).isInstanceOf(BusinessException.class);

        // 역할 목록에서 모임장으로 바꾸기
        adminService.setRole(gid, gatheringService.requireMember(gid, m.getId()).getId(), GatheringRole.OWNER);
        assertThat(adminService.gathering(gid).getOwner().getId()).isEqualTo(m.getId());
        assertThat(adminService.members(gid).stream().filter(x -> x.getRole() == GatheringRole.OWNER)).hasSize(1);
    }

    @Test
    void 참여_인원_관리() {
        Member owner = member("own");
        Member a = member("a");
        Member outsider = member("out");
        Long gid = gathering(owner);
        gatheringService.join(gid, a.getId(), null, null);
        CafeRoom r = room(3);
        Long eid = event(gid, owner, r.getId(), day(1, 18, 0), 60, 2);

        assertThatThrownBy(() -> adminService.addAttendee(eid, outsider.getId())).isInstanceOf(BusinessException.class).hasMessageContaining("멤버");
        adminService.addAttendee(eid, owner.getId());
        adminService.addAttendee(eid, a.getId());
        Member late = member("late");
        gatheringService.join(gid, late.getId(), null, null);
        assertThatThrownBy(() -> adminService.addAttendee(eid, late.getId())).isInstanceOf(BusinessException.class).hasMessageContaining("정원");

        // 정원 : 신청 수 미만 · 룸 인원 초과는 안 된다
        assertThatThrownBy(() -> adminService.setCapacity(eid, 1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> adminService.setCapacity(eid, 4)).isInstanceOf(BusinessException.class).hasMessageContaining("3명까지");
        adminService.setCapacity(eid, 3);
        adminService.addAttendee(eid, late.getId());

        // 출석 체크 : 내일 일정은 아직 안 된다, 지금 시작하는 일정은 된다
        Long aid = adminService.attendees(eid).get(0).getId();
        assertThatThrownBy(() -> adminService.setStatus(eid, aid, AttendeeStatus.ATTENDED)).isInstanceOf(BusinessException.class);
        GatheringEvent e = eventRepository.findById(eid).orElseThrow();
        e.setStartAt(LocalDateTime.now().plusMinutes(10));
        e.setEndAt(LocalDateTime.now().plusMinutes(70));
        eventRepository.save(e);
        adminService.setStatus(eid, aid, AttendeeStatus.ATTENDED);
        assertThat(attendeeRepository.findById(aid).orElseThrow().getStatus()).isEqualTo(AttendeeStatus.ATTENDED);
        assertThat(attendeeRepository.findById(aid).orElseThrow().getCheckedAt()).isNotNull();

        adminService.removeAttendee(eid, aid);
        assertThat(attendeeRepository.countByEventId(eid)).isEqualTo(2);
    }

    @Test
    void 관리자_화면이_그려지고_고객은_들어올_수_없다() throws Exception {
        Member owner = member("own");
        Long gid = gathering(owner);
        CafeRoom r = room(10);
        Long eid = event(gid, owner, r.getId(), day(1, 14, 0), 120, 5);
        event(gid, owner, null, day(2, 14, 0), 120, 5);       // 미배정

        String[] pages = {"/admin/rooms", "/admin/rooms?week=" + LocalDate.now().plusDays(7),
                "/admin/rooms/month", "/admin/rooms/month?month=" + java.time.YearMonth.now().plusMonths(1) + "&room=" + r.getId(),
                "/admin/rooms/month?room=999999", "/admin/events",
                "/admin/events?date=" + LocalDate.now().plusDays(1), "/admin/events/" + eid, "/admin/gatherings", "/admin/gatherings/" + gid};
        for (String url : pages) {
            mvc.perform(get(url).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        }
        // 고객 계정 : 관리자 체인이 403 (accessDeniedPage 로 forward), 로그인 안 하면 관리자 로그인으로
        mvc.perform(get("/admin/rooms").with(user(owner.getUsername()).roles("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/gatherings")).andExpect(status().is3xxRedirection());
        // 고객 일정 만들기 화면에 룸 선택이 나온다
        mvc.perform(get("/gatherings/" + gid + "/events/new").with(user(owner.getUsername()))).andExpect(status().isOk());
    }
}
