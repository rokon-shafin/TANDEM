package com.tandem.repository;
import com.tandem.model.DistractionEntry;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import java.util.List;import java.time.Instant;
public interface DistractionEntryRepository extends JpaRepository<DistractionEntry,Long>{@EntityGraph(attributePaths={"focusSession"}) List<DistractionEntry> findTop50ByOwnerIdOrderByOccurredAtDesc(Long ownerId);List<DistractionEntry> findAllByOwnerIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(Long ownerId,Instant from,Instant until);}
