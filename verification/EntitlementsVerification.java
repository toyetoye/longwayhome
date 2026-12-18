package verification;

import com.sprocky.longwayhome.core.ContentTier;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.PurchaseReconciler;
import com.sprocky.longwayhome.core.Trial;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * G07 verification suite for PR #14 (Unified Entitlements, ContentTier, Grants, Trial)
 * and PR #16 (companion-only Play Billing reconciliation state machine &amp; platform isolation).
 */
public final class EntitlementsVerification {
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
        verifyStarterVsExpandedAndLegacyNonMigration();
        verifyProRevocationPreservesCityPacks();
        verifyTrialHighWaterMarkAndIsolation();
        verifyPurchaseReconcilerStateMachine();
        verifyCompanionOnlyBillingBoundary();
        System.out.println("EntitlementsVerification: ALL PASSED");
    }

    private static void verifyStarterVsExpandedAndLegacyNonMigration() {
        // Legacy keys (pro_pass=true, owned_skus=[lwh_pro_pass, lwh_city_nyc]) must NEVER migrate into production grants.
        Set<String> legacySkus = new HashSet<>(Arrays.asList(Entitlements.SKU_PRO_PASS, Entitlements.SKU_CITY_NYC));
        Grants freeLagos = Grants.fromRawPreferences(
                "lagos",
                Collections.emptySet(),
                true,
                legacySkus,
                false,
                Trial.NONE,
                0L
        );

        require(!freeLagos.hasPro(), "Legacy pro_pass=true must be ignored in production Grants");
        require(Entitlements.canEnterCity("lagos", freeLagos), "Free starter city lagos can be entered");
        require(!Entitlements.canEnterCity("nyc", freeLagos), "Non-starter city nyc blocked on Free");
        require(Entitlements.cityContentTier("lagos", freeLagos) == ContentTier.INTRODUCTORY,
                "Free starter city begins in INTRODUCTORY tier");
        require(Entitlements.isStarterPackPurchasable("lagos", freeLagos),
                "Starter city EXPANDED pack must remain purchasable on Free");
        for (Entitlements.Feature f : Entitlements.Feature.values()) {
            require(!Entitlements.hasFeature(f, freeLagos), "Feature " + f + " locked on Free");
        }

        // Buying Lagos City Pack upgrades starter Lagos from INTRODUCTORY -> EXPANDED without unlocking NYC or Atelier.
        Grants lagosPack = freeLagos.withVerifiedSkus(Collections.singleton(Entitlements.SKU_CITY_LAGOS), 1_000_000L);
        require(Entitlements.canEnterCity("lagos", lagosPack), "Can enter lagos");
        require(Entitlements.cityContentTier("lagos", lagosPack) == ContentTier.EXPANDED,
                "Starter lagos upgrades to EXPANDED with SKU_CITY_LAGOS");
        require(!Entitlements.isStarterPackPurchasable("lagos", lagosPack),
                "Already-owned starter pack no longer marked purchasable");
        require(!Entitlements.canEnterCity("nyc", lagosPack), "Lagos City Pack does not unlock NYC");
        require(!Entitlements.hasFeature(Entitlements.Feature.ATELIER, lagosPack),
                "City Pack does not unlock Pro Atelier features");
        System.out.println("PASS Starter INTRODUCTORY/EXPANDED separation & legacy key non-migration");
    }

    private static void verifyProRevocationPreservesCityPacks() {
        Set<String> initial = new HashSet<>(Arrays.asList(Entitlements.SKU_PRO_PASS, Entitlements.SKU_CITY_NYC));
        Grants proPlusNyc = Grants.of("lagos", initial, false, Trial.NONE, 5_000L);
        require(proPlusNyc.hasPro(), "Pro active");
        require(Entitlements.canEnterCity("riverside", proPlusNyc), "Pro enters all cities");
        require(Entitlements.hasFeature(Entitlements.Feature.HERO_FLEET, proPlusNyc), "Pro unlocks HERO_FLEET");

        // Successful Play reconciliation returns SKU_CITY_NYC only (Pro refunded/revoked).
        List<PurchaseReconciler.PurchaseRecord> postRefund = Collections.singletonList(
                new PurchaseReconciler.PurchaseRecord(
                        Entitlements.SKU_CITY_NYC, "tok-nyc", PurchaseReconciler.PurchaseState.PURCHASED, true, true)
        );
        PurchaseReconciler.ReconciliationResult res = PurchaseReconciler.reconcile(proPlusNyc, true, postRefund);
        require(res.querySucceeded() && res.grantsChanged(), "Revocation detected on successful query");
        Grants updated = proPlusNyc.withVerifiedSkus(res.verifiedSkus(), 6_000L);
        require(!updated.hasPro(), "Pro Pass revoked");
        require(Entitlements.canEnterCity("nyc", updated)
                        && Entitlements.cityContentTier("nyc", updated) == ContentTier.EXPANDED,
                "Revoking Pro preserves owned SKU_CITY_NYC City Pack");
        require(!Entitlements.canEnterCity("riverside", updated), "Revoking Pro locks unpurchased riverside");
        System.out.println("PASS Pro revocation preserves individually verified City Packs");
    }

    private static void verifyTrialHighWaterMarkAndIsolation() {
        long t0 = 1_700_000_000_000L;
        long duration24h = 24L * 3600_000L;
        Trial trial = new Trial(2, t0, t0 + duration24h, t0);
        Grants g = Grants.free("lagos").withTrial(trial);
        require(Entitlements.isCarAllowed(2, g, t0 + 1000L), "Active trial unlocks Trail SUV (model 2)");
        require(!Entitlements.isCarAllowed(1, g, t0 + 1000L), "Trial scoped strictly to its trial carModel");
        require(g.verifiedSkus().isEmpty(), "Active trial never writes to verifiedSkus");

        // Advance high-water past expiry, then try rolling back wall clock before expiry.
        Trial expiredHighWater = trial.advanceHighWater(t0 + duration24h + 60_000L);
        Grants rolledBack = g.withTrial(expiredHighWater);
        require(!Entitlements.isCarAllowed(2, rolledBack, t0 + 5_000L),
                "High-water mark prevents clock rollback from reviving an expired trial");
        System.out.println("PASS Trial high-water-mark expiry & grant isolation");
    }

    private static void verifyPurchaseReconcilerStateMachine() {
        Grants current = Grants.of("lagos", Collections.singleton(Entitlements.SKU_CITY_NYC), false, Trial.NONE, 100L);

        // 1. Failed Play query preserves existing verified grants untouched & triggers 0 acknowledgements.
        PurchaseReconciler.ReconciliationResult failedQuery = PurchaseReconciler.reconcile(
                current, false, Collections.emptyList());
        require(!failedQuery.querySucceeded() && !failedQuery.grantsChanged(),
                "Failed query must not modify existing grants");
        require(failedQuery.verifiedSkus().contains(Entitlements.SKU_CITY_NYC)
                        && failedQuery.tokensToAcknowledge().isEmpty(),
                "Failed query preserves verified SKUs and acknowledges nothing");

        // 2. PENDING purchase or unverified signature must NEVER grant or acknowledge.
        List<PurchaseReconciler.PurchaseRecord> unsafe = Arrays.asList(
                new PurchaseReconciler.PurchaseRecord(
                        Entitlements.SKU_PRO_PASS, "tok-pend", PurchaseReconciler.PurchaseState.PENDING, false, true),
                new PurchaseReconciler.PurchaseRecord(
                        Entitlements.SKU_CITY_LAGOS, "tok-bad-sig", PurchaseReconciler.PurchaseState.PURCHASED, false, false),
                new PurchaseReconciler.PurchaseRecord(
                        "unknown.sku", "tok-unk", PurchaseReconciler.PurchaseState.PURCHASED, false, true),
                new PurchaseReconciler.PurchaseRecord(
                        Entitlements.SKU_CITY_NYC, "tok-nyc", PurchaseReconciler.PurchaseState.PURCHASED, true, true)
        );
        PurchaseReconciler.ReconciliationResult pendingRes = PurchaseReconciler.reconcile(current, true, unsafe);
        require(!pendingRes.verifiedSkus().contains(Entitlements.SKU_PRO_PASS), "PENDING must not grant Pro Pass");
        require(!pendingRes.verifiedSkus().contains(Entitlements.SKU_CITY_LAGOS), "Unverified signature must not grant SKU");
        require(!pendingRes.verifiedSkus().contains("unknown.sku"), "Unknown SKU rejected");
        require(pendingRes.tokensToAcknowledge().isEmpty(), "Pending/unverified/already-acked yield 0 tokens to ack");

        // 3. Verified unacknowledged PURCHASED -> granted AND queued for post-grant acknowledgement.
        List<PurchaseReconciler.PurchaseRecord> fresh = Collections.singletonList(
                new PurchaseReconciler.PurchaseRecord(
                        Entitlements.SKU_PRO_PASS, "tok-pro-new", PurchaseReconciler.PurchaseState.PURCHASED, false, true)
        );
        PurchaseReconciler.ReconciliationResult okRes = PurchaseReconciler.reconcile(current, true, fresh);
        require(okRes.verifiedSkus().contains(Entitlements.SKU_PRO_PASS), "Verified PURCHASED grants SKU_PRO_PASS");
        require(okRes.tokensToAcknowledge().size() == 1 && "tok-pro-new".equals(okRes.tokensToAcknowledge().get(0)),
                "Verified unacknowledged token queued for post-grant acknowledge");
        System.out.println("PASS PurchaseReconciler verify -> grant -> acknowledge state machine");
    }

    private static void verifyCompanionOnlyBillingBoundary() throws IOException {
        String serviceSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/JourneyWallpaperService.java"),
                StandardCharsets.UTF_8);
        String platformSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/AndroidJourneyPlatform.java"),
                StandardCharsets.UTF_8);
        String grantStoreSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/GrantStore.java"),
                StandardCharsets.UTF_8);
        String billingSrc = Files.readString(
                resolveFile("android/src/main/java/com/sprocky/longwayhome/PlayBillingBridge.java"),
                StandardCharsets.UTF_8);

        require(!serviceSrc.contains("BillingClient") && !serviceSrc.contains("PlayBillingBridge"),
                "WallpaperService must never instantiate or call BillingClient");
        require(!platformSrc.contains("BillingClient") && platformSrc.contains("GrantStore.readGrants"),
                "AndroidJourneyPlatform must read GrantStore strictly read-only without BillingClient");
        require(grantStoreSrc.contains("Grants.STORE_NAME"),
                "GrantStore must target canonical lwh_grants_v1 store");
        require(billingSrc.contains("PurchaseReconciler.reconcile") && billingSrc.contains("acknowledgePurchase"),
                "PlayBillingBridge must use PurchaseReconciler verify -> grant -> acknowledge in companion app");
        System.out.println("PASS Companion-only Play Billing boundary enforced");
    }
}
