package verification;

import com.sprocky.longwayhome.core.FlagSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Pure-JDK regression and negative-control suite for {@link FlagSet} (G18 flag subset). */
public final class FeatureFlagsVerification {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        FlagSet defaults = FlagSet.defaults();
        Set<String> keys = FlagSet.knownKeys();
        require(keys.size() == 20, "Expected 20 locked v1.0 flag keys, found " + keys.size());
        for (String key : keys) {
            require(!defaults.isEnabled(key), "Default flag must be false: " + key);
        }
        require(!defaults.isEnabled("unknown.nonexistent.flag"), "Unknown flag must fail closed");
        require(!defaults.isEnabled(null), "Null flag must fail closed");

        Map<String, Boolean> mutable = new HashMap<>();
        mutable.put(FlagSet.ROUTE_SCHEMA_V2, Boolean.TRUE);
        mutable.put("unknown.extra", Boolean.TRUE);
        FlagSet snapshot = FlagSet.fromMap(mutable);
        mutable.put(FlagSet.ROUTE_SCHEMA_V2, Boolean.FALSE);
        mutable.put(FlagSet.ATELIER_CARGO, Boolean.TRUE);

        require(snapshot.isEnabled(FlagSet.ROUTE_SCHEMA_V2), "FlagSet failed to retain enabled value");
        require(!snapshot.isEnabled(FlagSet.ATELIER_CARGO), "Caller map mutation leaked into FlagSet");
        require(!snapshot.isEnabled("unknown.extra"), "Unknown key must remain false even when supplied");

        Properties props = new Properties();
        props.setProperty(FlagSet.ROUTE_SCHEMA_V2, "true");
        FlagSet fromProps = FlagSet.fromProperties(props);
        require(fromProps.isEnabled(FlagSet.ROUTE_SCHEMA_V2), "fromProperties failed to parse true");
        require(snapshot.canonicalHash().equals(fromProps.canonicalHash()),
                "Equivalent FlagSets must yield identical canonicalHash");
        require(!defaults.canonicalHash().equals(snapshot.canonicalHash()),
                "Flipping a flag must change canonicalHash");

        // Negative controls: Phase 2 policy-gated sponsor/exhibit flags are forbidden in v1.0.
        for (String forbidden : new String[] {
            "sponsor.bundles",
            "exhibit.window",
            "sponsor.open_city_weekend"
        }) {
            boolean rejectedMap = false;
            try {
                Map<String, Boolean> bad = new HashMap<>();
                bad.put(forbidden, Boolean.FALSE);
                FlagSet.fromMap(bad);
            } catch (IllegalArgumentException expected) {
                rejectedMap = true;
            }
            require(rejectedMap, "Forbidden Phase 2 flag accepted in fromMap: " + forbidden);

            boolean rejectedProps = false;
            try {
                Properties badProps = new Properties();
                badProps.setProperty(forbidden, "false");
                FlagSet.fromProperties(badProps);
            } catch (IllegalArgumentException expected) {
                rejectedProps = true;
            }
            require(rejectedProps, "Forbidden Phase 2 flag accepted in fromProperties: " + forbidden);
        }

        FlagSet releaseV1 = FlagSet.releaseV1();
        require(!releaseV1.isEnabled(FlagSet.WEATHER_LIVE),
                "releaseV1() must keep WEATHER_LIVE strictly false (offline G03 policy)");
        for (String key : keys) {
            if (!FlagSet.WEATHER_LIVE.equals(key)) {
                require(releaseV1.isEnabled(key), "releaseV1() must enable offline Wave 1-3 flag: " + key);
            }
        }

        System.out.println("PASS FeatureFlagsVerification: 20 flags default false, releaseV1 (19 offline enabled), Phase 2 negative controls rejected, hash="
                + defaults.canonicalHash().substring(0, 12));
    }
}
