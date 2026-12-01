package com.teagather.gathering.entity;

import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 좋아요 : (글, 회원) unique → 두 번 눌러도 하나
@Entity
@Table(name = "gathering_post_like",
        uniqueConstraints = @UniqueConstraint(name = "uk_gathering_post_like", columnNames = {"post_id", "member_id"}))
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringPostLike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GatheringPost post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member member;

    private LocalDateTime createdAt;
}
