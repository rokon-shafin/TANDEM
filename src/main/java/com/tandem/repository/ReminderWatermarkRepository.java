package com.tandem.repository;

import com.tandem.model.ReminderWatermark;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReminderWatermarkRepository extends JpaRepository<ReminderWatermark, String> {
    @Modifying
    @Query(value = """
        insert into reminder_watermarks(job_name, processed_through)
        values (:job, :cursor) on conflict (job_name) do nothing
        """, nativeQuery = true)
    int initialize(@Param("job") String job, @Param("cursor") Instant cursor);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from ReminderWatermark w where w.jobName = :job")
    ReminderWatermark lock(@Param("job") String job);
}
