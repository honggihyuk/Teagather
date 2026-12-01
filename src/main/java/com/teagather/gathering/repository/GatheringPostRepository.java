package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringPost;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GatheringPostRepository extends JpaRepository<GatheringPost, Long> {

    @EntityGraph(attributePaths = {"author", "board"})
    Page<GatheringPost> findByGatheringIdAndDeletedFalseOrderByIdDesc(Long gatheringId, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "board"})
    Page<GatheringPost> findByGatheringIdAndBoardIdAndDeletedFalseOrderByIdDesc(Long gatheringId, Long boardId, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "board", "gathering"})
    Optional<GatheringPost> findByIdAndGatheringIdAndDeletedFalse(Long id, Long gatheringId);

    long countByGatheringIdAndDeletedFalse(Long gatheringId);

    @Query("select p.gathering.id, count(p) from GatheringPost p where p.deleted = false and p.gathering.id in :ids group by p.gathering.id")
    List<Object[]> countByGathering(@Param("ids") Collection<Long> gatheringIds);

    // 게시판을 지울 때 그 글을 기본 게시판으로 옮긴다
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GatheringPost p set p.board.id = :to where p.board.id = :from")
    int moveBoard(@Param("from") Long fromBoardId, @Param("to") Long toBoardId);
}
