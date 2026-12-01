package com.teagather.gathering.entity;

import com.teagather.gathering.constant.GatheringRole;
import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 모임 멤버 (InhaWorks ChatParticipant 와 같은 방식)
//  (모임, 회원) unique → 같은 사람이 두 번 들어가지 않는다. 나가면 행을 지우지 않고 active=false (다시 가입하면 true)
//  nickname : 모임 안에서 쓰는 이름 (예: "Erin / 연수구"). 비우면 회원 이름
@Entity
@Table(name = "gathering_member",
        uniqueConstraints = @UniqueConstraint(name = "uk_gathering_member", columnNames = {"gathering_id", "member_id"}),
        indexes = @Index(name = "idx_gathering_member_member", columnList = "member_id, active"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Gathering gathering;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GatheringRole role;

    @Column(length = 30)
    private String nickname;

    @Column(length = 100)
    private String greeting;                // 한 줄 자기소개 (멤버 목록)

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    private LocalDateTime joinedAt;

    public String getDisplayName() {
        return (nickname == null || nickname.isBlank()) ? member.getDisplayName() : nickname;
    }

    public String getInitials() {
        String n = getDisplayName();
        return n.length() <= 2 ? n : n.substring(n.length() - 2);
    }

    public boolean isStaff() {
        return active && role.isStaff();
    }
}
