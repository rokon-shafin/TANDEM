package com.tandem.repository;

import com.tandem.model.AccountabilityEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AccountabilityEventRepository extends JpaRepository<AccountabilityEvent, Long> {
    List<AccountabilityEvent> findAllByBlockIdOrderByOccurredAtAsc(Long blockId);
}
