package com.tandem.repository;
import com.tandem.model.TimeEntry;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import java.util.*;
public interface TimeEntryRepository extends JpaRepository<TimeEntry,Long>{@EntityGraph(attributePaths={"task","activity"}) Optional<TimeEntry> findFirstByOwnerIdAndStoppedAtIsNull(Long owner);@EntityGraph(attributePaths={"task","activity"}) List<TimeEntry> findTop50ByOwnerIdOrderByStartedAtDesc(Long owner);}
