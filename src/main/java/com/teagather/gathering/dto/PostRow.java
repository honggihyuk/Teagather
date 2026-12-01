package com.teagather.gathering.dto;

import com.teagather.gathering.entity.GatheringPost;

import java.util.List;

// 게시글 한 줄 (목록 · 상세 공통) : 작성자는 모임 닉네임으로 보여 준다
public record PostRow(GatheringPost post, String authorName, String authorInitials, long likes, long comments,
                      boolean liked, List<Long> imageIds) {

    public Long getThumbId() {
        return imageIds.isEmpty() ? null : imageIds.get(0);
    }

    public boolean isEdited() {
        return post.getUpdatedAt() != null;
    }
}
