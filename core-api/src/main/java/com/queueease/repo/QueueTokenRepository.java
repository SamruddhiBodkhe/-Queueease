package com.queueease.repo;

import com.queueease.domain.QueueToken;
import com.queueease.domain.TokenStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QueueTokenRepository extends JpaRepository<QueueToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from QueueToken t where t.id = :id")
    Optional<QueueToken> lockById(@Param("id") Long id);

    @Query("""
            select t from QueueToken t
            join fetch t.service s
            join fetch t.organization
            where s.id = :serviceId and t.serviceDate = :serviceDate and t.status = :status
            """)
    List<QueueToken> findByServiceAndDateAndStatus(
            @Param("serviceId") Long serviceId,
            @Param("serviceDate") LocalDate serviceDate,
            @Param("status") TokenStatus status);

    @Query("""
            select coalesce(max(t.tokenNumber), 0) from QueueToken t
            where t.organization.id = :orgId and t.service.id = :serviceId and t.serviceDate = :serviceDate
            """)
    int maxNumber(
            @Param("orgId") Long orgId,
            @Param("serviceId") Long serviceId,
            @Param("serviceDate") LocalDate serviceDate);

    @Query("""
            select count(t) from QueueToken t
            where t.customerPhone = :phone and t.service.id = :serviceId and t.serviceDate = :serviceDate
              and t.status in :statuses
            """)
    long countActive(
            @Param("phone") String phone,
            @Param("serviceId") Long serviceId,
            @Param("serviceDate") LocalDate serviceDate,
            @Param("statuses") Collection<TokenStatus> statuses);

    @Query("""
            select count(t) from QueueToken t
            where t.service.id = :serviceId and t.serviceDate = :serviceDate and t.status in :statuses
            """)
    long countInQueue(
            @Param("serviceId") Long serviceId,
            @Param("serviceDate") LocalDate serviceDate,
            @Param("statuses") Collection<TokenStatus> statuses);

    List<QueueToken> findByCounterIdAndStatusIn(Long counterId, Collection<TokenStatus> statuses);

    List<QueueToken> findByOrganizationIdAndServiceDateAndStatus(Long orgId, LocalDate serviceDate, TokenStatus status);

    @Query("""
            select t from QueueToken t
            where t.status = com.queueease.domain.TokenStatus.CALLED and t.startedAt is null
            """)
    List<QueueToken> findCalledNotStarted();

    @Query("""
            select t from QueueToken t
            where t.status = com.queueease.domain.TokenStatus.WAITING and t.steppedOutAt is not null
            """)
    List<QueueToken> findSteppedOut();

    @Query("""
            select t from QueueToken t
            where t.service.id = :serviceId and t.status = com.queueease.domain.TokenStatus.COMPLETED
              and t.startedAt is not null and t.completedAt is not null
            order by t.completedAt desc
            """)
    List<QueueToken> recentCompleted(@Param("serviceId") Long serviceId, Pageable pageable);

    @Query("""
            select t from QueueToken t
            where t.organization.id = :orgId and t.serviceDate = :serviceDate
              and t.status in :statuses
            """)
    List<QueueToken> findOpenOnDate(
            @Param("orgId") Long orgId,
            @Param("serviceDate") LocalDate serviceDate,
            @Param("statuses") Collection<TokenStatus> statuses);

    @Query(value = """
            SELECT t.status, COUNT(*)
            FROM tokens t
            WHERE t.org_id = :orgId AND t.service_date BETWEEN :fromDate AND :toDate
            GROUP BY t.status
            """, nativeQuery = true)
    List<Object[]> countsByStatus(
            @Param("orgId") Long orgId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query(value = """
            SELECT AVG(TIMESTAMPDIFF(SECOND, created_at, called_at))
            FROM tokens
            WHERE org_id = :orgId AND service_date BETWEEN :fromDate AND :toDate AND called_at IS NOT NULL
            """, nativeQuery = true)
    Double averageWait(
            @Param("orgId") Long orgId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query(value = """
            SELECT AVG(TIMESTAMPDIFF(SECOND, started_at, completed_at))
            FROM tokens
            WHERE org_id = :orgId AND service_date BETWEEN :fromDate AND :toDate
              AND status = 'COMPLETED' AND started_at IS NOT NULL AND completed_at IS NOT NULL
            """, nativeQuery = true)
    Double averageService(
            @Param("orgId") Long orgId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query(value = """
            SELECT s.id, s.name,
                   SUM(t.status = 'COMPLETED'),
                   SUM(t.status = 'NO_SHOW'),
                   SUM(t.status = 'CANCELLED'),
                   AVG(TIMESTAMPDIFF(SECOND, t.created_at, t.called_at)),
                   AVG(CASE WHEN t.status = 'COMPLETED' THEN TIMESTAMPDIFF(SECOND, t.started_at, t.completed_at) END),
                   COUNT(*)
            FROM tokens t
            JOIN services s ON s.id = t.service_id
            WHERE t.org_id = :orgId AND t.service_date BETWEEN :fromDate AND :toDate
            GROUP BY s.id, s.name
            ORDER BY s.name
            """, nativeQuery = true)
    List<Object[]> byService(
            @Param("orgId") Long orgId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query(value = """
            SELECT c.id, c.name,
                   SUM(t.status = 'COMPLETED'),
                   SUM(t.status = 'NO_SHOW'),
                   AVG(TIMESTAMPDIFF(SECOND, t.created_at, t.called_at)),
                   AVG(CASE WHEN t.status = 'COMPLETED' THEN TIMESTAMPDIFF(SECOND, t.started_at, t.completed_at) END),
                   COUNT(*)
            FROM tokens t
            JOIN counters c ON c.id = t.counter_id
            WHERE t.org_id = :orgId AND t.service_date BETWEEN :fromDate AND :toDate
            GROUP BY c.id, c.name
            ORDER BY c.name
            """, nativeQuery = true)
    List<Object[]> byCounter(
            @Param("orgId") Long orgId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query(value = """
            SELECT HOUR(created_at), COUNT(*)
            FROM tokens
            WHERE org_id = :orgId AND created_at >= :fromTs AND created_at < :toTs
            GROUP BY HOUR(created_at)
            """, nativeQuery = true)
    List<Object[]> peakHours(
            @Param("orgId") Long orgId,
            @Param("fromTs") Instant fromTs,
            @Param("toTs") Instant toTs);

    long countByServiceId(Long serviceId);

    long countByCounterId(Long counterId);

    @Query("""
            select t from QueueToken t
            join fetch t.service s
            join fetch s.organization
            join fetch t.organization
            left join fetch t.counter
            left join fetch t.customer
            where t.id = :id
            """)
    Optional<QueueToken> findDetailed(@Param("id") Long id);

    @Query("""
            select t from QueueToken t
            where t.organization.id = :orgId and t.serviceDate < :serviceDate and t.status in :statuses
            """)
    List<QueueToken> findBeforeDate(
            @Param("orgId") Long orgId,
            @Param("serviceDate") LocalDate serviceDate,
            @Param("statuses") Collection<TokenStatus> statuses);

    @Query("""
            select t from QueueToken t
            join fetch t.service
            left join fetch t.counter
            where t.counter.id = :counterId and t.status in :statuses
            """)
    List<QueueToken> findActiveAtCounter(
            @Param("counterId") Long counterId,
            @Param("statuses") Collection<TokenStatus> statuses);
}
