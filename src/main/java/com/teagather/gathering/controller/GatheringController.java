package com.teagather.gathering.controller;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.dto.GatheringForm;
import com.teagather.gathering.dto.GatheringView;
import com.teagather.gathering.entity.GatheringBoard;
import com.teagather.gathering.service.GatheringEventService;
import com.teagather.gathering.service.GatheringPostService;
import com.teagather.gathering.service.GatheringService;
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

// 모임 : 목록 · 만들기 · 홈 · 가입/탈퇴 · 멤버 · 앨범 · 관리
@Controller
@RequiredArgsConstructor
@RequestMapping("/gatherings")
public class GatheringController {

    private final GatheringService gatheringService;
    private final GatheringPostService postService;
    private final GatheringEventService eventService;
    private final MemberService memberService;

    // ---------- 목록 · 만들기 ----------

    @GetMapping
    public String list(@RequestParam(value = "category", required = false) GatheringCategory category,
                       @RequestParam(value = "q", required = false) String q, Principal principal, Model model) {
        Long me = me(principal);
        model.addAttribute("mine", gatheringService.mine(me));
        model.addAttribute("cards", gatheringService.search(me, category, q));
        model.addAttribute("categories", GatheringCategory.values());
        model.addAttribute("category", category);
        model.addAttribute("q", q);
        return "gathering/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("form", new GatheringForm());
        model.addAttribute("categories", GatheringCategory.values());
        return "gathering/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") GatheringForm form, BindingResult br, Principal principal,
                         Model model, RedirectAttributes ra) {
        if (br.hasErrors()) {
            model.addAttribute("categories", GatheringCategory.values());
            return "gathering/form";
        }
        Long id = gatheringService.create(me(principal), form);
        ra.addFlashAttribute("shopMessage", "모임을 만들었어요. 첫 공지를 남겨 보세요.");
        return "redirect:/gatherings/" + id;
    }

    // ---------- 홈 ----------

    @GetMapping("/{gid}")
    public String home(@PathVariable("gid") Long gid, @RequestParam(value = "tab", required = false) Long tab,
                       Principal principal, Model model) {
        Long me = me(principal);
        GatheringView view = gatheringService.view(gid, me);
        GatheringBoard tabBoard = tab == null ? null : view.boards().stream().filter(b -> b.getId().equals(tab)).findFirst().orElse(null);
        model.addAttribute("view", view);
        model.addAttribute("active", "home");
        model.addAttribute("album", gatheringService.album(gid, 0, 4).getContent());
        model.addAttribute("members", gatheringService.members(gid).stream().limit(4).toList());
        model.addAttribute("events", eventService.upcoming(gid, me, 4));
        model.addAttribute("eventCount", eventService.count(gid));
        model.addAttribute("tab", tabBoard);
        model.addAttribute("posts", postService.list(gid, tabBoard == null ? null : tabBoard.getId(), me, 0, 5).getContent());
        return "gathering/home";
    }

    // ---------- 가입 · 탈퇴 · 내 프로필 ----------

    @PostMapping("/{gid}/join")
    public String join(@PathVariable("gid") Long gid, @RequestParam(value = "nickname", required = false) String nickname,
                       @RequestParam(value = "greeting", required = false) String greeting,
                       Principal principal, RedirectAttributes ra) {
        try {
            gatheringService.join(gid, me(principal), nickname, greeting);
            ra.addFlashAttribute("shopMessage", "모임에 가입했어요. 가입인사를 남겨 보세요!");
        } catch (DataIntegrityViolationException e) {
            ra.addFlashAttribute("shopMessage", "이미 가입한 모임이에요.");     // 두 번 눌러 동시에 들어온 경우
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/gatherings/" + gid;
    }

    @PostMapping("/{gid}/leave")
    public String leave(@PathVariable("gid") Long gid, Principal principal, RedirectAttributes ra) {
        try {
            gatheringService.leave(gid, me(principal));
            ra.addFlashAttribute("shopMessage", "모임에서 나왔어요.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/gatherings/" + gid;
    }

    @PostMapping("/{gid}/profile")
    public String profile(@PathVariable("gid") Long gid, @RequestParam(value = "nickname", required = false) String nickname,
                          @RequestParam(value = "greeting", required = false) String greeting,
                          Principal principal, RedirectAttributes ra) {
        return run(ra, "/gatherings/" + gid + "/members", "내 모임 프로필을 바꿨어요.",
                () -> gatheringService.updateProfile(gid, me(principal), nickname, greeting));
    }

    // ---------- 멤버 · 앨범 ----------

    @GetMapping("/{gid}/members")
    public String members(@PathVariable("gid") Long gid, Principal principal, Model model) {
        model.addAttribute("view", gatheringService.view(gid, me(principal)));
        model.addAttribute("active", "members");
        model.addAttribute("members", gatheringService.members(gid));
        return "gathering/members";
    }

    @GetMapping("/{gid}/album")
    public String album(@PathVariable("gid") Long gid, @RequestParam(value = "page", defaultValue = "0") int page,
                        Principal principal, Model model) {
        model.addAttribute("view", gatheringService.view(gid, me(principal)));
        model.addAttribute("active", "album");
        model.addAttribute("page", gatheringService.album(gid, page, 24));
        return "gathering/album";
    }

    // ---------- 관리 (모임장 · 운영진) ----------

    @GetMapping("/{gid}/manage")
    public String manage(@PathVariable("gid") Long gid, Principal principal, Model model) {
        Long me = me(principal);
        gatheringService.requireStaff(gid, me);
        GatheringView view = gatheringService.view(gid, me);
        model.addAttribute("view", view);
        model.addAttribute("active", "manage");
        if (!model.containsAttribute("form")) model.addAttribute("form", GatheringForm.of(view.gathering()));
        model.addAttribute("categories", GatheringCategory.values());
        model.addAttribute("members", gatheringService.members(gid));
        return "gathering/manage";
    }

    @PostMapping("/{gid}/manage/info")
    public String updateInfo(@PathVariable("gid") Long gid, @Valid @ModelAttribute("form") GatheringForm form, BindingResult br,
                             Principal principal, RedirectAttributes ra) {
        if (br.hasErrors()) {
            ra.addFlashAttribute("errorMessage", br.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/gatherings/" + gid + "/manage";
        }
        return run(ra, "/gatherings/" + gid + "/manage", "모임 정보를 바꿨어요.",
                () -> gatheringService.updateInfo(gid, me(principal), form));
    }

    @PostMapping("/{gid}/manage/boards")
    public String addBoard(@PathVariable("gid") Long gid, @RequestParam("name") String name,
                           @RequestParam(value = "staffOnly", defaultValue = "false") boolean staffOnly,
                           Principal principal, RedirectAttributes ra) {
        return run(ra, "/gatherings/" + gid + "/manage#boards", "게시판을 만들었어요.",
                () -> gatheringService.addBoard(gid, me(principal), name, staffOnly));
    }

    @PostMapping("/{gid}/manage/boards/{bid}/delete")
    public String deleteBoard(@PathVariable("gid") Long gid, @PathVariable("bid") Long bid, Principal principal, RedirectAttributes ra) {
        return run(ra, "/gatherings/" + gid + "/manage#boards", "게시판을 지웠어요. 글은 기본 게시판으로 옮겼어요.",
                () -> gatheringService.deleteBoard(gid, me(principal), bid));
    }

    @PostMapping("/{gid}/manage/members/{rowId}/role")
    public String changeRole(@PathVariable("gid") Long gid, @PathVariable("rowId") Long rowId, @RequestParam("role") GatheringRole role,
                             Principal principal, RedirectAttributes ra) {
        return run(ra, "/gatherings/" + gid + "/manage#members",
                role == GatheringRole.OWNER ? "모임장을 넘겼어요." : "역할을 바꿨어요.",
                () -> gatheringService.changeRole(gid, me(principal), rowId, role));
    }

    @PostMapping("/{gid}/manage/members/{rowId}/remove")
    public String removeMember(@PathVariable("gid") Long gid, @PathVariable("rowId") Long rowId, Principal principal, RedirectAttributes ra) {
        return run(ra, "/gatherings/" + gid + "/manage#members", "멤버를 내보냈어요.",
                () -> gatheringService.removeMember(gid, me(principal), rowId));
    }

    @PostMapping("/{gid}/manage/close")
    public String close(@PathVariable("gid") Long gid, Principal principal, RedirectAttributes ra) {
        try {
            gatheringService.close(gid, me(principal));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/gatherings/" + gid + "/manage";
        }
        ra.addFlashAttribute("shopMessage", "모임을 닫았어요.");
        return "redirect:/gatherings";
    }

    // 업무 오류는 같은 화면으로 돌아가 빨간 토스트로 보여 준다
    static String run(RedirectAttributes ra, String back, String ok, Runnable action) {
        try {
            action.run();
            ra.addFlashAttribute("shopMessage", ok);
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:" + back;
    }

    private Long me(Principal principal) {
        return memberService.getByUsername(principal.getName()).getId();
    }
}
