package com.tandem.repository;
import com.tandem.model.Activity; import org.springframework.data.jpa.repository.JpaRepository; import org.springframework.data.domain.Pageable; import org.springframework.data.jpa.repository.EntityGraph; import java.util.List;
public interface ActivityRepository extends JpaRepository<Activity,Long>{ @EntityGraph(attributePaths="actor") List<Activity> findAllByOrderByCreatedAtDesc(Pageable pageable); }
