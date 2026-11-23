package com.tandem.repository;
import com.tandem.model.DailyReview;import org.springframework.data.jpa.repository.JpaRepository;import java.time.LocalDate;import java.util.Optional;
public interface DailyReviewRepository extends JpaRepository<DailyReview,Long>{Optional<DailyReview> findByOwnerIdAndReviewDate(Long ownerId,LocalDate date);}
