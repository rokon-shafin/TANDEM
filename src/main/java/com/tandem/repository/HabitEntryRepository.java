package com.tandem.repository;
import com.tandem.model.HabitEntry;import org.springframework.data.jpa.repository.JpaRepository;import java.time.LocalDate;import java.util.*;
public interface HabitEntryRepository extends JpaRepository<HabitEntry,Long>{Optional<HabitEntry> findByHabitIdAndEntryDate(Long habitId,LocalDate date);List<HabitEntry> findAllByHabitIdAndEntryDateBetweenOrderByEntryDate(Long habitId,LocalDate start,LocalDate end);List<HabitEntry> findAllByHabitIdAndEntryDateBetweenAndCompletedTrueOrderByEntryDate(Long habitId,LocalDate start,LocalDate end);}
