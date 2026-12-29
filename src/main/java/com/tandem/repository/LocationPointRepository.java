package com.tandem.repository;

import com.tandem.model.LocationPoint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface LocationPointRepository extends JpaRepository<LocationPoint, Long> {

    /** Newest fix first; callers pass a page of size 1 for the live position. */
    List<LocationPoint> findByUserIdOrderByRecordedAtDescIdDesc(Long userId, Pageable pageable);

    /** Newest first so a capped history keeps the most recent points. */
    List<LocationPoint> findByUserIdAndRecordedAtGreaterThanEqualOrderByRecordedAtDescIdDesc(
            Long userId, Instant since, Pageable pageable);

    /** Retention prune, run opportunistically for the uploading user. */
    @Modifying
    @Query("delete from LocationPoint p where p.userId = :userId and p.recordedAt < :cutoff")
    int deleteByUserIdAndRecordedAtBefore(@Param("userId") Long userId, @Param("cutoff") Instant cutoff);
}
