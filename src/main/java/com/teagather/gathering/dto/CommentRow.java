package com.teagather.gathering.dto;

import com.teagather.gathering.entity.GatheringComment;

// 댓글 한 줄 : canDelete = 내가 쓴 댓글이거나 내가 운영진
public record CommentRow(GatheringComment comment, String authorName, String authorInitials, boolean canDelete) {
}
