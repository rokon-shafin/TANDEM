package com.tandem.repository;

import com.tandem.model.MobileDeviceToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MobileDeviceTokenRepository extends JpaRepository<MobileDeviceToken, Long> {
    Optional<MobileDeviceToken> findByToken(String token);
    List<MobileDeviceToken> findAllByUserIdAndRevokedAtIsNull(Long userId);
}
