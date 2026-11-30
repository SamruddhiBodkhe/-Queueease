package com.queueease.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.queueease.domain.Organization;
import com.queueease.dto.Views;
import com.queueease.repo.OrganizationRepository;
import com.queueease.repo.QueueTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ReportService {

    private final OrganizationRepository organizations;
    private final QueueTokenRepository tokens;

    public ReportService(OrganizationRepository organizations, QueueTokenRepository tokens) {
        this.organizations = organizations;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public Views.Summary summary(long orgId, LocalDate from, LocalDate to) {
        Range range = range(orgId, from, to);
        Map<String, Long> counts = counts(orgId, range);
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long completed = counts.getOrDefault("COMPLETED", 0L);
        long noShow = counts.getOrDefault("NO_SHOW", 0L);
        long cancelled = counts.getOrDefault("CANCELLED", 0L);
        long waiting = counts.getOrDefault("WAITING", 0L);
        return new Views.Summary(
                range.start(),
                range.end(),
                total,
                completed,
                noShow,
                cancelled,
                waiting,
                rate(noShow, total),
                rate(cancelled, total),
                tokens.averageWait(orgId, range.start(), range.end()),
                tokens.averageService(orgId, range.start(), range.end())
        );
    }

    @Transactional(readOnly = true)
    public List<Views.ServiceReport> byService(long orgId, LocalDate from, LocalDate to) {
        Range range = range(orgId, from, to);
        List<Views.ServiceReport> rows = new ArrayList<>();
        for (Object[] row : tokens.byService(orgId, range.start(), range.end())) {
            rows.add(new Views.ServiceReport(
                    longVal(row[0]),
                    String.valueOf(row[1]),
                    longVal(row[2]),
                    longVal(row[3]),
                    longVal(row[4]),
                    doubleVal(row[5]),
                    doubleVal(row[6]),
                    longVal(row[7])
            ));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<Views.CounterReport> byCounter(long orgId, LocalDate from, LocalDate to) {
        Range range = range(orgId, from, to);
        List<Views.CounterReport> rows = new ArrayList<>();
        for (Object[] row : tokens.byCounter(orgId, range.start(), range.end())) {
            rows.add(new Views.CounterReport(
                    longVal(row[0]),
                    String.valueOf(row[1]),
                    longVal(row[2]),
                    longVal(row[3]),
                    doubleVal(row[4]),
                    doubleVal(row[5]),
                    longVal(row[6])
            ));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<Views.PeakHour> peakHours(long orgId, LocalDate from, LocalDate to) {
        Range range = range(orgId, from, to);
        Instant fromTs = range.start().atStartOfDay(range.zone()).toInstant();
        Instant toTs = range.end().plusDays(1).atStartOfDay(range.zone()).toInstant();
        ZoneOffset offset = range.zone().getRules().getOffset(Instant.now());
        int shiftMinutes = offset.getTotalSeconds() / 60;
        Map<Integer, Long> hours = new TreeMap<>();
        for (int hour = 0; hour < 24; hour++) {
            hours.put(hour, 0L);
        }
        for (Object[] row : tokens.peakHours(orgId, fromTs, toTs)) {
            int utcHour = (int) longVal(row[0]);
            int localHour = Math.floorMod(utcHour * 60 + shiftMinutes, 24 * 60) / 60;
            hours.merge(localHour, longVal(row[1]), Long::sum);
        }
        return hours.entrySet().stream()
                .map(entry -> new Views.PeakHour(entry.getKey(), entry.getValue()))
                .toList();
    }

    @Transactional(readOnly = true)
    public byte[] export(long orgId, LocalDate from, LocalDate to, String format) {
        Views.Summary summary = summary(orgId, from, to);
        List<Views.ServiceReport> services = byService(orgId, from, to);
        List<Views.CounterReport> counters = byCounter(orgId, from, to);
        List<Views.PeakHour> peaks = peakHours(orgId, from, to);
        if ("pdf".equalsIgnoreCase(format)) {
            return pdf(summary, services, counters, peaks);
        }
        if ("csv".equalsIgnoreCase(format)) {
            return csv(summary, services, counters, peaks);
        }
        throw Errors.badRequest("VALIDATION_ERROR", "format must be csv or pdf");
    }

    private byte[] csv(
            Views.Summary summary,
            List<Views.ServiceReport> services,
            List<Views.CounterReport> counters,
            List<Views.PeakHour> peaks
    ) {
        StringBuilder out = new StringBuilder();
        out.append("section,name,total,completed,no_show,cancelled,avg_wait_seconds,avg_service_seconds\n");
        out.append("summary,all,")
                .append(summary.total()).append(',')
                .append(summary.completed()).append(',')
                .append(summary.noShow()).append(',')
                .append(summary.cancelled()).append(',')
                .append(num(summary.avgWaitSeconds())).append(',')
                .append(num(summary.avgServiceSeconds())).append('\n');
        for (Views.ServiceReport row : services) {
            out.append("service,").append(csvCell(row.serviceName())).append(',')
                    .append(row.total()).append(',')
                    .append(row.completed()).append(',')
                    .append(row.noShow()).append(',')
                    .append(row.cancelled()).append(',')
                    .append(num(row.avgWaitSeconds())).append(',')
                    .append(num(row.avgServiceSeconds())).append('\n');
        }
        for (Views.CounterReport row : counters) {
            out.append("counter,").append(csvCell(row.counterName())).append(',')
                    .append(row.total()).append(',')
                    .append(row.completed()).append(',')
                    .append(row.noShow()).append(',')
                    .append("0,")
                    .append(num(row.avgWaitSeconds())).append(',')
                    .append(num(row.avgServiceSeconds())).append('\n');
        }
        out.append("\nhour,tokens\n");
        for (Views.PeakHour peak : peaks) {
            out.append(peak.hour()).append(',').append(peak.tokens()).append('\n');
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] pdf(
            Views.Summary summary,
            List<Views.ServiceReport> services,
            List<Views.CounterReport> counters,
            List<Views.PeakHour> peaks
    ) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph("Smart Queue report"));
            document.add(new Paragraph(summary.from() + " to " + summary.to()));
            document.add(new Paragraph("Tokens: " + summary.total()
                    + "  Completed: " + summary.completed()
                    + "  No-show: " + percent(summary.noShowRate())
                    + "  Cancelled: " + percent(summary.cancellationRate())));
            document.add(new Paragraph("Average wait (seconds): " + num(summary.avgWaitSeconds())
                    + "   Average service (seconds): " + num(summary.avgServiceSeconds())));
            document.add(new Paragraph(" "));
            document.add(new Paragraph("By service"));
            PdfPTable serviceTable = new PdfPTable(6);
            for (String header : List.of("Service", "Total", "Completed", "No-show", "Cancelled", "Avg wait s")) {
                serviceTable.addCell(header);
            }
            for (Views.ServiceReport row : services) {
                serviceTable.addCell(row.serviceName());
                serviceTable.addCell(Long.toString(row.total()));
                serviceTable.addCell(Long.toString(row.completed()));
                serviceTable.addCell(Long.toString(row.noShow()));
                serviceTable.addCell(Long.toString(row.cancelled()));
                serviceTable.addCell(num(row.avgWaitSeconds()));
            }
            document.add(serviceTable);
            document.add(new Paragraph(" "));
            document.add(new Paragraph("By counter"));
            PdfPTable counterTable = new PdfPTable(4);
            for (String header : List.of("Counter", "Completed", "No-show", "Avg service s")) {
                counterTable.addCell(header);
            }
            for (Views.CounterReport row : counters) {
                counterTable.addCell(row.counterName());
                counterTable.addCell(Long.toString(row.completed()));
                counterTable.addCell(Long.toString(row.noShow()));
                counterTable.addCell(num(row.avgServiceSeconds()));
            }
            document.add(counterTable);
            document.add(new Paragraph(" "));
            document.add(new Paragraph("Peak hours (organization local time)"));
            PdfPTable peakTable = new PdfPTable(2);
            peakTable.addCell("Hour");
            peakTable.addCell("Tokens");
            for (Views.PeakHour peak : peaks) {
                if (peak.tokens() == 0) {
                    continue;
                }
                peakTable.addCell(String.format("%02d:00", peak.hour()));
                peakTable.addCell(Long.toString(peak.tokens()));
            }
            document.add(peakTable);
            document.close();
            return out.toByteArray();
        } catch (DocumentException ex) {
            throw new IllegalStateException("Could not build the PDF report", ex);
        }
    }

    private Range range(long orgId, LocalDate from, LocalDate to) {
        Organization org = organizations.findById(orgId).orElseThrow(() -> Errors.notFound("Organization not found"));
        ZoneId zone = ZoneId.of(org.getTimezone());
        LocalDate end = to == null ? LocalDate.now(zone) : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        if (start.isAfter(end)) {
            throw Errors.badRequest("VALIDATION_ERROR", "from must be on or before to");
        }
        return new Range(start, end, zone);
    }

    private Map<String, Long> counts(long orgId, Range range) {
        Map<String, Long> counts = new TreeMap<>();
        for (Object[] row : tokens.countsByStatus(orgId, range.start(), range.end())) {
            counts.put(String.valueOf(row[0]), longVal(row[1]));
        }
        return counts;
    }

    private static double rate(long part, long total) {
        if (total == 0) {
            return 0;
        }
        return Math.round(part * 1000d / total) / 10d;
    }

    private static String percent(double rate) {
        return rate + "%";
    }

    private static String num(Double value) {
        if (value == null) {
            return "";
        }
        return Long.toString(Math.round(value));
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static long longVal(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }

    private static Double doubleVal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return Double.valueOf(value.toString());
    }

    private record Range(LocalDate start, LocalDate end, ZoneId zone) {}
}
