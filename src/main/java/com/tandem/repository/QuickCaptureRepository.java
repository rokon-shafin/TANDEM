package com.tandem.repository;
import com.tandem.model.QuickCaptureItem;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import java.util.List;
public interface QuickCaptureRepository extends JpaRepository<QuickCaptureItem,Long>{@EntityGraph(attributePaths="owner") List<QuickCaptureItem> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId);}
