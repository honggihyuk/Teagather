package com.teagather.gathering.constant;

import lombok.Getter;

// 모임 종류 : 카드 색(tone-*)과 아이콘을 같이 갖는다
@Getter
public enum GatheringCategory {
    LANGUAGE("언어 교환", "green", "globe"),
    HOBBY("취미 공유", "orange", "sparkle"),
    STUDY("스터디", "brown", "layers"),
    READING("독서", "cream", "book"),
    TEA("티 클래스", "yellow", "tea"),
    ETC("기타", "pink", "users");

    private final String label;
    private final String tone;
    private final String icon;

    GatheringCategory(String label, String tone, String icon) {
        this.label = label;
        this.tone = tone;
        this.icon = icon;
    }
}
