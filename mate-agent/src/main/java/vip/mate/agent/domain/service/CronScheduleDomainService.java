package vip.mate.agent.domain.service;

import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;
import java.util.BitSet;

/**
 * Pure Java 5-field standard Cron validator & next-fire-time calculator
 * ({@code min hour day-of-month month day-of-week}).
 */
public class CronScheduleDomainService {

    private static final int MAX_SEARCH_MINUTES = 366 * 24 * 60;

    public void validateCron(String cron) {
        parse(cron);
    }

    public LocalDateTime nextFireTime(String cron, LocalDateTime from) {
        ParsedCron parsed = parse(cron);
        LocalDateTime candidate = (from == null ? LocalDateTime.now() : from)
                .withSecond(0).withNano(0).plusMinutes(1);
        for (int i = 0; i < MAX_SEARCH_MINUTES; i++) {
            int month = candidate.getMonthValue();
            if (!parsed.months.get(month)) {
                candidate = candidate.plusMonths(1).withDayOfMonth(1).withHour(0).withMinute(0);
                continue;
            }
            int dom = candidate.getDayOfMonth();
            int dow = candidate.getDayOfWeek().getValue() % 7; // Sunday=0 .. Saturday=6
            if (!parsed.daysOfMonth.get(dom) || !parsed.daysOfWeek.get(dow)) {
                candidate = candidate.plusDays(1).withHour(0).withMinute(0);
                continue;
            }
            int hour = candidate.getHour();
            if (!parsed.hours.get(hour)) {
                candidate = candidate.plusHours(1).withMinute(0);
                continue;
            }
            int minute = candidate.getMinute();
            if (parsed.minutes.get(minute)) {
                return candidate;
            }
            candidate = candidate.plusMinutes(1);
        }
        throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                "Cron expression has no fire time within 1 year: " + cron);
    }

    private ParsedCron parse(String cron) {
        if (cron == null || cron.isBlank()) {
            throw invalid("Cron expression must not be blank");
        }
        String[] parts = cron.trim().split("\\s+");
        if (parts.length != 5) {
            throw invalid("Cron expression must have exactly 5 fields: " + cron);
        }
        return new ParsedCron(
                parseField(parts[0], 0, 59, false),
                parseField(parts[1], 0, 23, false),
                parseField(parts[2], 1, 31, false),
                parseField(parts[3], 1, 12, false),
                parseField(parts[4], 0, 7, true)
        );
    }

    private static BitSet parseField(String expr, int min, int max, boolean normalizeSunday) {
        BitSet set = new BitSet(max + 1);
        for (String part : expr.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) throw invalid("Empty cron segment in: " + expr);
            int step = 1;
            int slash = trimmed.indexOf('/');
            if (slash >= 0) {
                step = parseInt(trimmed.substring(slash + 1), "step");
                if (step <= 0) throw invalid("Cron step must be positive: " + expr);
                trimmed = trimmed.substring(0, slash);
            }
            int start;
            int end;
            if ("*".equals(trimmed)) {
                start = min;
                end = max;
            } else if (trimmed.contains("-")) {
                String[] range = trimmed.split("-", 2);
                start = parseInt(range[0], "range start");
                end = parseInt(range[1], "range end");
            } else {
                start = parseInt(trimmed, "value");
                end = (slash >= 0) ? max : start;
            }
            if (start < min || end > max || start > end) {
                throw invalid("Cron field out of range [" + min + ".." + max + "]: " + expr);
            }
            for (int v = start; v <= end; v += step) {
                if (normalizeSunday && v == 7) {
                    set.set(0);
                } else {
                    set.set(v);
                }
            }
        }
        if (set.isEmpty()) {
            throw invalid("Cron field matched no values: " + expr);
        }
        return set;
    }

    private static int parseInt(String s, String label) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            throw invalid("Invalid cron " + label + ": " + s);
        }
    }

    private static BizException invalid(String msg) {
        return new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), msg);
    }

    private record ParsedCron(BitSet minutes, BitSet hours, BitSet daysOfMonth,
                              BitSet months, BitSet daysOfWeek) {}
}
