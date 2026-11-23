package com.tandem.repository;
import com.tandem.model.Goal;import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.EntityGraph;import org.springframework.data.jpa.repository.Query;import org.springframework.data.repository.query.Param;import java.util.List;import java.util.Optional;import java.time.LocalDate;
public interface GoalRepository extends JpaRepository<Goal,Long>{
 @Query("select g from Goal g join fetch g.owner where g.deletedAt is null and (:admin = true or g.owner.id = :ownerId or (g.shared = true and g.hiddenFromMembers = false)) order by g.targetDate asc") List<Goal> findVisibleTo(@Param("ownerId") Long ownerId,@Param("admin") boolean admin);
 @Query("select g from Goal g join fetch g.owner where g.deletedAt is null and g.targetDate between :start and :end and (:admin = true or g.owner.id = :ownerId or (g.shared = true and g.hiddenFromMembers = false))") List<Goal> findCalendarVisibleTo(@Param("start") LocalDate start,@Param("end") LocalDate end,@Param("ownerId") Long ownerId,@Param("admin") boolean admin);
 @EntityGraph(attributePaths="owner") List<Goal> findAllByDeletedAtIsNotNullOrderByCreatedAtDesc();
 @Query("select count(g) from Goal g where g.deletedAt is null and g.status = :status and (:admin = true or g.owner.id = :ownerId or (g.shared = true and g.hiddenFromMembers = false))") long countVisibleByStatus(@Param("ownerId") Long ownerId,@Param("admin") boolean admin,@Param("status") Goal.Status status);
 @EntityGraph(attributePaths="owner") List<Goal> findAllByTargetDate(LocalDate targetDate);
 @EntityGraph(attributePaths="owner") List<Goal> findAllByOrderByTargetDateAsc();
 @EntityGraph(attributePaths="owner") Optional<Goal> findWithOwnerById(Long id);
 long countByOwnerIdAndStatus(Long ownerId,Goal.Status status);long countByStatus(Goal.Status status);
}
