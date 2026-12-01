package com.teagather.gathering.entity;

import jakarta.persistence.*;
import lombok.*;

// 모임 게시판 (자유 게시판 · 공지사항 · 가입인사 · 모임 후기 …)
//  staffOnly    : 모임장·운영진만 글쓰기 (공지사항)
//  defaultBoard : 지울 수 없는 기본 게시판. 다른 게시판을 지우면 그 글은 여기로 옮긴다
//  notice       : 왼쪽 메뉴 "공지사항" 바로가기가 가리키는 게시판
@Entity
@Table(name = "gathering_board", indexes = @Index(name = "idx_gathering_board", columnList = "gathering_id, sort_order"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringBoard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Gathering gathering;

    @Column(nullable = false, length = 20)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean staffOnly;

    @Column(nullable = false)
    private boolean defaultBoard;

    @Column(nullable = false)
    private boolean notice;

    @Builder.Default
    @Column(nullable = false)
    private boolean deleted = false;        // 지운 게시판 (글은 기본 게시판으로 옮긴 뒤)
}
