package com.sprocky.longwayhome.core;

/**
 * Pure-JDK deterministic {@link JourneyPlatform} backing isolated one-take
 * city postcard renders from a {@link CaptureRequest}.
 */
public final class CapturePlatform implements JourneyPlatform {
    private final CaptureRequest request;
    private final Snapshot snapshot;
    private String savedState = "";
    private String lastReport = "";

    public CapturePlatform(CaptureRequest request) {
        this.request = request == null ? CaptureRequest.builder().build() : request;
        OwnerState owner = this.request.ownerState();
        this.snapshot = new Snapshot(
                this.request.charging(),
                this.request.charging() ? 65 : 80,
                false,
                this.request.timeHours(),
                this.request.weatherMode(),
                true,
                false,
                true,
                this.request.carModel(),
                this.request.carColor(),
                this.request.carPlate()
        ).withOwnerState(owner);
    }

    public CaptureRequest request() {
        return this.request;
    }

    @Override
    public Snapshot snapshot() {
        return this.snapshot;
    }

    @Override
    public String city() {
        return this.request.city();
    }

    @Override
    public OwnerState ownerState() {
        return this.request.ownerState();
    }

    @Override
    public String load() {
        return this.savedState;
    }

    @Override
    public void save(String serialized) {
        this.savedState = serialized == null ? "" : serialized;
    }

    @Override
    public void report(String text) {
        this.lastReport = text == null ? "" : text;
    }

    public String lastReport() {
        return this.lastReport;
    }
}
