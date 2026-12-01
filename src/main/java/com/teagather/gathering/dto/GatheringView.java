package com.teagather.gathering.dto;

import com.teagather.gathering.constant.GatheringRole;
import com.teagather.gathering.entity.Gathering;
import com.teagather.gathering.entity.GatheringBoard;
import com.teagather.gathering.entity.GatheringMember;

import java.util.List;

// 모임 화면 공통 (왼쪽 모임 카드 · 메뉴 · 게시판 목록) : me 는 가입하지 않았으면 null
public record GatheringView(Gathering gathering, GatheringMember me, long memberCount, long postCount,
                            List<GatheringBoard> boards) {

    public boolean isJoined() {
        return me != null && me.isActive();
    }

    public boolean isStaff() {
        return me != null && me.isStaff();
    }

    public boolean isOwner() {
        return isJoined() && me.getRole() == GatheringRole.OWNER;
    }

    public GatheringBoard getNoticeBoard() {
        return boards.stream().filter(GatheringBoard::isNotice).findFirst().orElse(null);
    }

    // 내가 글을 쓸 수 있는 게시판
    public List<GatheringBoard> getWritableBoards() {
        return boards.stream().filter(b -> !b.isStaffOnly() || isStaff()).toList();
    }
}
