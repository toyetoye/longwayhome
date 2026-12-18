package verification;

import com.sprocky.longwayhome.core.CityWeather;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.JourneySimulation;
import com.sprocky.longwayhome.core.MapCorridor;
import com.sprocky.longwayhome.core.TrafficSimulation;
import com.sprocky.longwayhome.core.WorldProfile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Standalone verification: compile with the renderer-independent core simulation classes, then run this main. */
public final class JourneySimulationVerification {
    private static int passed = 0;
    private static final List<String> results = new ArrayList<>();

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void near(double actual, double expected, double tolerance, String message) {
        require(Math.abs(actual - expected) <= tolerance, message + ": " + actual + " vs " + expected);
    }
    private static void advance(JourneySimulation s, double seconds, double dt, boolean charging, int battery) {
        for (double t = 0; t < seconds - 1e-9; t += dt) s.advance(Math.min(dt, seconds - t), charging, battery);
    }
    private static void check(String name, Runnable test) {
        test.run(); passed++; results.add(name);
    }
    private static String routeCheckpoint(double position, double time, double speed) {
        return "{\"version\":3,\"directorVersion\":1,\"directorFrontier\":0,\"position\":" + position
                + ",\"time\":" + time + ",\"speed\":" + speed + "}";
    }

    private static String stationCatalog(JourneySimulation s, double before, double after) {
        StringBuilder result = new StringBuilder();
        for (JourneySimulation.Station station : s.stationsNear(before, after)) result.append(station.id).append(':').append(station.position).append(';');
        return result.toString();
    }
    private static Map<Long, double[]> trafficPositions(JourneySimulation s) {
        Map<Long, double[]> result = new HashMap<>();
        for (TrafficSimulation.Vehicle car : s.traffic()) result.put(car.id, new double[] {car.x, car.z, car.distance});
        return result;
    }
    private static void assertNoTrafficOverlap(JourneySimulation s) {
        List<TrafficSimulation.Vehicle> cars = s.traffic();
        for (int i = 0; i < cars.size(); i++) {
            TrafficSimulation.Vehicle a = cars.get(i);
            for (int j = i + 1; j < cars.size(); j++) {
                TrafficSimulation.Vehicle b = cars.get(j);
                double halfX = (a.crossing() ? 2.55 : 1.1) + (b.crossing() ? 2.55 : 1.1);
                double halfZ = (a.crossing() ? 1.1 : 2.55) + (b.crossing() ? 1.1 : 2.55);
                require(Math.abs(a.x - b.x) >= halfX - .01 || Math.abs(a.z - b.z) >= halfZ - .01,
                        "Traffic collision at " + s.time() + ": " + a.id + " and " + b.id);
            }
            if (s.service() == JourneySimulation.Service.DRIVING || s.service() == JourneySimulation.Service.SEEKING) {
                double halfX = (a.crossing() ? 2.55 : 1.1) + 1.1;
                double halfZ = (a.crossing() ? 1.1 : 2.55) + JourneySimulation.FRONT;
                require(Math.abs(a.x - s.lateral()) >= halfX - .01 || Math.abs(a.z - s.position()) >= halfZ - .01,
                        "Traffic overlapped hero at " + s.time() + " with " + a.id);
            }
        }
    }

    public static void main(String[] args) {
        check("Red-line safety, bounded acceleration, green restart and zoom", () -> {
            JourneySimulation s = new JourneySimulation();
            boolean waited = false, resumed = false;
            double previous = s.speed(), maxZoom = 1, minGap = Double.POSITIVE_INFINITY;
            for (int i = 0; i < 26 * 120; i++) {
                JourneySimulation.Chunk signal = s.nextSignal();
                s.advance(1.0 / 120, false, 50);
                if (signal != null && s.phase(signal) == JourneySimulation.Phase.RED && signal.stopLine() > s.position()) {
                    minGap = Math.min(minGap, signal.stopLine() - s.front());
                    require(s.front() <= signal.stopLine() + 0.00001, "Front bumper crossed a red stop line");
                }
                require(Double.isFinite(s.speed()) && s.speed() >= 0 && s.speed() <= JourneySimulation.CRUISE + 1e-8, "Invalid speed");
                require(Math.abs(s.speed() - previous) < .12, "Abrupt speed discontinuity at t=" + s.time() + ": " + previous + " -> " + s.speed());
                require(Math.abs(s.acceleration()) <= JourneySimulation.BRAKE + 1e-8, "Acceleration exceeds bound");
                if (s.waiting()) { waited = true; require(s.speed() < .1, "Waiting car still moves"); }
                if (waited && s.time() > 12 && s.speed() > 1) resumed = true;
                maxZoom = Math.max(maxZoom, s.zoom()); previous = s.speed();
            }
            require(waited && resumed, "Red stop or green restart was not observed");
            require(minGap >= .79, "Stop margin was lost");
            require(maxZoom > 1.2 && s.zoom() < 1.03, "Cinematic zoom failed to close and restore");
        });

        check("Save/restore continues identical world and motion", () -> {
            JourneySimulation original = new JourneySimulation();
            advance(original, 53.7, 1.0 / 60, false, 70);
            String saved = original.toJson();
            JourneySimulation restored = new JourneySimulation();
            require(restored.restore(saved), "Valid save rejected");
            near(restored.position(), original.position(), 1e-7, "Restored position");
            near(restored.speed(), original.speed(), 1e-7, "Restored speed");
            near(restored.time(), original.time(), 1e-7, "Restored clock");
            advance(original, 15, 1.0 / 60, false, 70);
            advance(restored, 15, 1.0 / 60, false, 70);
            near(restored.position(), original.position(), 1e-5, "Continuation diverged after restore");
            require(restored.chunkAt(restored.position()).seed == original.chunkAt(original.position()).seed, "Restored scenery changed");
            String before = restored.toJson();
            require(!restored.restore(null), "Null save accepted");
            require(!restored.restore("{}"), "Malformed save accepted");
            require(!restored.restore("{\"version\":1,\"position\":-7,\"time\":0}"), "Negative position save accepted");
            require(before.equals(restored.toJson()), "Rejected save changed active journey or traffic");
        });

        check("Frame-rate independence", () -> {
            JourneySimulation a = new JourneySimulation(), b = new JourneySimulation();
            advance(a, 90, 1.0 / 120, false, 50);
            advance(b, 90, 1.0 / 20, false, 50);
            near(a.position(), b.position(), 1e-6, "20 Hz and 120 Hz positions diverged");
            near(a.speed(), b.speed(), 1e-6, "20 Hz and 120 Hz speeds diverged");
        });

        check("Charging, full battery, saved station and unplug departure", () -> {
            JourneySimulation s = new JourneySimulation();
            advance(s, 50, 1.0 / 60, true, 62);
            require(s.service() == JourneySimulation.Service.REFUELLING, "Car did not reach station");
            near(s.speed(), 0, 0, "Parked speed");
            double parked = s.position();
            advance(s, 3, 1.0 / 60, true, 100);
            near(s.position(), parked, 0, "Full battery moved parked car");
            require(s.status().contains("Full tank"), "Full charge status missing");
            JourneySimulation restored = new JourneySimulation();
            require(restored.restore(s.toJson()), "Parked save failed");
            advance(restored, .1, 1.0 / 60, true, 100);
            require(restored.service() == JourneySimulation.Service.REFUELLING, "Restore abandoned station");
            advance(restored, 18, 1.0 / 60, false, 100);
            require(restored.service() == JourneySimulation.Service.DRIVING, "Car did not leave station");
            require(restored.position() > parked + 20 && restored.speed() > 0, "Departure did not advance");
            near(restored.lateral(), 2.6, 1e-6, "Car did not return to lane");
        });

        check("Charging waits for safe land and preserves the surrounding terrain", () -> {
            for (JourneySimulation.Terrain blocked : new JourneySimulation.Terrain[] { JourneySimulation.Terrain.BRIDGE, JourneySimulation.Terrain.TUNNEL }) {
                JourneySimulation s = new JourneySimulation();
                JourneySimulation.Chunk target = null;
                for (JourneySimulation.Chunk c : s.chunksNear(0, 30000)) if (c.terrain == blocked) { target = c; break; }
                require(target != null, "Missing terrain fixture " + blocked);
                require(s.restore(routeCheckpoint(target.start + 20, 14, 5)), "Fixture restore");
                s.advance(0, true, 55);
                require(s.service() == JourneySimulation.Service.SEEKING, "Charging did not wait on " + blocked);
                require(s.chunkAt(s.station()).terrain != blocked, "Selected station is on blocked terrain");
                for (JourneySimulation.Station station : s.stationsNear(50, 50))
                    require(station.chunkId != target.id, "Permanent station was placed on " + blocked);
                require(s.terrain() == blocked, "Charging replaced surrounding terrain");
                for (int i = 0; i < 120 * 60 && s.service() != JourneySimulation.Service.REFUELLING; i++) {
                    s.advance(1.0 / 60, true, 55);
                    if (s.service() == JourneySimulation.Service.APPROACH || s.service() == JourneySimulation.Service.REFUELLING) {
                        JourneySimulation.Terrain a = s.chunkAt(s.station()).terrain, b = s.chunkAt(s.station() + 16).terrain;
                        require((a == JourneySimulation.Terrain.TOWN || a == JourneySimulation.Terrain.COUNTRY) &&
                                (b == JourneySimulation.Terrain.TOWN || b == JourneySimulation.Terrain.COUNTRY), "Forecourt extends beyond land");
                    }
                }
                require(s.service() == JourneySimulation.Service.REFUELLING, "Queued refuel never completed after " + blocked);
            }
            JourneySimulation town = new JourneySimulation();
            town.advance(0, true, 50);
            require(town.terrain() == JourneySimulation.Terrain.TOWN, "Town vanished when charging requested");
            JourneySimulation edge = new JourneySimulation();
            List<JourneySimulation.Chunk> chunks = edge.chunksNear(0, 30000);
            for (int i = 0; i < chunks.size() - 1; i++) {
                JourneySimulation.Chunk land = chunks.get(i), next = chunks.get(i + 1);
                if ((land.terrain == JourneySimulation.Terrain.TOWN || land.terrain == JourneySimulation.Terrain.COUNTRY) &&
                        (next.terrain == JourneySimulation.Terrain.BRIDGE || next.terrain == JourneySimulation.Terrain.TUNNEL)) {
                    require(edge.restore(routeCheckpoint(land.end() - 12, 14, 5)), "Edge fixture restore");
                    edge.advance(0, true, 50);
                    require(edge.service() == JourneySimulation.Service.SEEKING, "Should drive to the next permanent station");
                    require(edge.station() > next.end(), "Station selected across terrain boundary");
                    break;
                }
            }
        });

        check("Route chunks persist and vary beyond a fixed four-scene cycle", () -> {
            JourneySimulation s = new JourneySimulation();
            Map<Integer, String> identities = new HashMap<>();
            for (int i = 0; i < 520; i++) {
                s.advance(.5, false, 50);
                for (JourneySimulation.Chunk c : s.chunksNear(400, 700)) {
                    String id = c.terrain + ":" + c.start + ":" + c.length + ":" + c.seed;
                    if (identities.containsKey(c.id)) require(identities.get(c.id).equals(id), "Chunk identity changed");
                    identities.put(c.id, id);
                }
            }
            require(identities.size() >= 10, "Too few journey chunks generated");
            boolean varied = false;
            for (int i = 4; i < identities.size(); i++) {
                if (!identities.get(i).split(":")[0].equals(identities.get(i - 4).split(":")[0])) varied = true;
            }
            require(varied, "Route repeats a fixed four-scene cycle");
        });

        check("Permanent stations do not change when charging is toggled", () -> {
            JourneySimulation s = new JourneySimulation();
            String before = stationCatalog(s, 0, 1400);
            s.advance(0, true, 50);
            require(before.equals(stationCatalog(s, 0, 1400)), "Charging created or moved scenery");
            s.advance(0, false, 50);
            require(before.equals(stationCatalog(s, 0, 1400)), "Unplugging removed station scenery");
            for (JourneySimulation.Station station : s.stationsNear(0, 1400)) {
                JourneySimulation.Chunk c = s.chunkAt(station.position);
                require(c.id == station.chunkId, "Station id mismatch");
                require(station.position - c.start > 30 && c.end() - station.position > 16, "Insufficient forecourt land");
                require(c.terrain == JourneySimulation.Terrain.TOWN || c.terrain == JourneySimulation.Terrain.COUNTRY, "Station in structure");
            }
        });

        check("Legacy refuelling checkpoints keep the saved forecourt until out of view", () -> {
            JourneySimulation s = new JourneySimulation();
            require(s.restore("{\"version\":1,\"position\":103,\"time\":30,\"speed\":0,\"station\":103,\"lateral\":15.5,\"service\":3,\"charging\":1}"), "Legacy station rejected");
            require(!s.traffic().isEmpty() && s.traffic().size() <= TrafficSimulation.MAX_VEHICLES, "Legacy save did not initialize bounded traffic");
            advance(s, 2, 1.0 / 30, true, 50);
            near(s.position(), 103, 1e-8, "Legacy car moved");
            List<JourneySimulation.Station> stations = s.stationsNear(100, 100);
            require(stations.size() == 1 && stations.get(0).legacy && stations.get(0).position == 103, "Legacy station missing or duplicated");
            JourneySimulation restored = new JourneySimulation();
            require(restored.restore(s.toJson()), "Migrated save rejected");
            require(s.toJson().equals(restored.toJson()), "Migrated checkpoint changed during roundtrip");
            require(restored.stationsNear(100, 100).get(0).legacy, "Migration lost legacy forecourt");
            advance(restored, 12, 1.0 / 30, false, 50);
            require(restored.stationsNear(200, 100).stream().anyMatch(station -> station.legacy && station.position == 103), "Forecourt vanished during departure");
        });

        check("Ten-minute traffic journey: continuous identities, offscreen arrival and safe crossings", () -> {
            JourneySimulation s = new JourneySimulation();
            Map<Long, double[]> previous = trafficPositions(s);
            int arrivals = 0, departures = 0, crossingFrames = 0;
            final double dt = 1.0 / 30;
            for (int frame = 0; frame < 600 * 30; frame++) {
                s.advance(dt, false, 50);
                Map<Long, double[]> current = trafficPositions(s);
                for (TrafficSimulation.Vehicle car : s.traffic()) {
                    double[] old = previous.get(car.id);
                    if (old == null) {
                        arrivals++;
                        require(Math.abs(car.x) > 315 || car.z - s.position() > 495, "Traffic appeared within camera coverage");
                    } else {
                        double moved = Math.hypot(car.x - old[0], car.z - old[1]);
                        require(moved <= 12 * dt + .01, "Vehicle teleported");
                        near(car.distance - old[2], moved, 1e-7, "Wheel distance disagrees with movement");
                    }
                    if (car.crossing() && Math.abs(car.x) < 10) crossingFrames++;
                }
                for (Map.Entry<Long, double[]> e : previous.entrySet()) if (!current.containsKey(e.getKey())) {
                    departures++; double[] old = e.getValue();
                    require(Math.abs(old[0]) > 315 || Math.abs(old[1] - s.position()) > 495, "Traffic retired in camera coverage");
                }
                assertNoTrafficOverlap(s);
                require(s.traffic().size() <= TrafficSimulation.MAX_VEHICLES, "Unbounded traffic");
                require(s.activeChunkCount() < 40 && s.activeJunctionCount() < 8, "Unbounded active world");
                previous = current;
            }
            require(arrivals > 25 && departures > 20 && crossingFrames > 50, "Long-run traffic fixture did not exercise arrivals/crossings");
        });

        check("Parked hero does not freeze traffic, wheels or junction clearance", () -> {
            JourneySimulation s = new JourneySimulation();
            advance(s, 55, 1.0 / 30, true, 50);
            require(s.service() == JourneySimulation.Service.REFUELLING, "Not at station");
            double parked = s.position();
            int movingFrames = 0;
            for (int frame = 0; frame < 600 * 15; frame++) {
                s.advance(1.0 / 15, true, 60);
                near(s.position(), parked, 0, "Parked hero moved");
                for (TrafficSimulation.Vehicle car : s.traffic()) if (car.speed > .5 && car.distance > 10) { movingFrames++; break; }
                assertNoTrafficOverlap(s);
                require(s.traffic().size() < TrafficSimulation.MAX_VEHICLES, "Traffic queues accumulated indefinitely");
            }
            require(movingFrames > 8000, "Traffic did not move independently of parked hero");
        });

        check("Traffic state and future arrivals survive checkpoint restore", () -> {
            JourneySimulation a = new JourneySimulation();
            advance(a, 35.3, 1.0 / 60, false, 50);
            require(a.traffic().stream().anyMatch(car -> car.crossing()), "Fixture has no crossing vehicles");
            require(a.traffic().stream().anyMatch(car -> !car.crossing()), "Fixture has no road vehicles");
            require(a.activeJunctionCount() > 0, "Fixture has no saved junction schedules");
            String saved = a.toJson();
            Map<Long, double[]> checkpointCars = trafficPositions(a);
            JourneySimulation b = new JourneySimulation();
            for (int recreation = 0; recreation < 4; recreation++) {
                b = new JourneySimulation();
                require(b.restore(saved), "Traffic save rejected");
                require(saved.equals(b.toJson()), "Checkpoint fields changed after recreation " + recreation);
                require(b.activeJunctionCount() == a.activeJunctionCount(), "Saved junction schedules were lost");
                saved = b.toJson();
            }
            boolean observedArrival = false;
            for (int frame = 0; frame < 50 * 30; frame++) {
                a.advance(1.0 / 30, false, 50); b.advance(1.0 / 30, false, 50);
                near(a.position(), b.position(), 1e-5, "Hero checkpoint continuation");
                Map<Long, double[]> restored = trafficPositions(b);
                require(restored.size() == a.traffic().size(), "Restored traffic population diverged");
                for (TrafficSimulation.Vehicle car : a.traffic()) {
                    if (!checkpointCars.containsKey(car.id)) observedArrival = true;
                    double[] other = restored.get(car.id); require(other != null, "Vehicle identity changed on restore");
                    near(car.x, other[0], 2e-5, "Cross vehicle restore");
                    near(car.z, other[1], 2e-5, "Road vehicle restore");
                    near(car.distance, other[2], 2e-5, "Wheel checkpoint restore");
                }
            }
            require(observedArrival, "Continuation fixture did not exercise a future arrival");
            require(a.toJson().equals(b.toJson()), "Continued checkpoint fields or junction schedules diverged");
        });

        check("Invalid saved traffic resets a bounded population while preserving the journey", () -> {
            JourneySimulation original = new JourneySimulation();
            advance(original, 35.3, 1.0 / 60, false, 50);
            String saved = original.toJson();
            long firstId = original.traffic().get(0).id;
            String corruptTraffic = saved.replace("\"vId\":" + firstId + ",", "\"vId\":-1,");
            require(!saved.equals(corruptTraffic), "Invalid traffic fixture did not change a vehicle");
            JourneySimulation restored = new JourneySimulation();
            require(restored.restore(corruptTraffic), "Invalid traffic discarded a valid journey");
            near(restored.position(), original.position(), 0, "Traffic fallback moved the hero");
            near(restored.time(), original.time(), 0, "Traffic fallback changed the journey clock");
            near(restored.speed(), original.speed(), 0, "Traffic fallback changed the hero speed");
            require(stationCatalog(original, 400, 700).equals(stationCatalog(restored, 400, 700)), "Traffic fallback changed the route");
            require(!restored.traffic().isEmpty() && restored.traffic().size() <= TrafficSimulation.MAX_VEHICLES, "Traffic fallback is empty or unbounded");
            for (TrafficSimulation.Vehicle car : restored.traffic()) require(car.id > 0, "Invalid vehicle survived traffic fallback");
            JourneySimulation recreated = new JourneySimulation();
            require(recreated.restore(restored.toJson()), "Fallback checkpoint could not be restored");
            require(restored.toJson().equals(recreated.toJson()), "Fallback checkpoint did not roundtrip");
            advance(recreated, 1, 1.0 / 30, false, 50);
            require(recreated.time() > restored.time() && recreated.traffic().size() <= TrafficSimulation.MAX_VEHICLES, "Fallback journey could not continue");
        });

        check("Distant checkpoint keeps bounded active chunks and stable profile identity", () -> {
            JourneySimulation s = new JourneySimulation();
            require(s.restore("{\"version\":1,\"position\":2500000,\"time\":500000,\"speed\":5}"), "Distant checkpoint rejected");
            advance(s, 10, 1.0 / 30, false, 50);
            require(s.activeChunkCount() < 40, "Historical route retained in active memory");
            JourneySimulation alternate = new JourneySimulation(new WorldProfile("hills", "Hills", 83721, "8c9d70", "586464", "aa7155", "cdbb9f"));
            require(!alternate.restore(s.toJson()), "Checkpoint accepted into a different world");
            require(s.profile() == WorldProfile.RIVERSIDE, "Default profile changed");
        });

        check("Long directed route has connected regions, variable dwell and geographic structures", JourneyDirectorVerification::logicalRoute);
        check("Settlement and woodland densities blend continuously across regions", JourneyDirectorVerification::continuousDensities);
        check("Old checkpoints preserve traffic, stations and roads through migration", JourneyDirectorVerification::migrateOldCheckpoint);
        check("Director history and future choices survive recreation and unordered lookahead", JourneyDirectorVerification::restoreDirector);
        check("Per-city hourly demand differentiates Lagos early rush from NYC nightlife", () -> {
            double lagosEarly = TrafficSimulation.demandAt(6.75, 1, "lagos");
            double nycEarly = TrafficSimulation.demandAt(6.75, 1, "nyc");
            double lagosLate = TrafficSimulation.demandAt(22.5, 1, "lagos");
            double nycLate = TrafficSimulation.demandAt(22.5, 1, "nyc");
            require(lagosEarly > nycEarly + 0.3, "Expected Lagos 6:45 AM surge > NYC: " + lagosEarly + " vs " + nycEarly);
            require(nycLate > lagosLate + 0.15, "Expected NYC 10:30 PM Midtown pulse > Lagos: " + nycLate + " vs " + lagosLate);
        });
        check("CityWeather maps Open-Meteo WMO codes and handles malformed JSON safely", () -> {
            require(CityWeather.mapWmoCode(0) == 0 && CityWeather.mapWmoCode(1) == 0, "Clear WMO codes failed");
            require(CityWeather.mapWmoCode(3) == 1 && CityWeather.mapWmoCode(45) == 1, "Cloudy/fog WMO codes failed");
            require(CityWeather.mapWmoCode(63) == 2 && CityWeather.mapWmoCode(73) == 2, "Rain/snow WMO codes failed");
            require(CityWeather.parseWmoCode("{\"current\":{\"weather_code\":73}}") == 73, "Valid WMO JSON failed");
            require(CityWeather.parseWmoCode("{not-json") == -1, "Malformed JSON should return -1");
            require(CityWeather.parseWmoCode("") == -1, "Empty JSON should return -1");
        });
        check("Model A entitlements gate starter city, packs, Pro Pass and preview mode", () -> {
            Set<String> none = Collections.emptySet();
            require(Entitlements.isCityUnlocked("lagos", "lagos", false, none, false), "Free starter Lagos should unlock");
            require(!Entitlements.isCityUnlocked("nyc", "lagos", false, none, false), "Non-starter NYC should lock on Free");
            require(Entitlements.isCarUnlocked(0, false, false), "Tourer should be free");
            require(!Entitlements.isCarUnlocked(1, false, false) && !Entitlements.isCarUnlocked(2, false, false), "Compact & Trail SUV require Pro Pass");
            require(!Entitlements.isLiveWeatherUnlocked(false, false), "Live weather requires Pro Pass");

            Set<String> nycPack = new HashSet<>();
            nycPack.add(Entitlements.SKU_CITY_NYC);
            require(Entitlements.isCityUnlocked("nyc", "lagos", false, nycPack, false), "Owning NYC pack should unlock NYC");
            require(!Entitlements.isCarUnlocked(1, false, false), "City pack alone should not unlock Compact");
            require(!Entitlements.isLiveWeatherUnlocked(false, false), "City pack alone should not unlock live weather");

            for (String city : new String[]{"lagos", "nyc", "soccer", "tennis", "riverside"}) {
                require(Entitlements.isCityUnlocked(city, "lagos", true, none, false), "Pro Pass should unlock " + city);
                require(Entitlements.isCityUnlocked(city, "lagos", false, none, true), "Preview mode should unlock " + city);
            }
            for (int car = 0; car <= 2; car++) {
                require(Entitlements.isCarUnlocked(car, true, false), "Pro Pass should unlock car " + car);
                require(Entitlements.isCarUnlocked(car, false, true), "Preview mode should unlock car " + car);
            }
            require(Entitlements.isShowroomCustomUnlocked(true, false), "Pro Pass should unlock showroom");
            require(Entitlements.isLiveWeatherUnlocked(true, false), "Pro Pass should unlock live weather");
        });
        check("Expressway fare pull-in turns with world-space steering and stays off sidewalks", () -> {
            JourneySimulation lagos = new JourneySimulation(WorldProfile.byId("lagos"));
            boolean sawApproach = false;
            boolean sawDeparture = false;
            double maxHeading = 0.0;
            double maxSteer = 0.0;
            double maxOffBayRoadX = 0.0;
            for (int i = 0; i < 600 * 30 && !sawDeparture; i++) {
                lagos.advance(1.0 / 30.0, false, 70);
                JourneySimulation.Service svc = lagos.service();
                if (svc == JourneySimulation.Service.KERB_APPROACH) {
                    sawApproach = true;
                    maxHeading = Math.max(maxHeading, Math.abs(lagos.heading()));
                    maxSteer = Math.max(maxSteer, Math.abs(lagos.wheelSteering()));
                    double dist = Math.abs(lagos.fareStop() - lagos.position());
                    if (dist > 8.5) {
                        maxOffBayRoadX = Math.max(maxOffBayRoadX, TrafficSimulation.expresswayX(lagos.lateral()));
                    }
                } else if (sawApproach && svc == JourneySimulation.Service.DRIVING) {
                    sawDeparture = true;
                }
            }
            require(sawApproach && sawDeparture, "Lagos hero never completed a fare bay pull-in");
            require(maxHeading >= 6.0, "Car did not visibly turn into bay: heading=" + maxHeading);
            require(maxSteer >= 4.0, "Front wheels did not steer into bay: steer=" + maxSteer);
            require(maxOffBayRoadX <= 10.6, "Car climbed sidewalk outside bay apron: x=" + maxOffBayRoadX);
        });
        check("OpenStreetMap corridor routes load real streets and buildings cleanly", () -> {
            try {
                for (String cityId : new String[]{"lagos", "nyc"}) {
                    Path p = Paths.get("assets/routes/" + cityId + "_corridor.json");
                    if (!Files.isRegularFile(p)) {
                        p = Paths.get("../assets/routes/" + cityId + "_corridor.json");
                    }
                    require(Files.isRegularFile(p), "Missing corridor file for " + cityId + ": " + p.toAbsolutePath());
                    String json = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                    MapCorridor corridor = MapCorridor.parse(json);
                    require(corridor != null, "Failed to parse corridor for " + cityId);
                    require(corridor.sampleCount() >= 50, "Too few road samples for " + cityId + ": " + corridor.sampleCount());
                    require(corridor.buildingCount() >= 50, "Too few OSM buildings for " + cityId + ": " + corridor.buildingCount());
                    for (double s = 0; s < corridor.totalLength(); s += 20.0) {
                        require(Math.abs(corridor.curvatureAt(s)) <= 0.01, "Curvature out of bounds at " + s);
                    }
                    String street = corridor.streetNameAt(40.0);
                    require(!street.isEmpty(), "Missing street name in " + cityId);
                    List<MapCorridor.Building> slice = corridor.buildingsIn(0.0, corridor.totalLength());
                    require(slice.size() == corridor.buildingCount(), "buildingsIn full lap mismatch");
                    for (MapCorridor.Building b : slice) {
                        require(b.offset >= 14.5f, "OSM building too close to road: " + b.offset);
                    }
                }
                Path lp = Paths.get("assets/routes/lagos_corridor.json");
                if (!Files.isRegularFile(lp)) lp = Paths.get("../assets/routes/lagos_corridor.json");
                MapCorridor lagosMap = MapCorridor.parse(new String(Files.readAllBytes(lp), StandardCharsets.UTF_8));
                JourneySimulation sim = new JourneySimulation(WorldProfile.byId("lagos"));
                sim.setFares(false);
                sim.setCorridor(lagosMap);
                advance(sim, 30.0, 1.0 / 30.0, false, 80);
                require(sim.status().contains("Cruising"), "Expected real-street cruising status, got: " + sim.status());
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
        check("Metric v2 fixed tick and StopKind isolation keep legacy defaults unchanged", () -> {
            JourneySimulation defSim = new JourneySimulation(WorldProfile.LAGOS);
            require(!defSim.isMotionMetricV2(), "motionMetricV2 must default false");
            JourneySimulation metricSim = new JourneySimulation(WorldProfile.LAGOS);
            metricSim.setMotionMetricV2(true);
            metricSim.setFares(false);
            advance(metricSim, 40.0, 1.0 / 60.0, false, 80);
            require(metricSim.canonicalTicks() == 4800L, "Expected 4800 canonical ticks in 40s, got " + metricSim.canonicalTicks());
            require(metricSim.position() > 80.0 && Double.isFinite(metricSim.metricLateral()),
                    "Metric v2 drive check failed: pos=" + metricSim.position());
        });

        System.out.println("{\"passed\":" + passed + ",\"checks\":[\"" + String.join("\",\"", results) + "\"]}");
    }
}
