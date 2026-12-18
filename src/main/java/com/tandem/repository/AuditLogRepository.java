package com.tandem.repository;
import com.tandem.model.AuditLog;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import java.util.List;
public interface AuditLogRepository extends JpaRepository<AuditLog,Long>{@EntityGraph(attributePaths={"administrator","affectedUser"}) List<AuditLog> findTop100ByOrderByCreatedAtDesc();}
