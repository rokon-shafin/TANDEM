package com.tandem.repository;
import com.tandem.model.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;
public interface NotificationRepository extends JpaRepository<Notification,Long>{@EntityGraph(attributePaths="user") List<Notification> findAllByUserIdOrderByCreatedAtDesc(Long userId,Pageable page);@EntityGraph(attributePaths="user") Page<Notification> findAllByUserIdOrderByCreatedAtDescIdDesc(Long userId,Pageable page);List<Notification> findTop100ByUserIdAndIdGreaterThanOrderByIdAsc(Long userId,Long id);Optional<Notification> findFirstByUserIdOrderByIdDesc(Long userId);long countByUserIdAndReadAtIsNull(Long userId);Optional<Notification> findByIdAndUserId(Long id,Long userId);boolean existsByUserIdAndDedupeKey(Long userId,String key);Optional<Notification> findByUserIdAndDedupeKey(Long userId,String key);
@Modifying
@Query(value = """
    insert into notifications(user_id, title, body, link, notification_type, dedupe_key, created_at)
    values (:userId, :title, :body, :link, :type, :key, :createdAt)
    on conflict (user_id, dedupe_key) where dedupe_key is not null do nothing
    """, nativeQuery = true)
int insertReminderIfAbsent(@Param("userId") Long userId, @Param("title") String title,
        @Param("body") String body, @Param("link") String link, @Param("type") String type,
        @Param("key") String key, @Param("createdAt") Instant createdAt);
@Modifying @Query("update Notification n set n.readAt=:readAt where n.user.id=:userId and n.readAt is null") int markAllUnreadAsRead(@Param("userId") Long userId,@Param("readAt") Instant readAt);}
