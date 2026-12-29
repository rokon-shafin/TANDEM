package com.tandem.repository;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AccountabilityBlockRepository extends JpaRepository<AccountabilityBlock, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "owner")
    List<AccountabilityBlock> findAllByStateIn(List<AccountabilityBlock.State> states);
    Optional<AccountabilityBlock> findBySourceActivityIdAndBlockDate(Long sourceActivityId, LocalDate date);
    List<AccountabilityBlock> findAllBySourceActivityId(Long sourceActivityId);
    Optional<AccountabilityBlock> findByBlockKey(String blockKey);
    List<AccountabilityBlock> findAllByOwnerIdAndBlockDateBetweenOrderByBlockDateAscStartTimeAsc(
            Long ownerId, LocalDate from, LocalDate to);
}
