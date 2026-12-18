package com.sprocky.longwayhome.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-JDK proprietary artwork slot registry enforcing strict separation between
 * user-owned personalization slots ({@link SlotOwner#USER}) and reserved sponsor
 * slots ({@link SlotOwner#SPONSOR}, blocked in v1.0), plus chapter pack digest
 * pinning.
 */
public final class SlotRegistry {
    public enum SlotOwner {
        USER,
        SPONSOR
    }

    public static final class SlotSpec {
        private final String id;
        private final String city;
        private final String kind;
        private final SlotOwner owner;
        private final int width;
        private final int height;
        private final String packDigest;

        public SlotSpec(
                String id,
                String city,
                String kind,
                SlotOwner owner,
                int width,
                int height,
                String packDigest
        ) {
            this.id = id;
            this.city = city;
            this.kind = kind;
            this.owner = owner;
            this.width = width;
            this.height = height;
            this.packDigest = packDigest == null ? "" : packDigest;
        }

        public String id() {
            return this.id;
        }

        public String city() {
            return this.city;
        }

        public String kind() {
            return this.kind;
        }

        public SlotOwner owner() {
            return this.owner;
        }

        public int width() {
            return this.width;
        }

        public int height() {
            return this.height;
        }

        public String packDigest() {
            return this.packDigest;
        }
    }

    private final Map<String, SlotSpec> slots;

    private SlotRegistry(Map<String, SlotSpec> slots) {
        this.slots = Collections.unmodifiableMap(slots);
    }

    public static SlotRegistry parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("slots.json must not be empty");
        }
        Map<String, Object> root = CorridorJson.parseObject(json);
        List<Map<String, Object>> items = CorridorJson.requiredObjectArray(root, "slots");
        LinkedHashMap<String, SlotSpec> map = new LinkedHashMap<>();
        for (Map<String, Object> item : items) {
            String id = CorridorJson.requiredNonEmptyString(item, "id");
            String city = CorridorJson.requiredNonEmptyString(item, "city");
            String kind = CorridorJson.requiredNonEmptyString(item, "kind");
            String ownerRaw = CorridorJson.requiredNonEmptyString(item, "owner");
            SlotOwner owner = SlotOwner.valueOf(ownerRaw);
            int width = CorridorJson.requiredInt(item, "width");
            int height = CorridorJson.requiredInt(item, "height");
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("Invalid slot dimensions for " + id);
            }
            String digest = CorridorJson.optionalString(item, "packDigest", "");
            map.put(id, new SlotSpec(id, city, kind, owner, width, height, digest));
        }
        return new SlotRegistry(map);
    }

    public SlotSpec find(String slotId) {
        return slotId == null ? null : this.slots.get(slotId);
    }

    public Map<String, SlotSpec> all() {
        return this.slots;
    }

    public boolean canBindUserArt(String slotId, String activePackDigest) {
        SlotSpec spec = find(slotId);
        if (spec == null || spec.owner() != SlotOwner.USER) {
            return false;
        }
        if (!spec.packDigest().isEmpty() && !spec.packDigest().equals(activePackDigest)) {
            return false;
        }
        return true;
    }

    public String userSlotForCity(String city) {
        if (city == null || city.isEmpty()) {
            return null;
        }
        String fallback = null;
        for (SlotSpec spec : this.slots.values()) {
            if (spec.owner() == SlotOwner.USER && spec.city().equalsIgnoreCase(city)) {
                if ("SHOP_FASCIA".equals(spec.kind())) {
                    return spec.id();
                }
                if (fallback == null) {
                    fallback = spec.id();
                }
            }
        }
        return fallback;
    }

    public String homeWindowSlotForCity(String city) {
        if (city == null || city.isEmpty()) {
            return null;
        }
        for (SlotSpec spec : this.slots.values()) {
            if (spec.owner() == SlotOwner.USER
                    && spec.city().equalsIgnoreCase(city)
                    && "HOME_WINDOW".equals(spec.kind())) {
                return spec.id();
            }
        }
        return null;
    }
}
