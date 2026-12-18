package com.tandem.study.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface NotebookRepository extends JpaRepository<NotebookRow, UUID> {
    List<NotebookRow> findByOwnerIdOrderByCreatedAtDesc(long ownerId);
}
