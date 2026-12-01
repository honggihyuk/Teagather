package com.teagather.gathering.dto;

import com.teagather.gathering.entity.Gathering;

// 모임 목록 카드
public record GatheringCard(Gathering gathering, long memberCount, long postCount, boolean joined) {
}
