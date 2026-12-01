package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringBoard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GatheringBoardRepository extends JpaRepository<GatheringBoard, Long> {

    List<GatheringBoard> findByGatheringIdAndDeletedFalseOrderBySortOrderAscIdAsc(Long gatheringId);

    Optional<GatheringBoard> findByIdAndGatheringIdAndDeletedFalse(Long id, Long gatheringId);

    Optional<GatheringBoard> findFirstByGatheringIdAndDefaultBoardTrue(Long gatheringId);
}
