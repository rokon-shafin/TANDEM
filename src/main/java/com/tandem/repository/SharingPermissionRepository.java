package com.tandem.repository;

import com.tandem.model.SharingPermission;
import com.tandem.model.SharingType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SharingPermissionRepository extends JpaRepository<SharingPermission, SharingPermission.Id> {

    @Query("select p from SharingPermission p where p.id.viewerId = :viewerId and p.id.subjectId = :subjectId")
    List<SharingPermission> findByViewerIdAndSubjectId(@Param("viewerId") Long viewerId,
                                                       @Param("subjectId") Long subjectId);

    @Query("select p from SharingPermission p where p.id.viewerId = :userId or p.id.subjectId = :userId")
    List<SharingPermission> findInvolving(@Param("userId") Long userId);

    @Query("select p.id.subjectId from SharingPermission p "
            + "where p.id.viewerId = :viewerId and p.id.type = :type and p.allowed = true")
    List<Long> findAllowedSubjectIds(@Param("viewerId") Long viewerId, @Param("type") SharingType type);
}
