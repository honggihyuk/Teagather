package com.teagather.gathering.service;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.dto.GatheringCard;
import com.teagather.gathering.dto.GatheringForm;
import com.teagather.gathering.dto.GatheringView;
import com.teagather.gathering.entity.Gathering;
import com.teagather.gathering.entity.GatheringBoard;
import com.teagather.gathering.entity.GatheringMember;
import com.teagather.gathering.entity.GatheringPostImage;
import com.teagather.gathering.repository.*;
import com.teagather.member.entity.Member;
import com.teagather.member.repository.MemberRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

// 모임 : 목록 · 만들기 · 가입/탈퇴 · 멤버 · 앨범 · 관리(정보, 게시판, 역할)
//  권한 규칙
//   - 보기 : 로그인한 누구나 (당근 모임처럼 가입 전에도 글을 읽고 가입을 결정한다)
//   - 글·댓글·좋아요·일정 참석 : 가입한 멤버
//   - 공지 게시판 글, 일정 만들기, 모임 정보·게시판 관리, 멤버 내보내기 : 모임장·운영진
//   - 운영진 지정, 모임장 넘기기, 운영진 내보내기, 모임 닫기 : 모임장
@Service
@RequiredArgsConstructor
public class GatheringService {

    public static final int MAX_BOARDS = 12;

    private final GatheringRepository gatheringRepository;
    private final GatheringMemberRepository memberRowRepository;
    private final GatheringBoardRepository boardRepository;
    private final GatheringPostRepository postRepository;
    private final GatheringPostImageRepository imageRepository;
    private final MemberRepository memberRepository;

    // ---------- 목록 ----------

    @Transactional(readOnly = true)
    public List<GatheringCard> search(Long meId, GatheringCategory category, String query) {
        String q = query == null ? "" : query.strip().toLowerCase();
        return cards(gatheringRepository.search(category, q), meId);
    }

    @Transactional(readOnly = true)
    public List<GatheringCard> mine(Long meId) {
        List<Long> ids = memberRowRepository.findJoinedGatheringIds(meId);
        if (ids.isEmpty()) return List.of();
        List<Gathering> list = gatheringRepository.findAllById(ids).stream().filter(g -> !g.isClosed())
                .sorted(Comparator.comparing(Gathering::getId).reversed()).toList();
        return cards(list, meId);
    }

    private List<GatheringCard> cards(List<Gathering> list, Long meId) {
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(Gathering::getId).toList();
        Map<Long, Long> members = toMap(memberRowRepository.countActiveByGathering(ids));
        Map<Long, Long> posts = toMap(postRepository.countByGathering(ids));
        Set<Long> joined = new HashSet<>(memberRowRepository.findJoinedGatheringIds(meId));
        return list.stream().map(g -> new GatheringCard(g, members.getOrDefault(g.getId(), 0L),
                posts.getOrDefault(g.getId(), 0L), joined.contains(g.getId()))).toList();
    }

    static Map<Long, Long> toMap(List<Object[]> rows) {
        Map<Long, Long> m = new HashMap<>();
        for (Object[] r : rows) m.put((Long) r[0], (Long) r[1]);
        return m;
    }

    // ---------- 만들기 ----------

    @Transactional
    public Long create(Long meId, GatheringForm form) {
        Member me = member(meId);
        Gathering g = gatheringRepository.save(Gathering.builder()
                .name(form.getName().strip()).summary(blankToNull(form.getSummary())).intro(blankToNull(form.getIntro()))
                .category(form.getCategory()).place(blankToNull(form.getPlace())).regularTime(blankToNull(form.getRegularTime()))
                .owner(me).created(LocalDateTime.now()).build());
        // 기본 게시판 : 자유 게시판(기본) · 공지사항(운영진) · 가입인사 · 모임 후기
        boardRepository.save(GatheringBoard.builder().gathering(g).name("자유 게시판").sortOrder(0).defaultBoard(true).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("공지사항").sortOrder(1).staffOnly(true).notice(true).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("가입인사").sortOrder(2).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("모임 후기").sortOrder(3).build());
        memberRowRepository.save(GatheringMember.builder().gathering(g).member(me).role(GatheringRole.OWNER)
                .nickname(blankToNull(form.getNickname())).joinedAt(LocalDateTime.now()).build());
        return g.getId();
    }

    // ---------- 화면 공통 ----------

    @Transactional(readOnly = true)
    public GatheringView view(Long gid, Long meId) {
        Gathering g = get(gid);
        GatheringMember me = meId == null ? null : memberRowRepository.findOne(gid, meId).filter(GatheringMember::isActive).orElse(null);
        if (g.isClosed() && me == null) throw new EntityNotFoundException("모임을 찾을 수 없어요.");
        return new GatheringView(g, me, memberRowRepository.countByGatheringIdAndActiveTrue(gid),
                postRepository.countByGatheringIdAndDeletedFalse(gid), boards(gid));
    }

    @Transactional(readOnly = true)
    public List<GatheringBoard> boards(Long gid) {
        return boardRepository.findByGatheringIdAndDeletedFalseOrderBySortOrderAscIdAsc(gid);
    }

    public Gathering get(Long gid) {
        return gatheringRepository.findById(gid).orElseThrow(() -> new EntityNotFoundException("모임을 찾을 수 없어요."));
    }

    // 글쓰기·댓글·좋아요·참석 전에 : 가입한 멤버인지 (닫힌 모임이면 막는다)
    @Transactional(readOnly = true)
    public GatheringMember requireMember(Long gid, Long meId) {
        Gathering g = get(gid);
        GatheringMember m = memberRowRepository.findOne(gid, meId).filter(GatheringMember::isActive)
                .orElseThrow(() -> new BusinessException("모임에 가입하면 할 수 있어요."));
        if (g.isClosed()) throw new BusinessException("닫힌 모임이에요.");
        return m;
    }

    @Transactional(readOnly = true)
    public GatheringMember requireStaff(Long gid, Long meId) {
        GatheringMember m = requireMember(gid, meId);
        if (!m.isStaff()) throw new BusinessException("모임장·운영진만 할 수 있어요.");
        return m;
    }

    @Transactional(readOnly = true)
    public boolean isActiveMember(Long gid, Long meId) {
        return meId != null && memberRowRepository.findOne(gid, meId).filter(GatheringMember::isActive).isPresent();
    }

    // 작성자 id → 모임 멤버 행 (닉네임 표시용, 나간 멤버 포함)
    @Transactional(readOnly = true)
    public Map<Long, GatheringMember> rowsByMember(Long gid, Collection<Long> memberIds) {
        if (memberIds.isEmpty()) return Map.of();
        return memberRowRepository.findByMembers(gid, new HashSet<>(memberIds)).stream()
                .collect(Collectors.toMap(gm -> gm.getMember().getId(), Function.identity(), (a, b) -> a));
    }

    // ---------- 가입 · 탈퇴 · 내 프로필 ----------

    @Transactional
    public void join(Long gid, Long meId, String nickname, String greeting) {
        Gathering g = get(gid);
        if (g.isClosed()) throw new BusinessException("닫힌 모임에는 가입할 수 없어요.");
        checkProfile(nickname, greeting);
        GatheringMember row = memberRowRepository.findOne(gid, meId).orElse(null);
        if (row != null && row.isActive()) throw new BusinessException("이미 가입한 모임이에요.");
        if (row == null) {
            row = GatheringMember.builder().gathering(g).member(member(meId)).role(GatheringRole.MEMBER).build();
        }
        row.setActive(true);
        row.setRole(GatheringRole.MEMBER);          // 다시 들어오면 멤버부터
        row.setNickname(blankToNull(nickname));
        row.setGreeting(blankToNull(greeting));
        row.setJoinedAt(LocalDateTime.now());
        memberRowRepository.saveAndFlush(row);      // 동시 가입이면 unique 키에서 바로 걸린다
    }

    @Transactional
    public void leave(Long gid, Long meId) {
        GatheringMember row = memberRowRepository.findOne(gid, meId).filter(GatheringMember::isActive)
                .orElseThrow(() -> new BusinessException("가입한 모임이 아니에요."));
        if (row.getRole() == GatheringRole.OWNER) throw new BusinessException("모임장은 나갈 수 없어요. 모임장을 넘긴 뒤 나가 주세요.");
        row.setActive(false);
    }

    @Transactional
    public void updateProfile(Long gid, Long meId, String nickname, String greeting) {
        checkProfile(nickname, greeting);
        GatheringMember row = requireMember(gid, meId);
        row.setNickname(blankToNull(nickname));
        row.setGreeting(blankToNull(greeting));
    }

    private static void checkProfile(String nickname, String greeting) {
        if (nickname != null && nickname.strip().length() > 30) throw new BusinessException("모임 닉네임은 30자까지예요.");
        if (greeting != null && greeting.strip().length() > 100) throw new BusinessException("한 줄 소개는 100자까지예요.");
    }

    // ---------- 멤버 · 앨범 ----------

    @Transactional(readOnly = true)
    public List<GatheringMember> members(Long gid) {
        return memberRowRepository.findActive(gid);
    }

    @Transactional(readOnly = true)
    public Page<GatheringPostImage> album(Long gid, int page, int size) {
        return imageRepository.findAlbum(gid, PageRequest.of(Math.max(page, 0), size));
    }

    // ---------- 관리 ----------

    @Transactional
    public void updateInfo(Long gid, Long meId, GatheringForm form) {
        requireStaff(gid, meId);
        Gathering g = get(gid);
        g.setName(form.getName().strip());
        g.setSummary(blankToNull(form.getSummary()));
        g.setIntro(blankToNull(form.getIntro()));
        g.setCategory(form.getCategory());
        g.setPlace(blankToNull(form.getPlace()));
        g.setRegularTime(blankToNull(form.getRegularTime()));
    }

    @Transactional
    public void addBoard(Long gid, Long meId, String name, boolean staffOnly) {
        requireStaff(gid, meId);
        String n = name == null ? "" : name.strip();
        if (n.isEmpty()) throw new BusinessException("게시판 이름을 입력해 주세요.");
        if (n.length() > 20) throw new BusinessException("게시판 이름은 20자까지예요.");
        List<GatheringBoard> boards = boards(gid);
        if (boards.size() >= MAX_BOARDS) throw new BusinessException("게시판은 " + MAX_BOARDS + "개까지 만들 수 있어요.");
        if (boards.stream().anyMatch(b -> b.getName().equals(n))) throw new BusinessException("같은 이름의 게시판이 있어요.");
        int next = boards.stream().mapToInt(GatheringBoard::getSortOrder).max().orElse(-1) + 1;
        boardRepository.save(GatheringBoard.builder().gathering(get(gid)).name(n).sortOrder(next).staffOnly(staffOnly).build());
    }

    // 게시판 지우기 : 그 글은 기본 게시판으로 옮긴다
    @Transactional
    public void deleteBoard(Long gid, Long meId, Long boardId) {
        requireStaff(gid, meId);
        GatheringBoard b = boardRepository.findByIdAndGatheringIdAndDeletedFalse(boardId, gid)
                .orElseThrow(() -> new EntityNotFoundException("게시판을 찾을 수 없어요."));
        if (b.isDefaultBoard()) throw new BusinessException("기본 게시판은 지울 수 없어요.");
        GatheringBoard to = boardRepository.findFirstByGatheringIdAndDefaultBoardTrue(gid)
                .orElseThrow(() -> new IllegalStateException("기본 게시판이 없어요."));
        postRepository.moveBoard(b.getId(), to.getId());
        GatheringBoard fresh = boardRepository.findById(boardId).orElseThrow();   // moveBoard 가 영속성 컨텍스트를 비운다
        fresh.setDeleted(true);
        fresh.setNotice(false);
    }

    // 역할 바꾸기 (모임장만) : MANAGER ↔ MEMBER, OWNER 로 바꾸면 모임장 넘기기 (나는 운영진이 된다)
    @Transactional
    public void changeRole(Long gid, Long meId, Long rowId, GatheringRole role) {
        GatheringMember me = requireMember(gid, meId);
        if (me.getRole() != GatheringRole.OWNER) throw new BusinessException("모임장만 역할을 바꿀 수 있어요.");
        GatheringMember target = row(gid, rowId);
        if (target.getId().equals(me.getId())) throw new BusinessException("내 역할은 모임장을 넘길 때 바뀌어요.");
        if (role == GatheringRole.OWNER) {
            target.setRole(GatheringRole.OWNER);
            me.setRole(GatheringRole.MANAGER);
            get(gid).setOwner(target.getMember());
        } else {
            target.setRole(role);
        }
    }

    // 내보내기 : 모임장은 누구나(자기 제외), 운영진은 일반 멤버만
    @Transactional
    public void removeMember(Long gid, Long meId, Long rowId) {
        GatheringMember me = requireStaff(gid, meId);
        GatheringMember target = row(gid, rowId);
        if (target.getId().equals(me.getId())) throw new BusinessException("나를 내보낼 수는 없어요. 모임 나가기를 써 주세요.");
        if (target.getRole() == GatheringRole.OWNER) throw new BusinessException("모임장은 내보낼 수 없어요.");
        if (target.getRole() == GatheringRole.MANAGER && me.getRole() != GatheringRole.OWNER) {
            throw new BusinessException("운영진은 모임장만 내보낼 수 있어요.");
        }
        target.setActive(false);
        target.setRole(GatheringRole.MEMBER);
    }

    @Transactional
    public void close(Long gid, Long meId) {
        GatheringMember me = requireMember(gid, meId);
        if (me.getRole() != GatheringRole.OWNER) throw new BusinessException("모임장만 모임을 닫을 수 있어요.");
        get(gid).setClosed(true);
    }

    private GatheringMember row(Long gid, Long rowId) {
        return memberRowRepository.findById(rowId)
                .filter(r -> r.getGathering().getId().equals(gid) && r.isActive())
                .orElseThrow(() -> new EntityNotFoundException("멤버를 찾을 수 없어요."));
    }

    private Member member(Long id) {
        Member m = memberRepository.findById(id).orElseThrow(() -> new EntityNotFoundException("회원을 찾을 수 없어요."));
        if (!m.isActive()) throw new BusinessException("사용할 수 없는 계정이에요.");
        return m;
    }

    static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.strip();
    }
}
