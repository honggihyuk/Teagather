package com.teagather.gathering.repository;

import com.teagather.gathering.constant.GatheringCategory;
import com.teagather.gathering.entity.Gathering;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GatheringRepository extends JpaRepository<Gathering, Long> {

    // 목록 : 닫지 않은 모임, 종류·이름(한 줄 소개 포함) 검색
    @Query("select g from Gathering g where g.closed = false"
            + " and (:category is null or g.category = :category)"
            + " and (:q = '' or lower(g.name) like concat('%', :q, '%') or lower(coalesce(g.summary, '')) like concat('%', :q, '%'))"
            + " order by g.id desc")
    List<Gathering> search(@Param("category") GatheringCategory category, @Param("q") String q);
}
