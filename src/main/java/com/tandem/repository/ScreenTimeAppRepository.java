package com.tandem.repository;

import com.tandem.model.ScreenTimeApp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ScreenTimeAppRepository extends JpaRepository<ScreenTimeApp, ScreenTimeApp.Id> {

    @Query("select a from ScreenTimeApp a where a.id.userId = :userId and a.id.date >= :from "
            + "order by a.id.date asc, a.minutes desc, a.id.packageName asc")
    List<ScreenTimeApp> findByUserIdAndDateFrom(@Param("userId") Long userId, @Param("from") LocalDate from);
}
