package com.teagather.gathering.dto;

import com.teagather.gathering.entity.GatheringEvent;

import java.time.LocalDateTime;

// 일정 한 줄 : 모집중 / 마감 / 종료
public record EventRow(GatheringEvent event, long attendees, boolean attending) {

    public boolean isPast() {
        return event.getStartAt().isBefore(LocalDateTime.now());
    }

    public boolean isFull() {
        return attendees >= event.getCapacity();
    }

    public String getStatus() {
        if (isPast()) return "종료";
        return isFull() ? "마감" : "모집중";
    }

    // 상태 칩 색 (fragments/ui :: chip)
    public String getStatusChip() {
        if (isPast()) return "grey";
        return isFull() ? "outline" : "solid";
    }
}
