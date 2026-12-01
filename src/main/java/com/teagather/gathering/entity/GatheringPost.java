package com.teagather.gathering.entity;

import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 모임 게시글 : 제목 없이 본문 + 사진 (당근 모임 게시글과 같은 형태)
//  지우면 deleted=true (댓글·좋아요·사진 기록은 남기고 화면에서만 숨긴다)
@Entity
@Table(name = "gathering_post", indexes = {
        @Index(name = "idx_gathering_post_list", columnList = "gathering_id, deleted, id"),
        @Index(name = "idx_gathering_post_board", columnList = "board_id, deleted, id")})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringPost {

    public static final int MAX_LENGTH = 4000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Gathering gathering;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GatheringBoard board;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member author;

    @Column(nullable = false, length = MAX_LENGTH)
    private String content;

    @Builder.Default
    @Column(nullable = false)
    private boolean deleted = false;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
