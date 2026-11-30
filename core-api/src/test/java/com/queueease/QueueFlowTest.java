package com.queueease;

import com.queueease.domain.Organization;
import com.queueease.domain.ServiceOffering;
import com.queueease.domain.Role;
import com.queueease.dto.Requests;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.ServiceOfferingRepository;
import com.queueease.security.UserPrincipal;
import com.queueease.service.AuthService;
import com.queueease.service.TokenFlowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.scheduling.enabled=false",
        "app.rate-limit.requests-per-minute=100000",
        "spring.datasource.hikari.maximum-pool-size=20"
})
class QueueFlowTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
            .withUrlParam("tinyInt1isBit", "false");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    private TokenFlowService tokenFlow;

    @Autowired
    private AuthService authService;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private ServiceOfferingRepository services;

    @BeforeEach
    void openAllDay() {
        Organization org = organizations.findById(1L).orElseThrow();
        org.setTimezone("UTC");
        org.setOpenTime(LocalTime.MIDNIGHT);
        org.setCloseTime(LocalTime.of(23, 59, 59));
        org.setWorkingDays("MON,TUE,WED,THU,FRI,SAT,SUN");
        org.setQueueOpen(true);
        organizations.save(org);
        ServiceOffering service = services.findById(1L).orElseThrow();
        service.setMaxQueueSize(5000);
        services.save(service);
    }

    @Test
    void seededAdminCanLogIn() {
        var auth = authService.login(new Requests.Login("admin@greenview.example", "Admin@12345"));
        assertEquals("ADMIN", auth.profile().role());
        assertNotNull(auth.accessToken());
        assertNotNull(auth.refreshToken());
    }

    @Test
    void twoHundredSimultaneousTokensAreUnique() throws Exception {
        UserPrincipal staff = new UserPrincipal(
                2L, 1L, "staff1@greenview.example", "9810000002", "Rahul Deshmukh", Role.STAFF);
        int count = 200;
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                int n = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(60, TimeUnit.SECONDS));
                    var created = tokenFlow.create(new Requests.CreateToken(
                            1L,
                            1L,
                            "Guest " + n,
                            "98000" + String.format("%05d", n),
                            null,
                            "NORMAL",
                            "NORMAL",
                            "SMS"
                    ), staff);
                    return created.tokenNumber();
                }));
            }
            assertTrue(ready.await(60, TimeUnit.SECONDS));
            start.countDown();
            List<Integer> numbers = new ArrayList<>();
            for (Future<Integer> future : futures) {
                numbers.add(future.get(180, TimeUnit.SECONDS));
            }
            assertEquals(count, numbers.size());
            assertEquals(count, new HashSet<>(numbers).size(), "token numbers must be unique");
            assertFalse(numbers.contains(0));
        } finally {
            pool.shutdownNow();
        }
    }
}
