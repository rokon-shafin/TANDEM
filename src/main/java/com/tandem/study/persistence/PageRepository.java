package com.tandem.study.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface PageRepository extends JpaRepository<PageRow, UUID> {
    List<PageRow> findByNotebookIdOrderByDateDesc(UUID notebookId);
    List<PageRow> findByNotebookIdInOrderByDateDesc(List<UUID> notebookIds);
    java.util.Optional<PageRow> findByNotebookIdAndDate(UUID notebookId, LocalDate date);
    List<PageRow> findByNotebookIdInAndDateAndArchivedAtIsNull(List<UUID> notebookIds, LocalDate date);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PageRow p where p.id = :id")
    java.util.Optional<PageRow> lockPage(@Param("id") UUID id);
}
