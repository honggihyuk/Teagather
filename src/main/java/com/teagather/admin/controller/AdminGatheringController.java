package com.teagather.admin.controller;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.constant.AttendeeStatus;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.entity.GatheringEvent;
import com.teagather.gathering.service.AdminGatheringService;
import com.teagather.gathering.service.RoomReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

// 관리자 : 모임 (InhaWorks attendance 모듈의 관리자 화면 구성을 따른다)
//  /admin/rooms     룸 예약 — 룸 × 월~일 주간표 (InhaWorks 스케줄 리스트), 겹침 표시, 미배정 일정 배정, 룸 관리
//  /admin/events    참여 인원 — 날짜별 일정 (InhaWorks 출퇴근 현황), 일정별 참석자 넣기/빼기 · 출석/불참 · 정원
//  /admin/gatherings 모임 — 모임장 지정 · 멤버 넣기/역할/내보내기 · 닫기/다시 열기
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin")
public class AdminGatheringController {

    private final RoomReservationService reservationService;
    private final AdminGatheringService adminService;

    // ---------- 룸 예약 ----------

    @GetMapping("/rooms")
    public String rooms(@RequestParam(value = "week", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week,
                        Model model) {
        model.addAttribute("week", reservationService.week(week));
        model.addAttribute("rooms", reservationService.rooms());
        model.addAttribute("activeRooms", reservationService.activeRooms());
        model.addAttribute("tones", reservationService.roomTones());
        return "admin/rooms";
    }

    // 월별 캘린더 : room 이 룸만 (없으면 전체 + 미배정)
    @GetMapping("/rooms/month")
    public String roomsMonth(@RequestParam(value = "month", required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                             @RequestParam(value = "room", required = false) Long room, Model model) {
        YearMonth m = month == null ? YearMonth.now() : month;
        Long roomId = room != null && reservationService.rooms().stream().anyMatch(r -> r.getId().equals(room)) ? room : null;
        model.addAttribute("cal", reservationService.month(m, roomId));
        model.addAttribute("rooms", reservationService.rooms());
        model.addAttribute("tones", reservationService.roomTones());
        model.addAttribute("room", roomId);
        return "admin/rooms-month";
    }

    // 룸 배정 · 시간 바꾸기 : roomId 가 비어 있으면 룸 없이 시간만
    @PostMapping("/events/{id}/room")
    public String assign(@PathVariable("id") Long id,
                         @RequestParam(value = "roomId", required = false) Long roomId,
                         @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime start,
                         @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime end,
                         @RequestParam(value = "back", required = false) String back, RedirectAttributes ra) {
        LocalDateTime s = date.atTime(start);
        LocalDateTime e = end.isAfter(start) ? date.atTime(end) : date.plusDays(1).atTime(end);   // 자정을 넘기는 예약
        run(ra, roomId == null ? "일정 시간을 바꿨어요." : "룸을 배정했어요.", () -> reservationService.assign(id, roomId, s, e));
        return "redirect:" + safeBack(back, "/admin/rooms?week=" + RoomReservationService.weekStart(date));
    }

    @PostMapping("/events/{id}/room/clear")
    public String unassign(@PathVariable("id") Long id, @RequestParam(value = "back", required = false) String back, RedirectAttributes ra) {
        run(ra, "룸 배정을 풀었어요.", () -> reservationService.unassign(id));
        return "redirect:" + safeBack(back, "/admin/rooms");
    }

    @PostMapping("/rooms")
    public String addRoom(@RequestParam("name") String name, @RequestParam("capacity") int capacity,
                          @RequestParam(value = "description", required = false) String description, RedirectAttributes ra) {
        run(ra, "룸을 추가했어요.", () -> reservationService.addRoom(name, capacity, description));
        return "redirect:/admin/rooms#rooms";
    }

    @PostMapping("/rooms/{id}")
    public String updateRoom(@PathVariable("id") Long id, @RequestParam("name") String name, @RequestParam("capacity") int capacity,
                             @RequestParam(value = "description", required = false) String description,
                             @RequestParam(value = "active", defaultValue = "false") boolean active, RedirectAttributes ra) {
        run(ra, "룸을 저장했어요.", () -> reservationService.updateRoom(id, name, capacity, description, active));
        return "redirect:/admin/rooms#rooms";
    }

    // ---------- 참여 인원 ----------

    @GetMapping("/events")
    public String events(@RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         Model model) {
        LocalDate d = date == null ? LocalDate.now() : date;
        model.addAttribute("date", d);
        model.addAttribute("lines", adminService.eventsOn(d));
        return "admin/events";
    }

    @GetMapping("/events/{id}")
    public String event(@PathVariable("id") Long id, Model model) {
        GatheringEvent e = adminService.event(id);
        model.addAttribute("e", e);
        model.addAttribute("attendees", adminService.attendees(id));
        model.addAttribute("candidates", adminService.candidates(e));
        model.addAttribute("rooms", reservationService.activeRooms());
        model.addAttribute("statuses", AttendeeStatus.values());
        return "admin/event-detail";
    }

    @PostMapping("/events/{id}/attendees")
    public String addAttendee(@PathVariable("id") Long id, @RequestParam("memberId") Long memberId, RedirectAttributes ra) {
        run(ra, "참석자를 넣었어요.", () -> adminService.addAttendee(id, memberId));
        return "redirect:/admin/events/" + id;
    }

    @PostMapping("/events/{id}/attendees/{aid}/remove")
    public String removeAttendee(@PathVariable("id") Long id, @PathVariable("aid") Long aid, RedirectAttributes ra) {
        run(ra, "참석자를 뺐어요.", () -> adminService.removeAttendee(id, aid));
        return "redirect:/admin/events/" + id;
    }

    @PostMapping("/events/{id}/attendees/{aid}/status")
    public String status(@PathVariable("id") Long id, @PathVariable("aid") Long aid, @RequestParam("status") AttendeeStatus status,
                         RedirectAttributes ra) {
        run(ra, status.getLabel() + "(으)로 체크했어요.", () -> adminService.setStatus(id, aid, status));
        return "redirect:/admin/events/" + id + "#a" + aid;
    }

    @PostMapping("/events/{id}/capacity")
    public String capacity(@PathVariable("id") Long id, @RequestParam("capacity") int capacity, RedirectAttributes ra) {
        run(ra, "정원을 바꿨어요.", () -> adminService.setCapacity(id, capacity));
        return "redirect:/admin/events/" + id;
    }

    // ---------- 모임 · 모임장/멤버 지정 ----------

    @GetMapping("/gatherings")
    public String gatherings(Model model) {
        model.addAttribute("rows", adminService.gatherings());
        return "admin/gatherings";
    }

    @GetMapping("/gatherings/{gid}")
    public String gathering(@PathVariable("gid") Long gid, Model model) {
        model.addAttribute("g", adminService.gathering(gid));
        model.addAttribute("members", adminService.members(gid));
        model.addAttribute("roles", GatheringRole.values());
        return "admin/gathering-detail";
    }

    @PostMapping("/gatherings/{gid}/members")
    public String addMember(@PathVariable("gid") Long gid, @RequestParam("username") String username,
                            @RequestParam(value = "role", defaultValue = "MEMBER") GatheringRole role, RedirectAttributes ra) {
        run(ra, role == GatheringRole.OWNER ? "모임장으로 지정했어요." : "멤버로 넣었어요.", () -> adminService.addMember(gid, username, role));
        return "redirect:/admin/gatherings/" + gid;
    }

    @PostMapping("/gatherings/{gid}/members/{rowId}/role")
    public String role(@PathVariable("gid") Long gid, @PathVariable("rowId") Long rowId, @RequestParam("role") GatheringRole role,
                       RedirectAttributes ra) {
        run(ra, role == GatheringRole.OWNER ? "모임장으로 지정했어요. 이전 모임장은 운영진이 됐어요." : "역할을 바꿨어요.",
                () -> adminService.setRole(gid, rowId, role));
        return "redirect:/admin/gatherings/" + gid;
    }

    @PostMapping("/gatherings/{gid}/members/{rowId}/remove")
    public String remove(@PathVariable("gid") Long gid, @PathVariable("rowId") Long rowId, RedirectAttributes ra) {
        run(ra, "멤버를 내보냈어요.", () -> adminService.removeMember(gid, rowId));
        return "redirect:/admin/gatherings/" + gid;
    }

    @PostMapping("/gatherings/{gid}/closed")
    public String closed(@PathVariable("gid") Long gid, @RequestParam("closed") boolean closed, RedirectAttributes ra) {
        run(ra, closed ? "모임을 닫았어요." : "모임을 다시 열었어요.", () -> adminService.setClosed(gid, closed));
        return "redirect:/admin/gatherings/" + gid;
    }

    private static void run(RedirectAttributes ra, String ok, Runnable action) {
        try {
            action.run();
            ra.addFlashAttribute("adminMessage", ok);
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
    }

    // 돌아갈 주소는 관리자 화면 안쪽만 (열린 리다이렉트 방지)
    private static String safeBack(String back, String fallback) {
        return back != null && back.startsWith("/admin/") && !back.contains("//") && !back.contains("\\") ? back : fallback;
    }
}
