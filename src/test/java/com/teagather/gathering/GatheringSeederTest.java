package com.teagather.gathering;

import com.teagather.gathering.repository.GatheringPostRepository;
import com.teagather.gathering.repository.GatheringRepository;
import com.teagather.gathering.service.GatheringSeeder;
import com.teagather.member.constant.MemberRole;
import com.teagather.member.entity.Member;
import com.teagather.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

// 예시 데이터 : 고객 40명이 있으면 모임 3개를 만들고, 두 번 돌려도 다시 만들지 않는다
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gseed;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.seed.enabled=false",
        "app.analysis.run-on-startup=false",
        "app.analysis.cron=-"
})
class GatheringSeederTest {

    @Autowired GatheringSeeder seeder;
    @Autowired MemberRepository memberRepository;
    @Autowired GatheringRepository gatheringRepository;
    @Autowired GatheringPostRepository postRepository;

    @Test
    void 예시_모임_3개를_한_번만_만든다() {
        for (int i = 1; i <= 40; i++) {
            memberRepository.save(Member.builder().username("customer" + i).password("x").name("고객" + i)
                    .role(MemberRole.CUSTOMER).created(LocalDateTime.now()).build());
        }
        ReflectionTestUtils.setField(seeder, "seedEnabled", true);
        seeder.seed();
        seeder.seed();
        assertThat(gatheringRepository.count()).isEqualTo(3);
        assertThat(postRepository.count()).isEqualTo(11);
    }
}
