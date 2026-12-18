package verification;

import com.sprocky.longwayhome.core.CityCalendar;
import com.sprocky.longwayhome.core.FlagSet;
import com.sprocky.longwayhome.core.StreetPhenology;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;

/**
 * M6 / G15 / PR #29 verification suite covering {@link CityCalendar},
 * {@link StreetPhenology}, {@code validUntil} silent lapse, leap-day/DST
 * fixtures, and zero-mural enforcement.
 */
public final class LivingYearVerification {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Path resolveFile(String relative) {
        Path direct = Paths.get(relative);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path parent = Paths.get("..", relative);
        if (Files.isRegularFile(parent)) {
            return parent;
        }
        throw new AssertionError("Missing repo file: " + direct.toAbsolutePath());
    }

    public static void main(String[] args) throws IOException {
        verifyCalendarsAndValidUntilLapse();
        verifyLeapAndDstFixtures();
        verifyFiftyTwoWeekPhenology();
        verifyMuralsRejectedAndFlagOff();
        System.out.println("LivingYearVerification: ALL PASSED");
    }

    private static void verifyCalendarsAndValidUntilLapse() throws IOException {
        CityCalendar lagos = CityCalendar.parse(
                Files.readString(resolveFile("assets/proprietary/lagos/calendar.json"), StandardCharsets.UTF_8));
        CityCalendar nyc = CityCalendar.parse(
                Files.readString(resolveFile("assets/proprietary/nyc/calendar.json"), StandardCharsets.UTF_8));
        require(!lagos.muralsAllowed() && !nyc.muralsAllowed(), "Murals must remain forbidden in Living Year calendars");

        // Before validUntil -> regatta active on Apr 12 2027; after validUntil -> silently lapses on Apr 12 2028
        List<CityCalendar.CivicEvent> active2027 = lagos.activeEvents(LocalDate.of(2027, 4, 12));
        require(containsId(active2027, "lagos_civic_regatta"), "Lagos regatta must be active before validUntil");
        List<CityCalendar.CivicEvent> lapsed2028 = lagos.activeEvents(LocalDate.of(2028, 4, 12));
        require(!containsId(lapsed2028, "lagos_civic_regatta"),
                "Movable Lagos event must silently lapse after validUntil");

        // Cross-year NYC winter lights active Dec 24 and Jan 3, absent Jan 10
        require(containsId(nyc.activeEvents(LocalDate.of(2027, 12, 24)), "winter_avenue_lights"),
                "Winter lights active Dec 24");
        require(containsId(nyc.activeEvents(LocalDate.of(2028, 1, 3)), "winter_avenue_lights"),
                "Winter lights active Jan 3 across year boundary");
        require(!containsId(nyc.activeEvents(LocalDate.of(2028, 1, 10)), "winter_avenue_lights"),
                "Winter lights inactive after end date");
        System.out.println("PASS CityCalendar parsing, cross-year spans & validUntil silent lapse");
    }

    private static void verifyLeapAndDstFixtures() throws IOException {
        CityCalendar lagos = CityCalendar.parse(
                Files.readString(resolveFile("assets/proprietary/lagos/calendar.json"), StandardCharsets.UTF_8));
        CityCalendar nyc = CityCalendar.parse(
                Files.readString(resolveFile("assets/proprietary/nyc/calendar.json"), StandardCharsets.UTF_8));

        // Leap day fixture: 2028-02-29 matches leap events without throwing.
        LocalDate leapDay = LocalDate.of(2028, 2, 29);
        require(containsId(lagos.activeEvents(leapDay), "lagos_leap_festival"), "Lagos leap event active on Feb 29");
        require(containsId(nyc.activeEvents(leapDay), "nyc_leap_parade"), "NYC leap event active on Feb 29");

        // DST transition fixtures (US spring forward 2026-03-08 & fall back 2026-11-01): deterministic 1..52 week
        int springWeek = StreetPhenology.weekForDate(LocalDate.of(2026, 3, 8));
        int fallWeek = StreetPhenology.weekForDate(LocalDate.of(2026, 11, 1));
        require(springWeek >= 1 && springWeek <= 52 && fallWeek >= 1 && fallWeek <= 52,
                "DST boundary week mapping must stay strictly in 1..52");
        require(StreetPhenology.forDate("nyc", LocalDate.of(2026, 11, 1)).leafDropFactor() > 0.3F,
                "NYC early November DST transition shows autumn leaf drop cleanly");
        System.out.println("PASS Leap-day (2028-02-29) & DST boundary Living Year fixtures");
    }

    private static void verifyFiftyTwoWeekPhenology() {
        for (int w = 1; w <= StreetPhenology.WEEKS_PER_YEAR; w++) {
            StreetPhenology.FloraState lagos = StreetPhenology.forWeek("lagos", w);
            StreetPhenology.FloraState nyc = StreetPhenology.forWeek("nyc", w);
            require(lagos.isFinite() && nyc.isFinite(), "Phenology week " + w + " must remain finite");
            require(lagos.weekOfYear() == w && nyc.weekOfYear() == w, "Week clamping mismatch");
        }
        require(StreetPhenology.forWeek("nyc", 16).blossomFactor() >= 0.5F,
                "NYC week 16 cherry blossom peak missing");
        System.out.println("PASS 52-week StreetPhenology Lagos & NYC coverage");
    }

    private static void verifyMuralsRejectedAndFlagOff() {
        boolean rejected = false;
        try {
            CityCalendar.parse("{\"schema\":1,\"city\":\"lagos\",\"muralsAllowed\":true,\"events\":[]}");
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        require(rejected, "CityCalendar.parse must reject muralsAllowed=true");
        require(!FlagSet.defaults().isEnabled(FlagSet.CITY_LIVING_YEAR),
                "CITY_LIVING_YEAR flag must default false");
        System.out.println("PASS Zero-mural policy rejection & CITY_LIVING_YEAR default isolation");
    }

    private static boolean containsId(List<CityCalendar.CivicEvent> events, String id) {
        for (CityCalendar.CivicEvent event : events) {
            if (id.equals(event.id())) {
                return true;
            }
        }
        return false;
    }
}
