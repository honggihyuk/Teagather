package com.teagather.gathering.constant;

import lombok.Getter;

// 일정 참석자 상태 : 신청 → (당일 관리자 확인) 출석 / 불참
@Getter
public enum AttendeeStatus {
    APPLIED("신청", "outline"),
    ATTENDED("출석", "solid"),
    NO_SHOW("불참", "red");

    private final String label;
    private final String chip;

    AttendeeStatus(String label, String chip) {
        this.label = label;
        this.chip = chip;
    }
}
