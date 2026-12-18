package com.sprocky.longwayhome.core;

import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Pure-JDK offline civic seasonal calendar with strict zero-mural discipline
 * and automatic {@code validUntil} silent expiry so dated movable events never
 * linger stale past their expiry year.
 */
public final class CityCalendar {
    public static final class CivicEvent {
        private final String id;
        private final String title;
        private final String city;
        private final int startMonth;
        private final int startDay;
        private final int endMonth;
        private final int endDay;
        private final LocalDate validUntil;
        private final String accentHex;

        public CivicEvent(
                String id,
                String title,
                String city,
                int startMonth,
                int startDay,
                int endMonth,
                int endDay,
                LocalDate validUntil,
                String accentHex
        ) {
            this.id = id;
            this.title = title;
            this.city = city;
            this.startMonth = clampMonth(startMonth);
            this.startDay = clampDay(startDay);
            this.endMonth = clampMonth(endMonth);
            this.endDay = clampDay(endDay);
            this.validUntil = validUntil;
            this.accentHex = accentHex == null ? "#FFFFFF" : accentHex;
        }

        public String id() {
            return this.id;
        }

        public String title() {
            return this.title;
        }

        public String city() {
            return this.city;
        }

        public LocalDate validUntil() {
            return this.validUntil;
        }

        public String accentHex() {
            return this.accentHex;
        }

        public boolean isLapsed(LocalDate date) {
            return this.validUntil != null && date != null && date.isAfter(this.validUntil);
        }

        public boolean isActiveOn(LocalDate date) {
            if (date == null || isLapsed(date)) {
                return false;
            }
            if (this.startMonth == 2 && this.startDay == 29 && this.endMonth == 2 && this.endDay == 29
                    && !Year.isLeap(date.getYear())) {
                return false;
            }
            int curMd = date.getMonthValue() * 100 + date.getDayOfMonth();
            int startMd = this.startMonth * 100 + this.startDay;
            int endMd = this.endMonth * 100 + this.endDay;
            if (startMd <= endMd) {
                return curMd >= startMd && curMd <= endMd;
            }
            // Cross-year window (e.g., Dec 15 .. Jan 5)
            return curMd >= startMd || curMd <= endMd;
        }
    }

    private final String city;
    private final boolean muralsAllowed;
    private final List<CivicEvent> events;

    private CityCalendar(String city, boolean muralsAllowed, List<CivicEvent> events) {
        this.city = city;
        this.muralsAllowed = muralsAllowed;
        this.events = Collections.unmodifiableList(events);
    }

    public static CityCalendar parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("calendar.json must not be empty");
        }
        Map<String, Object> root = CorridorJson.parseObject(json);
        String city = CorridorJson.requiredNonEmptyString(root, "city");
        boolean murals = CorridorJson.optionalBoolean(root, "muralsAllowed", false);
        if (murals) {
            throw new IllegalArgumentException("Wall murals are disallowed by Living Year v1.0 policy");
        }
        List<Map<String, Object>> items = CorridorJson.requiredObjectArray(root, "events");
        ArrayList<CivicEvent> parsed = new ArrayList<>(items.size());
        for (Map<String, Object> item : items) {
            String id = CorridorJson.requiredNonEmptyString(item, "id");
            String title = CorridorJson.requiredNonEmptyString(item, "title");
            int month = CorridorJson.requiredInt(item, "month");
            int startDay = CorridorJson.requiredInt(item, "startDay");
            int endMonth = CorridorJson.optionalInt(item, "endMonth", month);
            int endDay = CorridorJson.optionalInt(item, "endDay", startDay);
            String validRaw = CorridorJson.optionalString(item, "validUntil", "");
            LocalDate validUntil = (validRaw == null || validRaw.trim().isEmpty())
                    ? null
                    : LocalDate.parse(validRaw.trim());
            String accentHex = CorridorJson.optionalString(item, "accentHex", "#FFFFFF");
            parsed.add(new CivicEvent(id, title, city, month, startDay, endMonth, endDay, validUntil, accentHex));
        }
        return new CityCalendar(city, false, parsed);
    }

    public String city() {
        return this.city;
    }

    public boolean muralsAllowed() {
        return this.muralsAllowed;
    }

    public List<CivicEvent> events() {
        return this.events;
    }

    public List<CivicEvent> activeEvents(LocalDate date) {
        if (date == null) {
            return Collections.emptyList();
        }
        ArrayList<CivicEvent> out = new ArrayList<>();
        for (CivicEvent event : this.events) {
            if (event.isActiveOn(date)) {
                out.add(event);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public List<CivicEvent> activeEvents(int year, int month, int dayOfMonth) {
        return activeEvents(LocalDate.of(year, clampMonth(month), clampDay(dayOfMonth)));
    }

    private static int clampMonth(int m) {
        return Math.max(1, Math.min(12, m));
    }

    private static int clampDay(int d) {
        return Math.max(1, Math.min(31, d));
    }
}
