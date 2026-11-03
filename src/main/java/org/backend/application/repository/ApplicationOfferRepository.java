package org.backend.application.repository;

import org.backend.application.entity.ApplicationOffer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApplicationOfferRepository extends JpaRepository<ApplicationOffer, Long> {

    Optional<ApplicationOffer> findByApplication_Id(Long applicationId);
}
