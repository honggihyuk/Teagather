package com.teagather.gathering.controller;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.dto.EventForm;
import com.teagather.gathering.service.GatheringEventService;
import com.teagather.gathering.service.GatheringService;
import com.teagather.gathering.service.RoomReservationService;
import com.teagather.member.service.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalTime;

// 모임 일정 : 목록 · 만들기 · 참석 신청/취소 · 일정 취소
@Controller
@RequiredArgsConstructor
@RequestMapping("/gatherings/{gid}/events")
public class GatheringEventController {

    private final GatheringService gatheringService;
    private final GatheringEventService eventService;
    private final RoomReservationService reservationService;
    private final MemberService memberService;

    @GetMapping
    public String list(@PathVariable("gid") Long gid, @RequestParam(value = "open", required = false) Long open,
                       Principal principal, Model model) {
        Long me = me(principal);
        model.addAttribute("view", gatheringService.view(gid, me));
        model.addAttribute("active", "events");
        model.addAttribute("upcoming", eventService.upcoming(gid, me, 50));
        model.addAttribute("past", eventService.past(gid, me, 20));
        if (open != null) {
            model.addAttribute("openId", open);
            model.addAttribute("attendees", eventService.attendees(gid, open));
        }
        return "gathering/events";
    }

    @GetMapping("/new")
    public String createForm(@PathVariable("gid") Long gid, Principal principal, Model model) {
        Long me = me(principal);
        gatheringService.requireStaff(gid, me);
        EventForm form = new EventForm();
        form.setStartAt(LocalDate.now().plusDays(7).atTime(LocalTime.of(14, 0)));
        form.setPlace(gatheringService.get(gid).getPlace());
        model.addAttribute("form", form);
        return formPage(gid, me, model);
    }

    @PostMapping
    public String create(@PathVariable("gid") Long gid, @Valid @ModelAttribute("form") EventForm form, BindingResult br,
                         Principal principal, Model model, RedirectAttributes ra) {
        Long me = me(principal);
        if (br.hasErrors()) return formPage(gid, me, model);
        try {
            eventService.create(gid, me, form);
        } catch (BusinessException e) {
            // 룸이 겹치거나 인원이 넘치면 입력값 그대로 폼으로 (빨간 토스트)
            model.addAttribute("errorMessage", e.getMessage());
            return formPage(gid, me, model);
        }
        ra.addFlashAttribute("shopMessage", "일정을 만들었어요.");
        return "redirect:/gatherings/" + gid + "/events";
    }

    private String formPage(Long gid, Long me, Model model) {
        model.addAttribute("view", gatheringService.view(gid, me));
        model.addAttribute("active", "events");
        model.addAttribute("rooms", reservationService.activeRooms());
        return "gathering/event-form";
    }

    @PostMapping("/{eid}/attend")
    public String attend(@PathVariable("gid") Long gid, @PathVariable("eid") Long eid, Principal principal, RedirectAttributes ra) {
        try {
            eventService.attend(gid, eid, me(principal));
            ra.addFlashAttribute("shopMessage", "참석 신청했어요.");
        } catch (DataIntegrityViolationException e) {
            ra.addFlashAttribute("shopMessage", "이미 참석 신청했어요.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/gatherings/" + gid + "/events";
    }

    @PostMapping("/{eid}/unattend")
    public String unattend(@PathVariable("gid") Long gid, @PathVariable("eid") Long eid, Principal principal, RedirectAttributes ra) {
        return GatheringController.run(ra, "/gatherings/" + gid + "/events", "참석을 취소했어요.",
                () -> eventService.cancelAttend(gid, eid, me(principal)));
    }

    @PostMapping("/{eid}/cancel")
    public String cancel(@PathVariable("gid") Long gid, @PathVariable("eid") Long eid, Principal principal, RedirectAttributes ra) {
        return GatheringController.run(ra, "/gatherings/" + gid + "/events", "일정을 취소했어요.",
                () -> eventService.cancelEvent(gid, eid, me(principal)));
    }

    private Long me(Principal principal) {
        return memberService.getByUsername(principal.getName()).getId();
    }
}
