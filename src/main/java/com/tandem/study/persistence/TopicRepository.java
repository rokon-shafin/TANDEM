package com.tandem.study.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface TopicRepository extends JpaRepository<TopicRow, UUID> {
    List<TopicRow> findByPageIdOrderByPositionAscIdAsc(UUID pageId);
    List<TopicRow> findByPageIdInOrderByPageIdAscPositionAscIdAsc(List<UUID> pageIds);
}
