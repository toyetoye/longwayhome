package com.sprocky.longwayhome.core;

/**
 * Pure-JDK arbiter discriminator for hero pullover maneuvers so EV charging bays,
 * fare kerb stops, and non-EV plugged kerb dwells never mutate each other's counters.
 */
public enum StopKind {
    NONE,
    CHARGE_BAY,
    FARE_KERB,
    PLUGGED_KERB;

    public boolean isActive() {
        return this != NONE;
    }

    public boolean isKerbStop() {
        return this == FARE_KERB || this == PLUGGED_KERB;
    }

    public boolean altersFareCount() {
        return this == FARE_KERB;
    }

    public double logicalTargetLateral(boolean venueBay) {
        switch (this) {
            case CHARGE_BAY:
                return JourneySimulation.FORECOURT;
            case FARE_KERB:
                return venueBay ? JourneySimulation.FORECOURT : JourneySimulation.KERB;
            case PLUGGED_KERB:
                return JourneySimulation.KERB;
            case NONE:
            default:
                return 2.6;
        }
    }

    public double metricTargetLateral(boolean expressway, boolean venueBay) {
        return RouteMotion.toMetricX(logicalTargetLateral(venueBay), expressway);
    }
}
