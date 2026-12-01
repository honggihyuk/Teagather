package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringPostImage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GatheringPostImageRepository extends JpaRepository<GatheringPostImage, Long> {

    @Query("select i from GatheringPostImage i where i.post.id in :ids order by i.post.id, i.sortOrder, i.id")
    List<GatheringPostImage> findByPosts(@Param("ids") Collection<Long> postIds);

    List<GatheringPostImage> findByPostIdOrderBySortOrderAscIdAsc(Long postId);

    // 앨범 : 지우지 않은 글의 사진, 최근 순
    @Query(value = "select i from GatheringPostImage i where i.post.gathering.id = :gid and i.post.deleted = false order by i.id desc",
            countQuery = "select count(i) from GatheringPostImage i where i.post.gathering.id = :gid and i.post.deleted = false")
    Page<GatheringPostImage> findAlbum(@Param("gid") Long gatheringId, Pageable pageable);

    // 사진 내려받기 : 글이 지워지지 않은 것만
    @Query("select i from GatheringPostImage i join fetch i.post p where i.id = :id and p.deleted = false")
    Optional<GatheringPostImage> findVisible(@Param("id") Long id);
}
