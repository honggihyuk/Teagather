package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringPostLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface GatheringPostLikeRepository extends JpaRepository<GatheringPostLike, Long> {

    boolean existsByPostIdAndMemberId(Long postId, Long memberId);

    long countByPostId(Long postId);

    @Modifying(flushAutomatically = true)
    @Query("delete from GatheringPostLike l where l.post.id = :pid and l.member.id = :mid")
    int deleteMine(@Param("pid") Long postId, @Param("mid") Long memberId);

    @Query("select l.post.id, count(l) from GatheringPostLike l where l.post.id in :ids group by l.post.id")
    List<Object[]> countByPosts(@Param("ids") Collection<Long> postIds);

    @Query("select l.post.id from GatheringPostLike l where l.member.id = :mid and l.post.id in :ids")
    List<Long> findLikedPostIds(@Param("mid") Long memberId, @Param("ids") Collection<Long> postIds);
}
