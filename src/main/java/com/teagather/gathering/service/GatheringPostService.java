package com.teagather.gathering.service;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.dto.CommentRow;
import com.teagather.gathering.dto.PostRow;
import com.teagather.gathering.entity.*;
import com.teagather.gathering.repository.*;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;

// 모임 게시글 : 목록 · 쓰기(사진) · 수정 · 삭제 · 좋아요 · 댓글
@Service
@RequiredArgsConstructor
public class GatheringPostService {

    private final GatheringService gatheringService;
    private final GatheringBoardRepository boardRepository;
    private final GatheringPostRepository postRepository;
    private final GatheringPostImageRepository imageRepository;
    private final GatheringCommentRepository commentRepository;
    private final GatheringPostLikeRepository likeRepository;
    private final GatheringImageStore imageStore;

    // ---------- 목록 ----------

    // boardId == null → 전체
    @Transactional(readOnly = true)
    public Page<PostRow> list(Long gid, Long boardId, Long meId, int page, int size) {
        PageRequest pr = PageRequest.of(Math.max(page, 0), size);
        Page<GatheringPost> posts = boardId == null
                ? postRepository.findByGatheringIdAndDeletedFalseOrderByIdDesc(gid, pr)
                : postRepository.findByGatheringIdAndBoardIdAndDeletedFalseOrderByIdDesc(gid, boardId, pr);
        return new PageImpl<>(rows(gid, posts.getContent(), meId), pr, posts.getTotalElements());
    }

    // 글 묶음 → 화면 줄 : 좋아요·댓글 수, 사진, 작성자 닉네임을 묶음 쿼리로 한 번에 (N+1 방지)
    private List<PostRow> rows(Long gid, List<GatheringPost> posts, Long meId) {
        if (posts.isEmpty()) return List.of();
        List<Long> ids = posts.stream().map(GatheringPost::getId).toList();
        Map<Long, Long> likes = GatheringService.toMap(likeRepository.countByPosts(ids));
        Map<Long, Long> comments = GatheringService.toMap(commentRepository.countByPosts(ids));
        Set<Long> liked = meId == null ? Set.of() : new HashSet<>(likeRepository.findLikedPostIds(meId, ids));
        Map<Long, List<Long>> images = new HashMap<>();
        for (GatheringPostImage i : imageRepository.findByPosts(ids)) {
            images.computeIfAbsent(i.getPost().getId(), k -> new ArrayList<>()).add(i.getId());
        }
        Map<Long, GatheringMember> names = gatheringService.rowsByMember(gid, posts.stream().map(p -> p.getAuthor().getId()).toList());
        return posts.stream().map(p -> {
            GatheringMember gm = names.get(p.getAuthor().getId());
            return new PostRow(p, gm != null ? gm.getDisplayName() : p.getAuthor().getDisplayName(),
                    gm != null ? gm.getInitials() : p.getAuthor().getInitials(),
                    likes.getOrDefault(p.getId(), 0L), comments.getOrDefault(p.getId(), 0L), liked.contains(p.getId()),
                    images.getOrDefault(p.getId(), List.of()));
        }).toList();
    }

    // ---------- 상세 ----------

    @Transactional(readOnly = true)
    public PostRow detail(Long gid, Long postId, Long meId) {
        return rows(gid, List.of(post(gid, postId)), meId).get(0);
    }

    @Transactional(readOnly = true)
    public List<CommentRow> comments(Long gid, Long postId, Long meId, boolean staff) {
        List<GatheringComment> list = commentRepository.findVisible(postId);
        Map<Long, GatheringMember> names = gatheringService.rowsByMember(gid, list.stream().map(c -> c.getAuthor().getId()).toList());
        return list.stream().map(c -> {
            GatheringMember gm = names.get(c.getAuthor().getId());
            return new CommentRow(c, gm != null ? gm.getDisplayName() : c.getAuthor().getDisplayName(),
                    gm != null ? gm.getInitials() : c.getAuthor().getInitials(),
                    staff || c.getAuthor().getId().equals(meId));
        }).toList();
    }

    @Transactional(readOnly = true)
    public GatheringPost post(Long gid, Long postId) {
        return postRepository.findByIdAndGatheringIdAndDeletedFalse(postId, gid)
                .orElseThrow(() -> new EntityNotFoundException("게시글을 찾을 수 없어요."));
    }

    // ---------- 쓰기 · 수정 · 삭제 ----------

    @Transactional
    public Long write(Long gid, Long meId, Long boardId, String content, List<MultipartFile> files) {
        GatheringMember me = gatheringService.requireMember(gid, meId);
        GatheringBoard board = writableBoard(gid, boardId, me);
        String text = checkContent(content);
        List<MultipartFile> photos = photos(files);
        if (photos.size() > GatheringImageStore.MAX_IMAGES) throw new BusinessException("사진은 " + GatheringImageStore.MAX_IMAGES + "장까지 올릴 수 있어요.");
        GatheringPost post = postRepository.save(GatheringPost.builder().gathering(me.getGathering()).board(board)
                .author(me.getMember()).content(text).createdAt(LocalDateTime.now()).build());
        savePhotos(post, photos, 0);
        return post.getId();
    }

    // 수정 : 본문·게시판, 사진은 지울 것(removeImageIds)을 빼고 새 사진을 뒤에 붙인다. 작성자만
    @Transactional
    public void edit(Long gid, Long postId, Long meId, Long boardId, String content,
                     List<Long> removeImageIds, List<MultipartFile> files) {
        GatheringMember me = gatheringService.requireMember(gid, meId);
        GatheringPost post = post(gid, postId);
        if (!post.getAuthor().getId().equals(meId)) throw new BusinessException("내가 쓴 글만 고칠 수 있어요.");
        GatheringBoard board = post.getBoard().getId().equals(boardId) ? post.getBoard() : writableBoard(gid, boardId, me);
        String text = checkContent(content);

        Set<Long> remove = new HashSet<>(removeImageIds == null ? List.of() : removeImageIds);
        List<GatheringPostImage> current = imageRepository.findByPostIdOrderBySortOrderAscIdAsc(postId);
        List<MultipartFile> photos = photos(files);
        long keep = current.stream().filter(i -> !remove.contains(i.getId())).count();
        if (keep + photos.size() > GatheringImageStore.MAX_IMAGES) {
            throw new BusinessException("사진은 " + GatheringImageStore.MAX_IMAGES + "장까지 올릴 수 있어요.");
        }
        for (GatheringPostImage i : current) {
            if (remove.contains(i.getId())) {
                imageRepository.delete(i);
                imageStore.deleteAfterCommit(i.getStoredName());
            }
        }
        int next = current.stream().mapToInt(GatheringPostImage::getSortOrder).max().orElse(-1) + 1;
        savePhotos(post, photos, next);

        post.setBoard(board);
        post.setContent(text);
        post.setUpdatedAt(LocalDateTime.now());
    }

    // 삭제 : 작성자 또는 모임장·운영진 (사진 파일은 남겨 두지 않는다)
    @Transactional
    public void delete(Long gid, Long postId, Long meId) {
        GatheringPost post = post(gid, postId);
        GatheringMember me = gatheringService.requireMember(gid, meId);
        if (!post.getAuthor().getId().equals(meId) && !me.isStaff()) throw new BusinessException("내가 쓴 글만 지울 수 있어요.");
        post.setDeleted(true);
        for (GatheringPostImage i : imageRepository.findByPostIdOrderBySortOrderAscIdAsc(postId)) {
            imageStore.deleteAfterCommit(i.getStoredName());
            imageRepository.delete(i);
        }
    }

    private GatheringBoard writableBoard(Long gid, Long boardId, GatheringMember me) {
        if (boardId == null) throw new BusinessException("게시판을 골라 주세요.");
        GatheringBoard b = boardRepository.findByIdAndGatheringIdAndDeletedFalse(boardId, gid)
                .orElseThrow(() -> new BusinessException("게시판을 찾을 수 없어요."));
        if (b.isStaffOnly() && !me.isStaff()) throw new BusinessException("'" + b.getName() + "'은 모임장·운영진만 쓸 수 있어요.");
        return b;
    }

    private static String checkContent(String content) {
        String text = content == null ? "" : content.strip();
        if (text.isEmpty()) throw new BusinessException("내용을 입력해 주세요.");
        if (text.length() > GatheringPost.MAX_LENGTH) throw new BusinessException("글은 " + GatheringPost.MAX_LENGTH + "자까지 쓸 수 있어요.");
        return text;
    }

    private static List<MultipartFile> photos(List<MultipartFile> files) {
        return files == null ? List.of() : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
    }

    private void savePhotos(GatheringPost post, List<MultipartFile> photos, int startOrder) {
        int order = startOrder;
        for (MultipartFile f : photos) {
            GatheringImageStore.Stored s = imageStore.store(f);    // 롤백되면 파일도 지워진다
            imageRepository.save(GatheringPostImage.builder().post(post).originalName(s.originalName())
                    .storedName(s.path()).contentType(s.contentType()).size(s.size()).sortOrder(order++).build());
        }
    }

    // ---------- 좋아요 ----------

    // on=true 누르기 / false 취소. 같은 요청을 두 번 보내도 결과가 같다 (멱등). 동시에 두 번 누르면 unique 키가 하나만 남긴다
    @Transactional
    public long setLike(Long gid, Long postId, Long meId, boolean on) {
        GatheringMember me = gatheringService.requireMember(gid, meId);
        GatheringPost post = post(gid, postId);
        if (on) {
            if (!likeRepository.existsByPostIdAndMemberId(postId, meId)) {
                likeRepository.saveAndFlush(GatheringPostLike.builder().post(post).member(me.getMember()).createdAt(LocalDateTime.now()).build());
            }
        } else {
            likeRepository.deleteMine(postId, meId);
        }
        return likeRepository.countByPostId(postId);
    }

    @Transactional(readOnly = true)
    public long likeCount(Long postId) {
        return likeRepository.countByPostId(postId);
    }

    // ---------- 댓글 ----------

    @Transactional
    public Long comment(Long gid, Long postId, Long meId, String content) {
        GatheringMember me = gatheringService.requireMember(gid, meId);
        GatheringPost post = post(gid, postId);
        String text = content == null ? "" : content.strip();
        if (text.isEmpty()) throw new BusinessException("댓글을 입력해 주세요.");
        if (text.length() > GatheringComment.MAX_LENGTH) throw new BusinessException("댓글은 " + GatheringComment.MAX_LENGTH + "자까지예요.");
        return commentRepository.save(GatheringComment.builder().post(post).author(me.getMember()).content(text)
                .createdAt(LocalDateTime.now()).build()).getId();
    }

    @Transactional
    public void deleteComment(Long gid, Long postId, Long commentId, Long meId) {
        post(gid, postId);
        GatheringComment c = commentRepository.findVisible(commentId, postId)
                .orElseThrow(() -> new EntityNotFoundException("댓글을 찾을 수 없어요."));
        boolean mine = c.getAuthor().getId().equals(meId);
        if (!mine) {
            GatheringMember me = gatheringService.requireMember(gid, meId);
            if (!me.isStaff()) throw new BusinessException("내가 쓴 댓글만 지울 수 있어요.");
        }
        c.setDeleted(true);
    }

    // ---------- 사진 내려받기 ----------

    // 지운 글의 사진은 404. 닫힌 모임의 사진은 그 모임 멤버만 (모임 화면과 같은 규칙)
    @Transactional(readOnly = true)
    public GatheringPostImage image(Long imageId, Long meId) {
        GatheringPostImage i = imageRepository.findVisible(imageId)
                .orElseThrow(() -> new EntityNotFoundException("사진을 찾을 수 없어요."));
        Gathering g = i.getPost().getGathering();
        if (g.isClosed() && !gatheringService.isActiveMember(g.getId(), meId)) throw new EntityNotFoundException("사진을 찾을 수 없어요.");
        return i;
    }
}
