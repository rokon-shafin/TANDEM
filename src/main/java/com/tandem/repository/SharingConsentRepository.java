package com.tandem.repository;

import com.tandem.model.SharingConsent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SharingConsentRepository extends JpaRepository<SharingConsent, Long> {
}
