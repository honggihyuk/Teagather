package com.teagather.gathering.entity;

import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 모임 (언어 교환, 취미 공유 …) : 카페에서 정기적으로 만나는 그룹
//  멤버 수·게시글 수는 저장하지 않고 화면마다 묶음 count 쿼리로 센다 (동시 가입·삭제에도 숫자가 어긋나지 않게)
@Entity
@Table(name = "gathering", indexes = @Index(name = "idx_gathering_category", columnList = "category, closed"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Gathering {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(length = 60)
    private String summary;                 // 한 줄 소개 (목록 카드)

    @Column(length = 2000)
    private String intro;                   // 소개 (홈 왼쪽)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GatheringCategory category;

    @Column(length = 40)
    private String place;                   // 모이는 곳 (예: Teagather 2층 큰 테이블)

    @Column(length = 40)
    private String regularTime;             // 정기 모임 (예: 매주 토 오후 2시)

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member owner;

    @Builder.Default
    @Column(nullable = false)
    private boolean closed = false;         // 닫은 모임 : 목록에서 숨기고 글쓰기·가입을 막는다

    private LocalDateTime created;

    // 동그라미에 넣을 글자 (이름 앞 2글자)
    public String getInitials() {
        String n = name == null ? "" : name.strip();
        return n.length() <= 2 ? n : n.substring(0, 2);
    }
}
