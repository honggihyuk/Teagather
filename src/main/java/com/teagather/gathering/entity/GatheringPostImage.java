package com.teagather.gathering.entity;

import jakarta.persistence.*;
import lombok.*;

// 게시글 사진 : 공개 폴더(static)가 아닌 app.gathering.upload-dir 에 UUID 이름으로 저장하고,
// 컨트롤러가 글이 지워지지 않았는지 확인한 뒤 내려준다 (InhaWorks ChatAttachment 와 같은 방식)
@Entity
@Table(name = "gathering_post_image", indexes = @Index(name = "idx_gathering_post_image", columnList = "post_id, sort_order"))
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatheringPostImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private GatheringPost post;

    @Column(nullable = false, length = 255)
    private String originalName;

    @Column(nullable = false, length = 120)
    private String storedName;              // 업로드 폴더 기준 상대 경로 (202612/uuid.jpg)

    @Column(nullable = false, length = 40)
    private String contentType;

    private long size;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
