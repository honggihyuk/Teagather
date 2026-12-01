package com.teagather.gathering.entity;

import jakarta.persistence.*;
import lombok.*;

// 카페 룸 (모임 공간) : 2층 큰 테이블, 2층 작은 방, 1층 창가 …
//  한 룸에는 같은 시간에 한 모임 일정만 (RoomReservationService 가 룸 행을 잠그고 겹침을 확인한다)
@Entity
@Table(name = "cafe_room")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CafeRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String name;

    @Column(nullable = false)
    private int capacity;                   // 최대 인원 (일정 정원이 이보다 크면 배정할 수 없다)

    @Column(length = 60)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;          // 쓰지 않는 룸 : 새 배정만 막고 지난 예약은 남긴다
}
