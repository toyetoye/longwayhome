package com.sprocky.longwayhome.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-JDK Play Billing purchase reconciliation state machine enforcing
 * {@code verify -> grant -> acknowledge}.
 *
 * <p>Pending or unverified purchases never grant entitlements and are never
 * queued for acknowledgement. Failed billing queries preserve existing verified
 * grants untouched, while a successful query that omits a previously granted
 * {@link Entitlements#SKU_PRO_PASS} revokes Pro Pass while keeping still-verified
 * individual City Packs.
 */
public final class PurchaseReconciler {
    public enum PurchaseState {
        UNSPECIFIED,
        PURCHASED,
        PENDING
    }

    public static final class PurchaseRecord {
        private final String productId;
        private final String purchaseToken;
        private final PurchaseState state;
        private final boolean acknowledged;
        private final boolean signatureVerified;

        public PurchaseRecord(
                String productId,
                String purchaseToken,
                PurchaseState state,
                boolean acknowledged,
                boolean signatureVerified
        ) {
            this.productId = productId == null ? "" : productId;
            this.purchaseToken = purchaseToken == null ? "" : purchaseToken;
            this.state = state == null ? PurchaseState.UNSPECIFIED : state;
            this.acknowledged = acknowledged;
            this.signatureVerified = signatureVerified;
        }

        public String productId() {
            return this.productId;
        }

        public String purchaseToken() {
            return this.purchaseToken;
        }

        public PurchaseState state() {
            return this.state;
        }

        public boolean acknowledged() {
            return this.acknowledged;
        }

        public boolean signatureVerified() {
            return this.signatureVerified;
        }
    }

    public static final class ReconciliationResult {
        private final boolean querySucceeded;
        private final Set<String> verifiedSkus;
        private final List<String> tokensToAcknowledge;
        private final boolean grantsChanged;
        private final String summary;

        private ReconciliationResult(
                boolean querySucceeded,
                Set<String> verifiedSkus,
                List<String> tokensToAcknowledge,
                boolean grantsChanged,
                String summary
        ) {
            this.querySucceeded = querySucceeded;
            this.verifiedSkus = Collections.unmodifiableSet(new LinkedHashSet<>(verifiedSkus));
            this.tokensToAcknowledge = Collections.unmodifiableList(new ArrayList<>(tokensToAcknowledge));
            this.grantsChanged = grantsChanged;
            this.summary = summary;
        }

        public boolean querySucceeded() {
            return this.querySucceeded;
        }

        public Set<String> verifiedSkus() {
            return this.verifiedSkus;
        }

        public List<String> tokensToAcknowledge() {
            return this.tokensToAcknowledge;
        }

        public boolean grantsChanged() {
            return this.grantsChanged;
        }

        public String summary() {
            return this.summary;
        }
    }

    private PurchaseReconciler() {
    }

    public static ReconciliationResult reconcile(
            Grants current,
            boolean querySucceeded,
            List<PurchaseRecord> records
    ) {
        Set<String> existing = current == null ? Collections.emptySet() : current.verifiedSkus();
        if (!querySucceeded) {
            return new ReconciliationResult(
                    false,
                    existing,
                    Collections.emptyList(),
                    false,
                    "Billing query failed; existing verified grants preserved."
            );
        }
        Set<String> nextVerified = new LinkedHashSet<>();
        List<String> toAcknowledge = new ArrayList<>();
        boolean sawPending = false;
        if (records != null) {
            for (PurchaseRecord record : records) {
                if (record == null) {
                    continue;
                }
                if (record.state() == PurchaseState.PENDING) {
                    sawPending = true;
                    continue;
                }
                if (record.state() != PurchaseState.PURCHASED || !record.signatureVerified()) {
                    continue;
                }
                if (!Entitlements.isKnownSku(record.productId())) {
                    continue;
                }
                nextVerified.add(record.productId());
                if (!record.acknowledged() && !record.purchaseToken().isEmpty()) {
                    toAcknowledge.add(record.purchaseToken());
                }
            }
        }
        boolean changed = !nextVerified.equals(existing);
        String summary;
        if (sawPending && nextVerified.isEmpty()) {
            summary = "Purchase pending payment confirmation; access unlocks once completed.";
        } else if (nextVerified.contains(Entitlements.SKU_PRO_PASS)) {
            summary = "Pro Pass verified across all cities and personalization features.";
        } else if (!nextVerified.isEmpty()) {
            summary = "Verified " + nextVerified.size() + " City Pack grant(s).";
        } else {
            summary = "Free tier active.";
        }
        return new ReconciliationResult(true, nextVerified, toAcknowledge, changed, summary);
    }
}
