package com.teagather.gathering.entity;

import com.teagather.gathering.constant.AttendeeStatus;
import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 일정 참석자 : (일정, 회원) unique
//  status 는 관리자가 당일 출석/불참을 체크한다. 이전 데이터(컬럼 추가 전)는 null → 신청으로 본다
@Entity
@Table(name = "gathering_event_attendee",
        uniqueConstraints = @UniqueConstraint(name = "uk_gathering_event_attendee", columnNames = {"event_id", "member_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringEventAttendee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GatheringEvent event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member member;

    private LocalDateTime joinedAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AttendeeStatus status;

    private LocalDateTime checkedAt;        // 출석/불참을 체크한 시각

    @Column(name = "added_by_admin")
    private Boolean addedByAdmin;           // 관리자가 직접 넣은 참석자 (이전 데이터는 null : 기존 행이 있는 표에 NOT NULL 컬럼을 더하지 않게)

    public boolean isAdminAdded() {
        return Boolean.TRUE.equals(addedByAdmin);
    }

    public AttendeeStatus getStatus() {
        return status == null ? AttendeeStatus.APPLIED : status;
    }
}
