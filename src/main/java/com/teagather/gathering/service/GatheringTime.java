package com.teagather.gathering.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

// 화면 시간 표시 : ${@gatheringTime.ago(p.createdAt)} → "방금 전", "48분 전", "6시간 전", "3일 전", "2026.11.2"
@Component("gatheringTime")
public class GatheringTime {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.M.d");
    private static final DateTimeFormatter EVENT = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN);

    public String ago(LocalDateTime t) {
        if (t == null) return "";
        Duration d = Duration.between(t, LocalDateTime.now());
        if (d.isNegative() || d.toMinutes() < 1) return "방금 전";
        if (d.toMinutes() < 60) return d.toMinutes() + "분 전";
        if (d.toHours() < 24) return d.toHours() + "시간 전";
        if (d.toDays() < 7) return d.toDays() + "일 전";
        return t.format(DATE);
    }

    // 일정 시각 : "오후 7:00"
    public String clock(LocalDateTime t) {
        return t == null ? "" : t.format(EVENT);
    }
}
