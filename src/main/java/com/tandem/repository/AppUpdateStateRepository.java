package com.tandem.repository;

import com.tandem.model.AppUpdateState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AppUpdateStateRepository extends JpaRepository<AppUpdateState, Long> {

    /** Row-locked read so approve/hold cannot race each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AppUpdateState s where s.id = :id")
    Optional<AppUpdateState> findByIdForUpdate(@Param("id") Long id);
}
