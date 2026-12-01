package com.teagather.gathering.controller;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.dto.GatheringView;
import com.teagather.gathering.dto.PostRow;
import com.teagather.gathering.entity.GatheringBoard;
import com.teagather.gathering.entity.GatheringPost;
import com.teagather.gathering.entity.GatheringPostImage;
import com.teagather.gathering.service.GatheringImageStore;
import com.teagather.gathering.service.GatheringPostService;
import com.teagather.gathering.service.GatheringService;
import com.teagather.member.service.MemberService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Principal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

// 모임 게시글 : 목록(전체·게시판별) · 쓰기 · 상세 · 수정 · 삭제 · 좋아요 · 댓글 · 사진
@Controller
@RequiredArgsConstructor
@RequestMapping("/gatherings")
public class GatheringPostController {

    private static final int PAGE_SIZE = 20;

    private final GatheringService gatheringService;
    private final GatheringPostService postService;
    private final GatheringImageStore imageStore;
    private final MemberService memberService;

    // ---------- 목록 ----------

    @GetMapping("/{gid}/posts")
    public String list(@PathVariable("gid") Long gid, @RequestParam(value = "board", required = false) Long boardId,
                       @RequestParam(value = "page", defaultValue = "0") int page, Principal principal, Model model) {
        Long me = me(principal);
        GatheringView view = gatheringService.view(gid, me);
        GatheringBoard board = boardId == null ? null : view.boards().stream().filter(b -> b.getId().equals(boardId)).findFirst()
                .orElseThrow(() -> new EntityNotFoundException("게시판을 찾을 수 없어요."));
        Page<PostRow> posts = postService.list(gid, boardId, me, page, PAGE_SIZE);
        model.addAttribute("view", view);
        model.addAttribute("board", board);
        model.addAttribute("active", board == null ? "all" : (board.isNotice() ? "notice" : "board-" + board.getId()));
        model.addAttribute("page", posts);
        return "gathering/posts";
    }

    // ---------- 쓰기 ----------

    @GetMapping("/{gid}/posts/new")
    public String writeForm(@PathVariable("gid") Long gid, @RequestParam(value = "board", required = false) Long boardId,
                            Principal principal, Model model) {
        Long me = me(principal);
        gatheringService.requireMember(gid, me);
        GatheringView view = gatheringService.view(gid, me);
        model.addAttribute("view", view);
        model.addAttribute("active", "write");
        model.addAttribute("boardId", pickBoard(view, boardId));
        model.addAttribute("content", "");
        model.addAttribute("maxImages", GatheringImageStore.MAX_IMAGES);
        return "gathering/post-form";
    }

    @PostMapping("/{gid}/posts")
    public String write(@PathVariable("gid") Long gid, @RequestParam(value = "boardId", required = false) Long boardId,
                        @RequestParam(value = "content", required = false) String content,
                        @RequestParam(value = "files", required = false) List<MultipartFile> files,
                        Principal principal, Model model, RedirectAttributes ra) {
        Long me = me(principal);
        try {
            Long id = postService.write(gid, me, boardId, content, files);
            ra.addFlashAttribute("shopMessage", "글을 올렸어요.");
            return "redirect:/gatherings/" + gid + "/posts/" + id;
        } catch (BusinessException e) {
            // 쓴 글은 지우지 않고 폼으로 돌려보낸다 (사진은 다시 골라야 한다)
            GatheringView view = gatheringService.view(gid, me);
            model.addAttribute("view", view);
            model.addAttribute("active", "write");
            model.addAttribute("boardId", pickBoard(view, boardId));
            model.addAttribute("content", content);
            model.addAttribute("maxImages", GatheringImageStore.MAX_IMAGES);
            model.addAttribute("errorMessage", e.getMessage() + " (사진은 다시 골라 주세요)");
            return "gathering/post-form";
        }
    }

    private static Long pickBoard(GatheringView view, Long boardId) {
        List<GatheringBoard> writable = view.getWritableBoards();
        return writable.stream().map(GatheringBoard::getId).filter(id -> id.equals(boardId)).findFirst()
                .orElse(writable.isEmpty() ? null : writable.get(0).getId());
    }

    // ---------- 상세 ----------

    @GetMapping("/{gid}/posts/{pid}")
    public String detail(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid, Principal principal, Model model) {
        Long me = me(principal);
        GatheringView view = gatheringService.view(gid, me);
        PostRow row = postService.detail(gid, pid, me);
        model.addAttribute("view", view);
        model.addAttribute("active", row.post().getBoard().isNotice() ? "notice" : "board-" + row.post().getBoard().getId());
        model.addAttribute("row", row);
        model.addAttribute("mine", row.post().getAuthor().getId().equals(me));
        model.addAttribute("comments", postService.comments(gid, pid, me, view.isStaff()));
        return "gathering/post-detail";
    }

    // ---------- 수정 · 삭제 ----------

    @GetMapping("/{gid}/posts/{pid}/edit")
    public String editForm(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid, Principal principal, Model model) {
        Long me = me(principal);
        GatheringPost post = postService.post(gid, pid);
        if (!post.getAuthor().getId().equals(me)) throw new BusinessException("내가 쓴 글만 고칠 수 있어요.");
        GatheringView view = gatheringService.view(gid, me);
        model.addAttribute("view", view);
        model.addAttribute("active", "write");
        model.addAttribute("row", postService.detail(gid, pid, me));
        model.addAttribute("boardId", post.getBoard().getId());
        boolean writable = view.getWritableBoards().stream().anyMatch(b -> b.getId().equals(post.getBoard().getId()));
        model.addAttribute("extraBoard", writable ? null : post.getBoard());
        model.addAttribute("content", post.getContent());
        model.addAttribute("maxImages", GatheringImageStore.MAX_IMAGES);
        return "gathering/post-form";
    }

    @PostMapping("/{gid}/posts/{pid}/edit")
    public String edit(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid,
                       @RequestParam(value = "boardId", required = false) Long boardId,
                       @RequestParam(value = "content", required = false) String content,
                       @RequestParam(value = "removeImageIds", required = false) List<Long> removeImageIds,
                       @RequestParam(value = "files", required = false) List<MultipartFile> files,
                       Principal principal, RedirectAttributes ra) {
        try {
            postService.edit(gid, pid, me(principal), boardId, content, removeImageIds, files);
            ra.addFlashAttribute("shopMessage", "글을 고쳤어요.");
            return "redirect:/gatherings/" + gid + "/posts/" + pid;
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/gatherings/" + gid + "/posts/" + pid + "/edit";
        }
    }

    @PostMapping("/{gid}/posts/{pid}/delete")
    public String delete(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid, Principal principal, RedirectAttributes ra) {
        try {
            postService.delete(gid, pid, me(principal));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/gatherings/" + gid + "/posts/" + pid;
        }
        ra.addFlashAttribute("shopMessage", "글을 지웠어요.");
        return "redirect:/gatherings/" + gid + "/posts";
    }

    // ---------- 좋아요 ----------

    // 화면 JS(fetch) : JSON {liked, count}
    @PostMapping(value = "/{gid}/posts/{pid}/like", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> likeJson(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid,
                                                        @RequestParam("on") boolean on, Principal principal) {
        try {
            return ResponseEntity.ok(Map.of("liked", on, "count", like(gid, pid, on, principal)));
        } catch (BusinessException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    // JS 가 꺼져 있을 때 : 폼 제출 → 상세로
    @PostMapping("/{gid}/posts/{pid}/like")
    public String likeForm(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid, @RequestParam("on") boolean on,
                           Principal principal, RedirectAttributes ra) {
        try {
            like(gid, pid, on, principal);
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/gatherings/" + gid + "/posts/" + pid;
    }

    private long like(Long gid, Long pid, boolean on, Principal principal) {
        try {
            return postService.setLike(gid, pid, me(principal), on);
        } catch (DataIntegrityViolationException e) {
            return postService.likeCount(pid);      // 동시에 두 번 눌러 다른 요청이 먼저 넣은 경우 : 결과는 같다
        }
    }

    // ---------- 댓글 ----------

    @PostMapping("/{gid}/posts/{pid}/comments")
    public String comment(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid,
                          @RequestParam(value = "content", required = false) String content,
                          Principal principal, RedirectAttributes ra) {
        try {
            Long cid = postService.comment(gid, pid, me(principal), content);
            return "redirect:/gatherings/" + gid + "/posts/" + pid + "#c" + cid;
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            ra.addFlashAttribute("draft", content);
            return "redirect:/gatherings/" + gid + "/posts/" + pid + "#comments";
        }
    }

    @PostMapping("/{gid}/posts/{pid}/comments/{cid}/delete")
    public String deleteComment(@PathVariable("gid") Long gid, @PathVariable("pid") Long pid, @PathVariable("cid") Long cid,
                                Principal principal, RedirectAttributes ra) {
        return GatheringController.run(ra, "/gatherings/" + gid + "/posts/" + pid + "#comments", "댓글을 지웠어요.",
                () -> postService.deleteComment(gid, pid, cid, me(principal)));
    }

    // ---------- 사진 ----------

    // 저장 폴더는 static 밖이라 여기서만 열린다. 형식은 저장할 때 확인한 Content-Type 으로 내려주고 nosniff
    @GetMapping("/images/{imageId}")
    public ResponseEntity<Resource> image(@PathVariable("imageId") Long imageId, Principal principal) {
        GatheringPostImage i = postService.image(imageId, me(principal));
        Path path = imageStore.resolve(i.getStoredName());
        if (path == null || !Files.isRegularFile(path)) throw new EntityNotFoundException("사진을 찾을 수 없어요.");
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(i.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().build().toString())
                .body(new FileSystemResource(path));
    }

    private Long me(Principal principal) {
        return memberService.getByUsername(principal.getName()).getId();
    }
}
