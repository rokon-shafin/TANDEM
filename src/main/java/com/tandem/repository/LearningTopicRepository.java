package com.tandem.repository;
import com.tandem.model.LearningTopic;import org.springframework.data.jpa.repository.JpaRepository;import java.util.List;
public interface LearningTopicRepository extends JpaRepository<LearningTopic,Long>{List<LearningTopic> findAllByPathIdOrderBySortOrderAsc(Long pathId);long countByPathId(Long pathId);long countByPathIdAndStatus(Long pathId,LearningTopic.Status status);}
