package com.teagather.gathering.entity;

import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 모임 일정 (예: 12/5 토 14:00 영어 프리토킹, 정원 12명)
//  참석 신청은 일정 행을 잠근 뒤(SELECT … FOR UPDATE) 인원을 세서 정원을 넘지 않게 한다
@Entity
@Table(name = "gathering_event", indexes = @Index(name = "idx_gathering_event", columnList = "gathering_id, canceled, start_at"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Gathering gathering;

    @Column(nullable = false, length = 60)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    // 끝나는 시각 : 룸을 배정한 일정은 항상 채운다 (겹침 검사 기준). 예전 일정은 비어 있을 수 있어 getEnd() 로 읽는다
    @Column(name = "end_at")
    private LocalDateTime endAt;

    @ManyToOne(fetch = FetchType.LAZY)
    private CafeRoom room;                  // 배정된 룸 (없으면 미배정)

    @Column(length = 40)
    private String place;

    @Column(nullable = false)
    private int capacity;

    @ManyToOne(fetch = FetchType.LAZY)
    private Member createdBy;

    @Builder.Default
    @Column(nullable = false)
    private boolean canceled = false;

    private LocalDateTime created;

    public static final int DEFAULT_MINUTES = 120;

    public LocalDateTime getEnd() {
        return endAt != null ? endAt : startAt.plusMinutes(DEFAULT_MINUTES);
    }

    // 장소 표시 : 룸 > 직접 적은 장소
    public String getPlaceText() {
        return room != null ? room.getName() : place;
    }
}
