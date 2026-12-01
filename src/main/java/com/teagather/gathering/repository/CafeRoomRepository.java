package com.teagather.gathering.repository;

import com.teagather.gathering.entity.CafeRoom;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CafeRoomRepository extends JpaRepository<CafeRoom, Long> {

    List<CafeRoom> findAllByOrderBySortOrderAscIdAsc();

    List<CafeRoom> findByActiveTrueOrderBySortOrderAscIdAsc();

    boolean existsByName(String name);

    // 배정 : 이 룸 행을 잠가 같은 룸의 배정을 한 줄로 세운다 (겹침 검사와 저장 사이에 다른 배정이 끼지 않게)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from CafeRoom r where r.id = :id")
    Optional<CafeRoom> findForUpdate(@Param("id") Long id);
}
