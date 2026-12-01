package com.teagather.gathering.constant;

import lombok.Getter;

// 모임 안의 역할 : 모임장 1명 · 운영진 여러 명 · 멤버
@Getter
public enum GatheringRole {
    OWNER("모임장"),
    MANAGER("운영진"),
    MEMBER("멤버");

    private final String label;

    GatheringRole(String label) {
        this.label = label;
    }

    // 공지 게시판 쓰기, 일정 만들기, 모임 관리
    public boolean isStaff() {
        return this != MEMBER;
    }
}
