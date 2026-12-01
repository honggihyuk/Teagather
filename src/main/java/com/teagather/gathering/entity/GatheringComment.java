package com.teagather.gathering.entity;

import com.teagather.member.entity.Member;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// 게시글 댓글
@Entity
@Table(name = "gathering_comment", indexes = @Index(name = "idx_gathering_comment_post", columnList = "post_id, deleted, id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringComment {

    public static final int MAX_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GatheringPost post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Member author;

    @Column(nullable = false, length = MAX_LENGTH)
    private String content;

    @Builder.Default
    @Column(nullable = false)
    private boolean deleted = false;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
