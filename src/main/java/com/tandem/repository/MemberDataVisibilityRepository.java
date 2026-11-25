package com.tandem.repository;
import com.tandem.model.MemberDataVisibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;
import java.util.Optional;
public interface MemberDataVisibilityRepository extends JpaRepository<MemberDataVisibility, Long> {
 Optional<MemberDataVisibility> findByOwnerIdAndViewerIdAndModule(Long ownerId, Long viewerId, String module);
 @EntityGraph(attributePaths={"owner","viewer"}) List<MemberDataVisibility> findAllByOrderByOwnerIdAscViewerIdAscModuleAsc();
}
