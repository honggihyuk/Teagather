package com.teagather.gathering.service;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.entity.CafeRoom;
import com.teagather.gathering.entity.GatheringEvent;
import com.teagather.gathering.repository.CafeRoomRepository;
import com.teagather.gathering.repository.GatheringEventAttendeeRepository;
import com.teagather.gathering.repository.GatheringEventRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

// 룸 예약 : 한 룸에는 같은 시간에 모임 일정 하나만
//  [동시성] 배정할 때 룸 행을 SELECT … FOR UPDATE 로 잠근 뒤 겹침을 확인하고 저장한다.
//          같은 룸을 두 사람이 동시에 잡아도 두 번째 요청은 첫 번째가 커밋될 때까지 기다렸다가 겹침으로 거절된다.
//  겹침 기준 : [시작, 끝) — 14:00~16:00 과 16:00~18:00 은 겹치지 않는다
@Service
@RequiredArgsConstructor
public class RoomReservationService {

    public static final int MAX_HOURS = 12;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("M.d HH:mm");

    private final CafeRoomRepository roomRepository;
    private final GatheringEventRepository eventRepository;
    private final GatheringEventAttendeeRepository attendeeRepository;

    // ---------- 룸 ----------

    @Transactional(readOnly = true)
    public List<CafeRoom> rooms() {
        return roomRepository.findAllByOrderBySortOrderAscIdAsc();
    }

    @Transactional(readOnly = true)
    public List<CafeRoom> activeRooms() {
        return roomRepository.findByActiveTrueOrderBySortOrderAscIdAsc();
    }

    @Transactional
    public void addRoom(String name, int capacity, String description) {
        String n = checkRoom(name, capacity, description);
        if (roomRepository.existsByName(n)) throw new BusinessException("같은 이름의 룸이 있어요.");
        int next = rooms().stream().mapToInt(CafeRoom::getSortOrder).max().orElse(-1) + 1;
        roomRepository.save(CafeRoom.builder().name(n).capacity(capacity).description(GatheringService.blankToNull(description))
                .sortOrder(next).build());
    }

    @Transactional
    public void updateRoom(Long id, String name, int capacity, String description, boolean active) {
        String n = checkRoom(name, capacity, description);
        CafeRoom r = roomRepository.findForUpdate(id).orElseThrow(() -> new EntityNotFoundException("룸을 찾을 수 없어요."));
        if (!r.getName().equals(n) && roomRepository.existsByName(n)) throw new BusinessException("같은 이름의 룸이 있어요.");
        // 정원을 줄일 때 : 이미 배정된 앞으로의 일정 정원보다 작아지면 막는다
        if (capacity < r.getCapacity()) {
            Optional<GatheringEvent> big = eventRepository.findBetween(LocalDateTime.now(), LocalDateTime.now().plusYears(5)).stream()
                    .filter(e -> e.getRoom() != null && e.getRoom().getId().equals(id) && e.getCapacity() > capacity).findFirst();
            if (big.isPresent()) {
                throw new BusinessException("'" + big.get().getTitle() + "' 일정 정원(" + big.get().getCapacity() + "명)보다 작게 줄일 수 없어요.");
            }
        }
        r.setName(n);
        r.setCapacity(capacity);
        r.setDescription(GatheringService.blankToNull(description));
        r.setActive(active);
    }

    private static String checkRoom(String name, int capacity, String description) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty()) throw new BusinessException("룸 이름을 입력해 주세요.");
        if (n.length() > 30) throw new BusinessException("룸 이름은 30자까지예요.");
        if (capacity < 2 || capacity > 100) throw new BusinessException("룸 인원은 2~100명이에요.");
        if (description != null && description.strip().length() > 60) throw new BusinessException("설명은 60자까지예요.");
        return n;
    }

    // ---------- 배정 ----------

    // 일정에 룸·시간을 잡는다 (이 메서드를 부르는 트랜잭션 안에서 룸 잠금이 유지된다)
    //  roomId == null → 룸 없이 시간만
    @Transactional
    public void reserve(GatheringEvent e, Long roomId, LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) throw new BusinessException("시작·끝 시간을 입력해 주세요.");
        if (!end.isAfter(start)) throw new BusinessException("끝 시간은 시작 시간보다 늦어야 해요.");
        if (Duration.between(start, end).toHours() >= MAX_HOURS) throw new BusinessException("한 번에 " + MAX_HOURS + "시간 미만으로만 잡을 수 있어요.");
        if (roomId == null) {
            e.setRoom(null);
            e.setStartAt(start);
            e.setEndAt(end);
            return;
        }
        CafeRoom room = roomRepository.findForUpdate(roomId).orElseThrow(() -> new EntityNotFoundException("룸을 찾을 수 없어요."));
        boolean sameRoom = e.getRoom() != null && e.getRoom().getId().equals(roomId);
        if (!room.isActive() && !sameRoom) throw new BusinessException("'" + room.getName() + "'은 지금 쓰지 않는 룸이에요.");
        if (e.getCapacity() > room.getCapacity()) {
            throw new BusinessException("'" + room.getName() + "'은 " + room.getCapacity() + "명까지예요. 일정 정원(" + e.getCapacity() + "명)을 줄이거나 더 큰 룸을 골라 주세요.");
        }
        List<GatheringEvent> overlaps = eventRepository.findOverlaps(roomId, start, end, e.getId() == null ? -1L : e.getId());
        if (!overlaps.isEmpty()) {
            GatheringEvent o = overlaps.get(0);
            throw new BusinessException("'" + room.getName() + "'은 그 시간에 이미 예약이 있어요 : " + o.getGathering().getName()
                    + " · " + o.getTitle() + " (" + o.getStartAt().format(TIME) + "–" + o.getEnd().toLocalTime() + ")");
        }
        e.setRoom(room);
        e.setStartAt(start);
        e.setEndAt(end);
    }

    @Transactional
    public void assign(Long eventId, Long roomId, LocalDateTime start, LocalDateTime end) {
        GatheringEvent e = eventRepository.findByIdForUpdate(eventId).filter(x -> !x.isCanceled())
                .orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
        reserve(e, roomId, start, end);
    }

    @Transactional
    public void unassign(Long eventId) {
        GatheringEvent e = eventRepository.findById(eventId).orElseThrow(() -> new EntityNotFoundException("일정을 찾을 수 없어요."));
        e.setRoom(null);
    }

    // ---------- 주간표 (InhaWorks 관리자 스케줄 : 줄 × 월~일 7칸) ----------

    public record Slot(GatheringEvent event, long attendees, boolean conflict) {
    }

    public record RoomRow(CafeRoom room, List<List<Slot>> days, int count, String tone) {
    }

    // 룸 색 : 룸 순서대로 돌려 쓴다 (주간표 · 월별 캘린더 · 범례가 같은 색)
    private static final String[] TONES = {"brown", "green", "orange", "pink", "yellow", "cream"};

    @Transactional(readOnly = true)
    public Map<Long, String> roomTones() {
        Map<Long, String> m = new LinkedHashMap<>();
        List<CafeRoom> all = rooms();
        for (int i = 0; i < all.size(); i++) m.put(all.get(i).getId(), TONES[i % TONES.length]);
        return m;
    }

    public record Week(LocalDate monday, List<LocalDate> days, List<RoomRow> rows, List<Slot> unassigned, List<Slot> conflicts) {
    }

    public static LocalDate weekStart(LocalDate d) {
        return (d == null ? LocalDate.now() : d).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    @Transactional(readOnly = true)
    public Week week(LocalDate anyDay) {
        LocalDate monday = weekStart(anyDay);
        List<LocalDate> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) days.add(monday.plusDays(i));
        List<GatheringEvent> events = eventRepository.findBetween(monday.atStartOfDay(), monday.plusDays(7).atStartOfDay());
        Map<Long, Long> counts = events.isEmpty() ? Map.of()
                : GatheringService.toMap(attendeeRepository.countByEvents(events.stream().map(GatheringEvent::getId).toList()));
        Set<Long> conflictIds = conflictIds(events);

        List<RoomRow> rows = new ArrayList<>();
        Map<Long, String> tones = roomTones();
        Map<Long, List<GatheringEvent>> byRoom = events.stream().filter(e -> e.getRoom() != null)
                .collect(Collectors.groupingBy(e -> e.getRoom().getId()));
        for (CafeRoom r : rooms()) {
            List<GatheringEvent> mine = byRoom.getOrDefault(r.getId(), List.of());
            if (!r.isActive() && mine.isEmpty()) continue;      // 쓰지 않는 룸은 예약이 있을 때만
            List<List<Slot>> cells = new ArrayList<>();
            for (LocalDate d : days) {
                cells.add(mine.stream().filter(e -> e.getStartAt().toLocalDate().equals(d))
                        .map(e -> new Slot(e, counts.getOrDefault(e.getId(), 0L), conflictIds.contains(e.getId()))).toList());
            }
            rows.add(new RoomRow(r, cells, mine.size(), tones.get(r.getId())));
        }
        List<Slot> unassigned = events.stream().filter(e -> e.getRoom() == null)
                .map(e -> new Slot(e, counts.getOrDefault(e.getId(), 0L), false)).toList();
        List<Slot> conflicts = events.stream().filter(e -> conflictIds.contains(e.getId()))
                .map(e -> new Slot(e, counts.getOrDefault(e.getId(), 0L), true)).toList();
        return new Week(monday, days, rows, unassigned, conflicts);
    }

    // ---------- 월별 캘린더 (InhaWorks 관리자 스케줄 캘린더 : 월~일 6주 칸, 칸마다 예약) ----------

    public record Day(LocalDate date, boolean inMonth, List<Slot> slots) {
    }

    public record Month(YearMonth month, List<List<Day>> weeks, int total, int unassigned, int conflicts) {
    }

    // roomId == null → 모든 룸 + 미배정 일정, 값이 있으면 그 룸만
    @Transactional(readOnly = true)
    public Month month(YearMonth ym, Long roomId) {
        LocalDate gridStart = weekStart(ym.atDay(1));
        LocalDate gridEnd = ym.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).plusDays(1);
        List<GatheringEvent> all = eventRepository.findBetween(gridStart.atStartOfDay(), gridEnd.atStartOfDay());
        Set<Long> conflictIds = conflictIds(all);          // 겹침은 필터 전 전체 기준
        List<GatheringEvent> events = roomId == null ? all
                : all.stream().filter(e -> e.getRoom() != null && e.getRoom().getId().equals(roomId)).toList();
        Map<Long, Long> counts = events.isEmpty() ? Map.of()
                : GatheringService.toMap(attendeeRepository.countByEvents(events.stream().map(GatheringEvent::getId).toList()));
        Map<LocalDate, List<Slot>> byDay = new HashMap<>();
        for (GatheringEvent e : events) {
            byDay.computeIfAbsent(e.getStartAt().toLocalDate(), k -> new ArrayList<>())
                    .add(new Slot(e, counts.getOrDefault(e.getId(), 0L), conflictIds.contains(e.getId())));
        }
        List<List<Day>> weeks = new ArrayList<>();
        for (LocalDate d = gridStart; d.isBefore(gridEnd); d = d.plusDays(7)) {
            List<Day> week = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                LocalDate day = d.plusDays(i);
                week.add(new Day(day, YearMonth.from(day).equals(ym), byDay.getOrDefault(day, List.of())));
            }
            weeks.add(week);
        }
        List<GatheringEvent> inMonth = events.stream().filter(e -> YearMonth.from(e.getStartAt()).equals(ym)).toList();
        return new Month(ym, weeks, inMonth.size(), (int) inMonth.stream().filter(e -> e.getRoom() == null).count(),
                (int) inMonth.stream().filter(e -> conflictIds.contains(e.getId())).count());
    }

    // 이미 저장된 데이터에서 겹친 일정 (규칙이 생기기 전 데이터, DB 를 직접 고친 경우를 잡아낸다)
    public static Set<Long> conflictIds(List<GatheringEvent> events) {
        Set<Long> ids = new HashSet<>();
        Map<Long, List<GatheringEvent>> byRoom = events.stream().filter(e -> e.getRoom() != null)
                .collect(Collectors.groupingBy(e -> e.getRoom().getId()));
        for (List<GatheringEvent> list : byRoom.values()) {
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    GatheringEvent a = list.get(i), b = list.get(j);
                    if (a.getStartAt().isBefore(b.getEnd()) && b.getStartAt().isBefore(a.getEnd())) {
                        ids.add(a.getId());
                        ids.add(b.getId());
                    }
                }
            }
        }
        return ids;
    }
}
