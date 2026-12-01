package com.teagather.gathering.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

// 일정 만들기
@Getter
@Setter
public class EventForm {

    @NotBlank(message = "일정 이름을 입력해 주세요.")
    @Size(max = 60, message = "일정 이름은 60자까지예요.")
    private String title;

    @Size(max = 1000, message = "설명은 1000자까지예요.")
    private String description;

    @NotNull(message = "날짜와 시간을 골라 주세요.")
    @Future(message = "지난 시간에는 일정을 만들 수 없어요.")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private LocalDateTime startAt;

    @Size(max = 40, message = "장소는 40자까지예요.")
    private String place;

    @Min(value = 30, message = "30분 이상으로 잡아 주세요.")
    @Max(value = 600, message = "10시간까지 잡을 수 있어요.")
    private int durationMinutes = 120;

    private Long roomId;                    // 카페 룸 (선택) : 고르면 같은 시간 다른 예약과 겹치는지 확인한다

    @Min(value = 2, message = "정원은 2명 이상이에요.")
    @Max(value = 100, message = "정원은 100명까지예요.")
    private int capacity = 10;
}
