package com.teagather.gathering.dto;

import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.entity.Gathering;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// 모임 만들기 · 정보 수정
@Getter
@Setter
public class GatheringForm {

    @NotBlank(message = "모임 이름을 입력해 주세요.")
    @Size(max = 40, message = "모임 이름은 40자까지예요.")
    private String name;

    @Size(max = 60, message = "한 줄 소개는 60자까지예요.")
    private String summary;

    @Size(max = 2000, message = "소개는 2000자까지예요.")
    private String intro;

    @NotNull(message = "모임 종류를 골라 주세요.")
    private GatheringCategory category;

    @Size(max = 40, message = "모이는 곳은 40자까지예요.")
    private String place;

    @Size(max = 40, message = "정기 모임은 40자까지예요.")
    private String regularTime;

    @Size(max = 30, message = "모임 닉네임은 30자까지예요.")
    private String nickname;                // 만들 때만 : 이 모임에서 쓸 내 이름

    public static GatheringForm of(Gathering g) {
        GatheringForm f = new GatheringForm();
        f.setName(g.getName());
        f.setSummary(g.getSummary());
        f.setIntro(g.getIntro());
        f.setCategory(g.getCategory());
        f.setPlace(g.getPlace());
        f.setRegularTime(g.getRegularTime());
        return f;
    }
}
