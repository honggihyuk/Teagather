package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GatheringCommentRepository extends JpaRepository<GatheringComment, Long> {

    @Query("select c from GatheringComment c join fetch c.author where c.post.id = :pid and c.deleted = false order by c.id")
    List<GatheringComment> findVisible(@Param("pid") Long postId);

    @Query("select c from GatheringComment c join fetch c.post where c.id = :id and c.post.id = :pid and c.deleted = false")
    Optional<GatheringComment> findVisible(@Param("id") Long id, @Param("pid") Long postId);

    @Query("select c.post.id, count(c) from GatheringComment c where c.deleted = false and c.post.id in :ids group by c.post.id")
    List<Object[]> countByPosts(@Param("ids") Collection<Long> postIds);
}
