package com.queueease.service;

import com.queueease.service.NoShowPolicy.Decision;
import com.queueease.service.OrgCalendar.ClosedReason;
import com.queueease.service.QueueSimulator.Band;
import com.queueease.service.QueueSimulator.Candidate;
import com.queueease.service.QueueSimulator.Planned;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueueRulesTest {

    private static final Instant NOW = Instant.parse("2026-10-28T09:00:00Z");

    @Test
    void formatsDisplayCodes() {
        assertEquals("A-023", TokenCodes.format("A", 23));
        assertEquals("B-1000", TokenCodes.format("B", 1000));
    }

    @Test
    void normalizesPhones() {
        assertEquals("9810000001", Phones.normalize(" 981-000-0001 "));
        assertEquals("+919810000001", Phones.normalize("+91 98100 00001"));
    }

    @Test
    void waitUsesRollingAverageThenFallsBack() {
        assertEquals(300, WaitTimeEstimator.averageSeconds(List.of(10, 20), 300));
        List<Integer> samples = List.of(80, 120, 100, 100, 100, 100, 100, 100, 100, 100);
        assertEquals(100, WaitTimeEstimator.averageSeconds(samples, 300));
        assertEquals(600, WaitTimeEstimator.estimateWaitSeconds(4, 300, 2));
        assertEquals(0, WaitTimeEstimator.estimateWaitSeconds(0, 300, 2));
        assertEquals(600, WaitTimeEstimator.estimateWaitSeconds(2, 300, 0));
    }

    @Test
    void priorityRatioServesOneSeniorPerThreeNormals() {
        List<Candidate> waiting = List.of(
                candidate(1, Band.NORMAL, 1),
                candidate(2, Band.NORMAL, 2),
                candidate(3, Band.NORMAL, 3),
                candidate(4, Band.NORMAL, 4),
                candidate(5, Band.PRIORITY, 5)
        );
        List<Long> order = QueueSimulator.plan(waiting, 1, 10, 3, 0, NOW)
                .stream().map(Planned::id).toList();
        assertEquals(List.of(1L, 2L, 3L, 5L, 4L), order);
    }

    @Test
    void emergencyThenDueAppointmentThenTheRest() {
        List<Candidate> waiting = List.of(
                candidate(1, Band.NORMAL, 1),
                new Candidate(2, 1, Band.APPOINTMENT, NOW.plusSeconds(2), NOW),
                new Candidate(3, 1, Band.EMERGENCY, NOW.plusSeconds(30), null)
        );
        List<Long> order = QueueSimulator.plan(waiting, 1, 10, 3, 0, NOW)
                .stream().map(Planned::id).toList();
        assertEquals(List.of(3L, 2L, 1L), order);
    }

    @Test
    void futureAppointmentWaitsUntilItsSlot() {
        Candidate future = new Candidate(7, 1, Band.APPOINTMENT, NOW, NOW.plusSeconds(500));
        List<Planned> plan = QueueSimulator.plan(List.of(future), 1, 10, 3, 0, NOW);
        assertEquals(1, plan.size());
        assertEquals(NOW.plusSeconds(500), plan.get(0).expectedStart());
    }

    @Test
    void noShowAfterConfiguredRecalls() {
        Instant called = NOW;
        assertEquals(Decision.WAIT, NoShowPolicy.decide(0, 3, called, called.plusSeconds(59), 60));
        assertEquals(Decision.RECALL, NoShowPolicy.decide(0, 3, called, called.plusSeconds(60), 60));
        assertEquals(Decision.RECALL, NoShowPolicy.decide(2, 3, called, called.plusSeconds(60), 60));
        assertEquals(Decision.NO_SHOW, NoShowPolicy.decide(3, 3, called, called.plusSeconds(60), 60));
        assertEquals(Decision.NO_SHOW, NoShowPolicy.manualRecall(3, 3));
        assertEquals(Decision.RECALL, NoShowPolicy.manualRecall(2, 3));
    }

    @Test
    void businessDateRollsAtResetTime() {
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        LocalDate evening = OrgCalendar.businessDate(Instant.parse("2026-10-28T12:49:00Z"), zone, LocalTime.MIDNIGHT);
        assertEquals(LocalDate.of(2026, 10, 28), evening);
        LocalDate beforeReset = OrgCalendar.businessDate(
                Instant.parse("2026-10-27T23:45:00Z"),
                zone,
                LocalTime.of(6, 0)
        );
        assertEquals(LocalDate.of(2026, 10, 27), beforeReset);
        LocalDate afterReset = OrgCalendar.businessDate(
                Instant.parse("2026-10-28T01:00:00Z"),
                zone,
                LocalTime.of(6, 0)
        );
        assertEquals(LocalDate.of(2026, 10, 28), afterReset);
    }

    @Test
    void openingHoursRespectWorkingDaysAndOvernightWindows() {
        assertEquals(ClosedReason.NONE, OrgCalendar.check(
                true, LocalTime.of(8, 0), LocalTime.of(20, 0), "MON,TUE,WED,THU,FRI,SAT",
                LocalTime.of(10, 0), DayOfWeek.WEDNESDAY));
        assertEquals(ClosedReason.OUTSIDE_WORKING_HOURS, OrgCalendar.check(
                true, LocalTime.of(8, 0), LocalTime.of(20, 0), "MON,TUE,WED,THU,FRI,SAT",
                LocalTime.of(21, 0), DayOfWeek.WEDNESDAY));
        assertEquals(ClosedReason.OUTSIDE_WORKING_HOURS, OrgCalendar.check(
                true, LocalTime.of(8, 0), LocalTime.of(20, 0), "MON,TUE,WED,THU,FRI,SAT",
                LocalTime.of(10, 0), DayOfWeek.SUNDAY));
        assertEquals(ClosedReason.QUEUE_CLOSED, OrgCalendar.check(
                false, LocalTime.of(8, 0), LocalTime.of(20, 0), "MON,TUE,WED,THU,FRI,SAT",
                LocalTime.of(10, 0), DayOfWeek.WEDNESDAY));
        assertEquals(ClosedReason.NONE, OrgCalendar.check(
                true, LocalTime.of(22, 0), LocalTime.of(6, 0), "MON,TUE,WED,THU,FRI",
                LocalTime.of(23, 30), DayOfWeek.MONDAY));
        assertEquals(ClosedReason.OUTSIDE_WORKING_HOURS, OrgCalendar.check(
                true, LocalTime.of(22, 0), LocalTime.of(6, 0), "MON,TUE,WED,THU,FRI",
                LocalTime.of(12, 0), DayOfWeek.MONDAY));
        assertTrue(ClosedReason.NONE != ClosedReason.QUEUE_CLOSED);
    }

    private static Candidate candidate(long id, Band band, int offsetSeconds) {
        return new Candidate(id, 1, band, NOW.plusSeconds(offsetSeconds), null);
    }
}
