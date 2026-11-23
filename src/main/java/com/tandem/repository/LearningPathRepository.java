package com.tandem.repository;
import com.tandem.model.LearningPath;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import java.util.List;import java.util.Optional;
public interface LearningPathRepository extends JpaRepository<LearningPath,Long>{@EntityGraph(attributePaths={"owner","goal"}) List<LearningPath> findAllByOwnerIdOrderByCreatedAtDesc(Long owner);@EntityGraph(attributePaths={"owner","goal"}) List<LearningPath> findAllByOrderByCreatedAtDesc();Optional<LearningPath> findByIdAndOwnerId(Long id,Long owner);}
