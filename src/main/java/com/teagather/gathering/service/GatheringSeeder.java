package com.teagather.gathering.service;

import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.entity.*;
import com.teagather.gathering.repository.*;
import com.teagather.member.entity.Member;
import com.teagather.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// 모임 예시 데이터 (app.seed.enabled) : 모임이 하나도 없고 예시 고객(customer1~)이 있을 때만 한 번
//  DataInitializer(ApplicationRunner) 가 고객을 만든 뒤에 돌도록 ApplicationReadyEvent 에서 실행한다
@Slf4j
@Component
@RequiredArgsConstructor
public class GatheringSeeder {

    private final GatheringRepository gatheringRepository;
    private final GatheringMemberRepository memberRowRepository;
    private final GatheringBoardRepository boardRepository;
    private final GatheringPostRepository postRepository;
    private final GatheringCommentRepository commentRepository;
    private final GatheringPostLikeRepository likeRepository;
    private final GatheringEventRepository eventRepository;
    private final GatheringEventAttendeeRepository attendeeRepository;
    private final MemberRepository memberRepository;
    private final CafeRoomRepository roomRepository;

    @Value("${app.seed.enabled:true}")
    private boolean seedEnabled;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        if (!seedEnabled) return;
        // 룸 : 모임 예시 데이터와 따로 (이미 모임이 있는 DB 에도 룸은 만든다)
        if (roomRepository.count() == 0) {
            roomRepository.save(CafeRoom.builder().name("2층 큰 테이블").capacity(30).description("빔프로젝터 · 화이트보드").sortOrder(0).build());
            roomRepository.save(CafeRoom.builder().name("2층 작은 방").capacity(10).description("문 닫히는 조용한 방").sortOrder(1).build());
            roomRepository.save(CafeRoom.builder().name("1층 창가").capacity(12).description("긴 테이블 2개").sortOrder(2).build());
            log.info("=======> 카페 룸 예시 데이터 생성 (3개)");
        }
        if (gatheringRepository.count() > 0) return;
        List<Member> people = new ArrayList<>();
        for (int i = 1; i <= 40; i++) memberRepository.findByUsername("customer" + i).ifPresent(people::add);
        if (people.size() < 40) return;
        Random rnd = new Random(20261201L);

        english(people.subList(0, 24), rnd);
        boardGame(people.subList(14, 30), rnd);
        japanese(people.subList(28, 40), rnd);
        log.info("=======> 모임 예시 데이터 생성 (3개)");
    }

    private void english(List<Member> ms, Random rnd) {
        Gathering g = gathering("토요일 영어 프리토킹 · Teagather", "원어민 리더와 함께하는 부담 없는 영어 대화",
                "차 한 잔 시켜 놓고 영어로 수다 떠는 모임이에요.\n\n"
                        + "- 매주 토요일 오후 2시, 2층 큰 테이블\n- 레벨 상관없이 누구나 (초보 환영!)\n"
                        + "- 주제 카드로 4~5명씩 테이블 토크 → 마지막 10분은 오늘의 표현 정리\n\n"
                        + "참가비는 없고, 음료 한 잔만 주문해 주세요. 처음 오시면 가입인사 게시판에 한 줄 남겨 주세요 :)",
                GatheringCategory.LANGUAGE, "Teagather 2층 큰 테이블", "매주 토 오후 2시", ms, "James / 리더", rnd);
        List<GatheringBoard> b = boards(g);
        post(g, b.get(1), ms.get(0), "📢 12월 모임 안내\n\n12월은 매주 토요일 오후 2시에 그대로 진행해요. 12/27 은 연말 파티로 1시간 길게 해요 (쿠키 준비할게요!).\n일정 게시판에서 참석 신청 꼭 눌러 주세요.", 2, ms, rnd);
        post(g, b.get(0), ms.get(3), "오늘 처음 참석했는데 생각보다 훨씬 편한 분위기였어요. 리더님이 말 꺼내기 쉽게 질문을 계속 던져 주셔서 영어 울렁증이 좀 사라졌어요. 밀크티도 맛있었습니다 ㅎㅎ", 30, ms, rnd);
        post(g, b.get(3), ms.get(7), "지난주 주제가 'Your comfort food' 였는데 다들 이야기가 너무 재밌었어요. 떡볶이를 영어로 설명하는 게 이렇게 어려울 줄은... 다음 주도 갈게요!", 54, ms, rnd);
        post(g, b.get(2), ms.get(12), "안녕하세요! 송도 사는 직장인이에요. 회화 감 다시 찾고 싶어서 가입했습니다. 잘 부탁드려요 🙌", 80, ms, rnd);
        post(g, b.get(0), ms.get(5), "혹시 다음 주에 쓸 주제 추천 받아요. 저는 'Travel mistakes' 해 보고 싶어요.", 120, ms, rnd);
        post(g, b.get(3), ms.get(9), "모임 끝나고 남아서 몇 분이랑 30분 더 이야기했어요. 사장님이 리필도 챙겨 주셔서 감사했어요!", 170, ms, rnd);
        event(g, ms.get(0), "12월 첫째 주 프리토킹 · Holiday plans", 4, 14, 20, ms, rnd, 9);
        event(g, ms.get(0), "12월 둘째 주 프리토킹 · Food & Culture", 11, 14, 20, ms, rnd, 4);
        event(g, ms.get(0), "연말 파티 · Secret Santa 🎁", 25, 14, 30, ms, rnd, 12);
        event(g, ms.get(0), "11월 마지막 프리토킹", -3, 14, 20, ms, rnd, 15);
    }

    private void boardGame(List<Member> ms, Random rnd) {
        Gathering g = gathering("보드게임 & 티타임", "평일 저녁, 차 마시며 가볍게 보드게임",
                "퇴근 후 머리 식히기 좋은 가벼운 보드게임 모임이에요.\n게임은 모임에서 준비하고, 새 게임 들고 오시면 대환영!\n\n4~6명씩 테이블을 나눠서 해요.",
                GatheringCategory.HOBBY, "Teagather 1층 창가", "격주 수 오후 7시 30분", ms, null, rnd);
        List<GatheringBoard> b = boards(g);
        post(g, b.get(1), ms.get(0), "📢 이번 주 수요일은 '스플렌더' 토너먼트 해요! 처음이신 분도 룰 설명해 드려요.", 5, ms, rnd);
        post(g, b.get(3), ms.get(4), "할리갈리 하다가 너무 크게 웃어서 사장님 눈치 봤네요 ㅋㅋ 다음엔 조용한 게임으로...", 46, ms, rnd);
        post(g, b.get(2), ms.get(9), "보드게임 좋아하는 대학생입니다! 코드네임 잘해요 😎", 98, ms, rnd);
        event(g, ms.get(0), "스플렌더 토너먼트", 3, 19, 12, ms, rnd, 7);
        event(g, ms.get(0), "신작 보드게임 체험의 날", 17, 19, 12, ms, rnd, 3);
    }

    private void japanese(List<Member> ms, Random rnd) {
        Gathering g = gathering("일본어 · 한국어 언어 교환", "일본인 친구와 30분씩 서로의 언어로",
                "日本語と韓国語のランゲージエクスチェンジ！\n일본어 30분 + 한국어 30분, 짝을 바꿔 가며 이야기해요.\n초급도 괜찮아요.",
                GatheringCategory.LANGUAGE, "Teagather 2층 작은 방", "매주 일 오전 11시", ms, "유키 / Yuki", rnd);
        List<GatheringBoard> b = boards(g);
        post(g, b.get(0), ms.get(2), "오늘 배운 표현 : 「お疲れ様です」는 회사 말고 친구 사이에도 쓰는지 궁금했는데 상황에 따라 다르다고 하네요!", 20, ms, rnd);
        post(g, b.get(2), ms.get(5), "はじめまして！韓国語を勉強している会社員です。よろしくお願いします。", 66, ms, rnd);
        event(g, ms.get(0), "언어 교환 · 겨울 여행 이야기", 6, 11, 10, ms, rnd, 5);
    }

    // ---------- 만들기 도우미 ----------

    private Gathering gathering(String name, String summary, String intro, GatheringCategory cat, String place, String time,
                                List<Member> ms, String ownerNick, Random rnd) {
        LocalDateTime created = LocalDateTime.now().minusDays(120 + rnd.nextInt(60));
        Gathering g = gatheringRepository.save(Gathering.builder().name(name).summary(summary).intro(intro).category(cat)
                .place(place).regularTime(time).owner(ms.get(0)).created(created).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("자유 게시판").sortOrder(0).defaultBoard(true).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("공지사항").sortOrder(1).staffOnly(true).notice(true).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("가입인사").sortOrder(2).build());
        boardRepository.save(GatheringBoard.builder().gathering(g).name("모임 후기").sortOrder(3).build());
        String[] greetings = {"영어 초보예요, 잘 부탁드려요!", "주말마다 와요 :)", "차 좋아하는 직장인", null, null, "대학생입니다", null};
        for (int i = 0; i < ms.size(); i++) {
            GatheringRole role = i == 0 ? GatheringRole.OWNER : (i <= 2 ? GatheringRole.MANAGER : GatheringRole.MEMBER);
            memberRowRepository.save(GatheringMember.builder().gathering(g).member(ms.get(i)).role(role)
                    .nickname(i == 0 ? ownerNick : null).greeting(greetings[rnd.nextInt(greetings.length)])
                    .joinedAt(created.plusDays(i * 3L)).build());
        }
        return g;
    }

    private List<GatheringBoard> boards(Gathering g) {
        return boardRepository.findByGatheringIdAndDeletedFalseOrderBySortOrderAscIdAsc(g.getId());
    }

    private void post(Gathering g, GatheringBoard board, Member author, String content, int hoursAgo, List<Member> ms, Random rnd) {
        GatheringPost p = postRepository.save(GatheringPost.builder().gathering(g).board(board).author(author).content(content)
                .createdAt(LocalDateTime.now().minusHours(hoursAgo)).build());
        // 좋아요 누른 사람 : 멤버를 섞어 앞에서부터 (같은 사람이 두 번 들어가지 않게)
        List<Member> shuffled = new ArrayList<>(ms);
        java.util.Collections.shuffle(shuffled, rnd);
        int likes = 1 + rnd.nextInt(Math.min(8, ms.size()));
        for (int i = 0; i < likes; i++) {
            likeRepository.save(GatheringPostLike.builder().post(p).member(shuffled.get(i)).createdAt(p.getCreatedAt()).build());
        }
        String[] replies = {"저도 같은 생각이에요!", "다음에 꼭 같이해요 :)", "좋은 글 감사해요 🙏", "환영해요! 이번 주에 봬요"};
        int n = rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            commentRepository.save(GatheringComment.builder().post(p).author(ms.get(rnd.nextInt(ms.size())))
                    .content(replies[rnd.nextInt(replies.length)]).createdAt(p.getCreatedAt().plusMinutes(10L + i * 25L)).build());
        }
    }

    private void event(Gathering g, Member by, String title, int daysFromNow, int hour, int cap, List<Member> ms, Random rnd, int going) {
        GatheringEvent e = eventRepository.save(GatheringEvent.builder().gathering(g).title(title)
                .description("음료 한 잔 주문 부탁드려요. 늦으시면 공지 글에 댓글로 알려 주세요.")
                .startAt(LocalDate.now().plusDays(daysFromNow).atTime(LocalTime.of(hour, 0)))
                .endAt(LocalDate.now().plusDays(daysFromNow).atTime(LocalTime.of(hour, 0)).plusMinutes(GatheringEvent.DEFAULT_MINUTES))
                // 모이는 곳 이름에 룸 이름이 들어 있으면 그 룸으로 예약 (예시 일정끼리는 룸·시간이 겹치지 않는다)
                .room(roomRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                        .filter(r -> g.getPlace() != null && g.getPlace().contains(r.getName())).findFirst().orElse(null))
                .place(g.getPlace())
                .capacity(cap).createdBy(by).created(LocalDateTime.now().minusDays(7)).build());
        for (int i = 0; i < Math.min(going, Math.min(cap, ms.size())); i++) {
            attendeeRepository.save(GatheringEventAttendee.builder().event(e).member(ms.get(i)).joinedAt(LocalDateTime.now().minusDays(3)).build());
        }
    }
}
