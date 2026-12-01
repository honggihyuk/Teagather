package com.teagather.gathering.repository;

import com.teagather.gathering.entity.GatheringMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GatheringMemberRepository extends JpaRepository<GatheringMember, Long> {

    @Query("select gm from GatheringMember gm join fetch gm.member where gm.gathering.id = :gid and gm.member.id = :mid")
    Optional<GatheringMember> findOne(@Param("gid") Long gatheringId, @Param("mid") Long memberId);

    // 멤버 목록 : 모임장 → 운영진 → 멤버, 같은 역할은 먼저 가입한 순
    @Query("select gm from GatheringMember gm join fetch gm.member where gm.gathering.id = :gid and gm.active = true"
            + " order by case gm.role when com.teagather.gathering.constant.GatheringRole.OWNER then 0"
            + " when com.teagather.gathering.constant.GatheringRole.MANAGER then 1 else 2 end, gm.joinedAt, gm.id")
    List<GatheringMember> findActive(@Param("gid") Long gatheringId);

    // 글·댓글 작성자의 모임 닉네임 (나간 멤버 포함)
    @Query("select gm from GatheringMember gm join fetch gm.member where gm.gathering.id = :gid and gm.member.id in :mids")
    List<GatheringMember> findByMembers(@Param("gid") Long gatheringId, @Param("mids") Collection<Long> memberIds);

    long countByGatheringIdAndActiveTrue(Long gatheringId);

    @Query("select gm.gathering.id, count(gm) from GatheringMember gm where gm.active = true and gm.gathering.id in :ids group by gm.gathering.id")
    List<Object[]> countActiveByGathering(@Param("ids") Collection<Long> gatheringIds);

    // 내가 가입한 모임 id
    @Query("select gm.gathering.id from GatheringMember gm where gm.member.id = :mid and gm.active = true")
    List<Long> findJoinedGatheringIds(@Param("mid") Long memberId);
}
