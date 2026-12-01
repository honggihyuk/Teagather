package com.teagather.gathering;

import com.teagather.common.exception.BusinessException;
import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.dto.EventForm;
import com.teagather.gathering.dto.GatheringForm;
import com.teagather.gathering.dto.GatheringView;
import com.teagather.gathering.entity.GatheringBoard;
import com.teagather.gathering.repository.GatheringEventAttendeeRepository;
import com.teagather.gathering.repository.GatheringPostImageRepository;
import com.teagather.gathering.repository.GatheringPostRepository;
import com.teagather.gathering.service.GatheringEventService;
import com.teagather.gathering.service.GatheringPostService;
import com.teagather.gathering.service.GatheringService;
import com.teagather.member.constant.MemberRole;
import com.teagather.member.entity.Member;
import com.teagather.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 모임 기능 : 권한 규칙 · 좋아요 멱등 · 일정 정원 동시성 · 게시판 삭제 · 사진 검증/내려받기 · 모든 화면 렌더링
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gathering;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.seed.enabled=false",
        "app.analysis.run-on-startup=false",
        "app.analysis.cron=-",
        "app.gathering.upload-dir=build/test-uploads/gathering"
})
class GatheringFeatureTest {

    // 1x1 PNG
    static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    @Autowired WebApplicationContext context;
    @Autowired GatheringService gatheringService;
    @Autowired GatheringPostService postService;
    @Autowired GatheringEventService eventService;
    @Autowired MemberRepository memberRepository;
    @Autowired GatheringPostRepository postRepository;
    @Autowired GatheringPostImageRepository imageRepository;
    @Autowired GatheringEventAttendeeRepository attendeeRepository;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    Member member(String prefix) {
        String u = prefix + UUID.randomUUID().toString().substring(0, 8);
        return memberRepository.save(Member.builder().username(u).password("x").name(prefix).role(MemberRole.CUSTOMER)
                .created(LocalDateTime.now()).build());
    }

    Long gathering(Member owner) {
        GatheringForm f = new GatheringForm();
        f.setName("영어 모임");
        f.setCategory(GatheringCategory.LANGUAGE);
        f.setSummary("영어로 수다");
        f.setIntro("소개\n둘째 줄");
        f.setPlace("2층");
        return gatheringService.create(owner.getId(), f);
    }

    GatheringBoard board(Long gid, String name) {
        return gatheringService.boards(gid).stream().filter(b -> b.getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void 만들면_기본_게시판_4개와_모임장이_생긴다() {
        Member owner = member("own");
        Long gid = gathering(owner);
        GatheringView v = gatheringService.view(gid, owner.getId());
        assertThat(v.boards()).extracting(GatheringBoard::getName).containsExactly("자유 게시판", "공지사항", "가입인사", "모임 후기");
        assertThat(v.isOwner()).isTrue();
        assertThat(v.memberCount()).isEqualTo(1);
        assertThat(v.getNoticeBoard().isStaffOnly()).isTrue();
    }

    @Test
    void 가입해야_글을_쓰고_공지는_운영진만() {
        Member owner = member("own");
        Member m = member("mem");
        Long gid = gathering(owner);
        Long free = board(gid, "자유 게시판").getId();
        Long notice = board(gid, "공지사항").getId();

        assertThatThrownBy(() -> postService.write(gid, m.getId(), free, "안녕", List.of()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("가입");
        gatheringService.join(gid, m.getId(), "에린", null);
        Long pid = postService.write(gid, m.getId(), free, "안녕하세요", List.of());
        assertThat(postService.detail(gid, pid, m.getId()).authorName()).isEqualTo("에린");

        assertThatThrownBy(() -> postService.write(gid, m.getId(), notice, "공지", List.of()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("운영진");
        gatheringService.changeRole(gid, owner.getId(), gatheringService.requireMember(gid, m.getId()).getId(), GatheringRole.MANAGER);
        assertThat(postService.write(gid, m.getId(), notice, "공지", List.of())).isNotNull();

        // 남의 글 수정 불가, 운영진은 남의 글 삭제 가능
        Long ownerPost = postService.write(gid, owner.getId(), free, "모임장 글", List.of());
        assertThatThrownBy(() -> postService.edit(gid, ownerPost, m.getId(), free, "바꿈", null, null))
                .isInstanceOf(BusinessException.class);
        postService.delete(gid, ownerPost, m.getId());
        assertThat(postRepository.findById(ownerPost).orElseThrow().isDeleted()).isTrue();
    }

    @Test
    void 좋아요는_두_번_눌러도_하나() {
        Member owner = member("own");
        Long gid = gathering(owner);
        Long pid = postService.write(gid, owner.getId(), board(gid, "자유 게시판").getId(), "글", List.of());
        assertThat(postService.setLike(gid, pid, owner.getId(), true)).isEqualTo(1);
        assertThat(postService.setLike(gid, pid, owner.getId(), true)).isEqualTo(1);
        assertThat(postService.setLike(gid, pid, owner.getId(), false)).isZero();
        assertThat(postService.setLike(gid, pid, owner.getId(), false)).isZero();
    }

    @Test
    void 일정_정원은_동시에_몰려도_넘지_않는다() throws Exception {
        Member owner = member("own");
        Long gid = gathering(owner);
        EventForm f = new EventForm();
        f.setTitle("프리토킹");
        f.setStartAt(LocalDateTime.now().plusDays(3));
        f.setCapacity(3);
        Long eid = eventService.create(gid, owner.getId(), f);
        List<Member> ms = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Member m = member("ev");
            gatheringService.join(gid, m.getId(), null, null);
            ms.add(m);
        }

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger full = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (Member m : ms) {
            fs.add(pool.submit(() -> {
                start.await();
                try {
                    eventService.attend(gid, eid, m.getId());
                } catch (BusinessException e) {
                    full.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> x : fs) x.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(attendeeRepository.countByEventId(eid)).isEqualTo(3);
        assertThat(full.get()).isEqualTo(7);
    }

    @Test
    void 게시판을_지우면_글은_기본_게시판으로() {
        Member owner = member("own");
        Long gid = gathering(owner);
        GatheringBoard review = board(gid, "모임 후기");
        Long pid = postService.write(gid, owner.getId(), review.getId(), "후기", List.of());
        gatheringService.deleteBoard(gid, owner.getId(), review.getId());
        assertThat(postService.post(gid, pid).getBoard().getName()).isEqualTo("자유 게시판");
        assertThat(gatheringService.boards(gid)).extracting(GatheringBoard::getName).doesNotContain("모임 후기");
        assertThatThrownBy(() -> gatheringService.deleteBoard(gid, owner.getId(), board(gid, "자유 게시판").getId()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void 모임장은_넘긴_뒤에만_나갈_수_있다() {
        Member owner = member("own");
        Member m = member("mem");
        Long gid = gathering(owner);
        gatheringService.join(gid, m.getId(), null, null);
        assertThatThrownBy(() -> gatheringService.leave(gid, owner.getId())).isInstanceOf(BusinessException.class);
        gatheringService.changeRole(gid, owner.getId(), gatheringService.requireMember(gid, m.getId()).getId(), GatheringRole.OWNER);
        gatheringService.leave(gid, owner.getId());
        assertThat(gatheringService.view(gid, m.getId()).isOwner()).isTrue();
        assertThat(gatheringService.view(gid, m.getId()).memberCount()).isEqualTo(1);
    }

    @Test
    void 사진이_아니면_거절하고_사진은_nosniff_로_내려준다() throws Exception {
        Member owner = member("own");
        Long gid = gathering(owner);
        Long free = board(gid, "자유 게시판").getId();

        // 확장자만 png 인 HTML : 매직 바이트로 거절
        MockMultipartFile fake = new MockMultipartFile("files", "x.png", "image/png", "<script>alert(1)</script>".getBytes());
        assertThatThrownBy(() -> postService.write(gid, owner.getId(), free, "글", List.of(fake)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("사진");

        // 웹으로 올리기 (multipart + CSRF)
        MvcResult r = mvc.perform(multipart("/gatherings/{g}/posts", gid)
                        .file(new MockMultipartFile("files", "a.png", "application/octet-stream", PNG))
                        .param("boardId", free.toString()).param("content", "사진 글")
                        .with(user(owner.getUsername())).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn();
        Long pid = Long.valueOf(r.getResponse().getRedirectedUrl().replaceAll(".*/posts/", ""));
        Long imageId = imageRepository.findByPostIdOrderBySortOrderAscIdAsc(pid).get(0).getId();

        mvc.perform(get("/gatherings/images/{id}", imageId).with(user(owner.getUsername())))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        // 로그인 안 하면 열리지 않는다
        mvc.perform(get("/gatherings/images/{id}", imageId)).andExpect(status().is3xxRedirection());
        // 글을 지우면 사진도 404
        postService.delete(gid, pid, owner.getId());
        mvc.perform(get("/gatherings/images/{id}", imageId).with(user(owner.getUsername()))).andExpect(status().isNotFound());
    }

    @Test
    void 좋아요_JSON_과_다른_모임_글_주소는_404() throws Exception {
        Member owner = member("own");
        Long gid = gathering(owner);
        Long other = gathering(owner);
        Long pid = postService.write(gid, owner.getId(), board(gid, "자유 게시판").getId(), "글", List.of());

        mvc.perform(post("/gatherings/{g}/posts/{p}/like", gid, pid).param("on", "true")
                        .header("Accept", "application/json").with(user(owner.getUsername())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.liked").value(true));
        mvc.perform(get("/gatherings/{g}/posts/{p}", other, pid).with(user(owner.getUsername())))
                .andExpect(status().isNotFound());
    }

    // 모든 모임 화면이 오류 없이 그려지는지 (가입자 · 비가입자)
    @Test
    void 모든_화면이_그려진다() throws Exception {
        Member owner = member("own");
        Member guest = member("guest");
        Long gid = gathering(owner);
        Long free = board(gid, "자유 게시판").getId();
        Long pid = postService.write(gid, owner.getId(), free, "첫 글\n둘째 줄",
                List.of(new MockMultipartFile("files", "a.png", "image/png", PNG)));
        postService.comment(gid, pid, owner.getId(), "댓글");
        EventForm f = new EventForm();
        f.setTitle("일정");
        f.setStartAt(LocalDateTime.now().plusDays(2));
        f.setCapacity(5);
        Long eid = eventService.create(gid, owner.getId(), f);

        String[] ownerPages = {"/gatherings", "/gatherings/new", "/gatherings/" + gid, "/gatherings/" + gid + "?tab=" + free,
                "/gatherings/" + gid + "/posts", "/gatherings/" + gid + "/posts?board=" + free,
                "/gatherings/" + gid + "/posts/new", "/gatherings/" + gid + "/posts/" + pid, "/gatherings/" + gid + "/posts/" + pid + "/edit",
                "/gatherings/" + gid + "/events", "/gatherings/" + gid + "/events?open=" + eid, "/gatherings/" + gid + "/events/new",
                "/gatherings/" + gid + "/members", "/gatherings/" + gid + "/album", "/gatherings/" + gid + "/manage"};
        for (String url : ownerPages) {
            mvc.perform(get(url).with(user(owner.getUsername()))).andExpect(status().isOk());
        }
        String[] guestPages = {"/gatherings", "/gatherings/" + gid, "/gatherings/" + gid + "/posts",
                "/gatherings/" + gid + "/posts/" + pid, "/gatherings/" + gid + "/events", "/gatherings/" + gid + "/members",
                "/gatherings/" + gid + "/album"};
        for (String url : guestPages) {
            mvc.perform(get(url).with(user(guest.getUsername()))).andExpect(status().isOk());
        }
        // 비가입자는 관리 화면 · 글쓰기 화면 불가
        mvc.perform(get("/gatherings/" + gid + "/manage").with(user(guest.getUsername()))).andExpect(status().isBadRequest());
        mvc.perform(get("/gatherings/" + gid + "/posts/new").with(user(guest.getUsername()))).andExpect(status().isBadRequest());
        // 로그인하지 않으면 로그인 화면으로
        mvc.perform(get("/gatherings")).andExpect(status().is3xxRedirection());
    }
}
