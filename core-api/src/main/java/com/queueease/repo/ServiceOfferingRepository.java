package com.queueease.repo;

import com.queueease.domain.ServiceOffering;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ServiceOfferingRepository extends JpaRepository<ServiceOffering, Long> {
    List<ServiceOffering> findByOrganizationIdOrderByNameAsc(Long orgId);

    List<ServiceOffering> findByOrganizationIdAndActiveTrueOrderByNameAsc(Long orgId);

    @Query("select s from ServiceOffering s join fetch s.organization where s.id = :id")
    Optional<ServiceOffering> findWithOrg(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ServiceOffering s where s.id = :id")
    Optional<ServiceOffering> lockById(@Param("id") Long id);
}
