package com.sprocky.longwayhome.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-JDK proprietary garage catalog for {@link Compat} roof cargo kits and
 * regional state plate presets.
 */
public final class RoofCargoKit {
    public static final class CargoSpec {
        private final String id;
        private final String label;
        private final float widthM;
        private final float lengthM;
        private final float heightM;
        private final Set<Integer> supportedModels;

        public CargoSpec(
                String id,
                String label,
                float widthM,
                float lengthM,
                float heightM,
                Set<Integer> supportedModels
        ) {
            this.id = id;
            this.label = label;
            this.widthM = widthM;
            this.lengthM = lengthM;
            this.heightM = heightM;
            this.supportedModels = Collections.unmodifiableSet(new LinkedHashSet<>(supportedModels));
        }

        public String id() {
            return this.id;
        }

        public String label() {
            return this.label;
        }

        public float widthM() {
            return this.widthM;
        }

        public float lengthM() {
            return this.lengthM;
        }

        public float heightM() {
            return this.heightM;
        }

        public boolean supportsModel(int modelId) {
            return this.supportedModels.contains(modelId) && RoofMount.supportsRoofCargo(modelId);
        }

        public boolean fitsMount(RoofMount mount) {
            if (mount == null) {
                return Compat.CARGO_NONE.equals(this.id);
            }
            return this.widthM <= mount.halfWidth() * 2.0F + 1e-4F
                    && this.lengthM <= mount.halfLength() * 2.0F + 1e-4F;
        }
    }

    public static final class PlateStyleSpec {
        private final String id;
        private final String label;

        public PlateStyleSpec(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public String id() {
            return this.id;
        }

        public String label() {
            return this.label;
        }
    }

    private final Map<String, CargoSpec> cargo;
    private final Map<String, PlateStyleSpec> plateStyles;

    private RoofCargoKit(Map<String, CargoSpec> cargo, Map<String, PlateStyleSpec> plateStyles) {
        this.cargo = Collections.unmodifiableMap(cargo);
        this.plateStyles = Collections.unmodifiableMap(plateStyles);
    }

    public static RoofCargoKit parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("garage.json must not be empty");
        }
        Map<String, Object> root = CorridorJson.parseObject(json);
        List<Map<String, Object>> cargoItems = CorridorJson.requiredObjectArray(root, "roofCargo");
        LinkedHashMap<String, CargoSpec> cargoMap = new LinkedHashMap<>();
        for (Map<String, Object> item : cargoItems) {
            String id = Compat.normalizeCargo(CorridorJson.requiredNonEmptyString(item, "id"));
            String label = CorridorJson.requiredNonEmptyString(item, "label");
            float widthM = (float) CorridorJson.requiredDouble(item, "widthM");
            float lengthM = (float) CorridorJson.requiredDouble(item, "lengthM");
            float heightM = (float) CorridorJson.requiredDouble(item, "heightM");
            List<Object> models = CorridorJson.requiredArray(item, "supportedModels");
            LinkedHashSet<Integer> supported = new LinkedHashSet<>();
            for (int i = 0; i < models.size(); i++) {
                double m = CorridorJson.extractFiniteDouble(models.get(i), "supportedModels[" + i + "]");
                supported.add((int) Math.round(m));
            }
            cargoMap.put(id, new CargoSpec(id, label, widthM, lengthM, heightM, supported));
        }

        List<Map<String, Object>> plateItems = CorridorJson.requiredObjectArray(root, "plateStyles");
        LinkedHashMap<String, PlateStyleSpec> plateMap = new LinkedHashMap<>();
        for (Map<String, Object> item : plateItems) {
            String id = Compat.normalizePlateStyle(CorridorJson.requiredNonEmptyString(item, "id"));
            String label = CorridorJson.requiredNonEmptyString(item, "label");
            plateMap.put(id, new PlateStyleSpec(id, label));
        }
        return new RoofCargoKit(cargoMap, plateMap);
    }

    public CargoSpec forCargo(String cargoId) {
        return this.cargo.get(Compat.normalizeCargo(cargoId));
    }

    public PlateStyleSpec forPlateStyle(String styleId) {
        return this.plateStyles.get(Compat.normalizePlateStyle(styleId));
    }

    public Map<String, CargoSpec> cargoSpecs() {
        return this.cargo;
    }

    public Map<String, PlateStyleSpec> plateStyles() {
        return this.plateStyles;
    }

    public boolean supports(String cargoId, int modelId) {
        CargoSpec spec = forCargo(cargoId);
        if (spec == null) {
            return false;
        }
        if (Compat.CARGO_NONE.equals(spec.id())) {
            return true;
        }
        RoofMount mount = RoofMount.forModel(modelId);
        return spec.supportsModel(modelId) && spec.fitsMount(mount);
    }
}
