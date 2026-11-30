package com.queueease.repo;

import com.queueease.domain.Counter;
import com.queueease.domain.CounterStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CounterRepository extends JpaRepository<Counter, Long> {
    List<Counter> findByOrganizationIdOrderByNameAsc(Long orgId);

    List<Counter> findByStaffUserId(Long staffUserId);

    @Query("""
            select distinct c from Counter c
            left join fetch c.services
            left join fetch c.staffUser
            join fetch c.organization
            where c.organization.id = :orgId
            """)
    List<Counter> findDetailedByOrg(@Param("orgId") Long orgId);

    @Query("""
            select count(distinct c.id) from Counter c join c.services s
            where s.id = :serviceId and c.status = :status
            """)
    long countByServiceAndStatus(@Param("serviceId") Long serviceId, @Param("status") CounterStatus status);

    @Query("""
            select distinct c from Counter c join c.services s
            where s.id = :serviceId and c.organization.id = :orgId
            """)
    List<Counter> findServingService(@Param("orgId") Long orgId, @Param("serviceId") Long serviceId);
}
