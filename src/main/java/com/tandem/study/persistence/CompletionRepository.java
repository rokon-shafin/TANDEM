package com.tandem.study.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Collection;
import java.util.UUID;

public interface CompletionRepository extends JpaRepository<CompletionRow, UUID> {
    List<CompletionRow> findByTopicIdInOrderByTopicIdAscSequenceAsc(Collection<UUID> topicIds);
}
