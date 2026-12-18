package com.sprocky.longwayhome;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.sprocky.longwayhome.core.ContentTier;
import com.sprocky.longwayhome.core.Entitlements;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.PurchaseReconciler;
import com.sprocky.longwayhome.core.Trial;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Companion-only Google Play Billing adapter implementing
 * {@code verify -> grant -> acknowledge} into {@link GrantStore} ({@code lwh_grants_v1}).
 *
 * <p>{@code WallpaperService} never opens {@link BillingClient}; it reads verified grants
 * strictly read-only from {@link GrantStore}.
 */
final class PlayBillingBridge {
    static final boolean PREVIEW_UNLOCK_ALL = BuildConfig.PREVIEW_UNLOCK_ALL;

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private BillingClient billingClient;
    private boolean connecting;
    private final List<Runnable> pendingReadyActions = new ArrayList<>();
    private Runnable activeUpdateCallback;

    private final PurchasesUpdatedListener purchasesUpdatedListener = (billingResult, purchases) -> {
        if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
            applyVerifiedPurchases(true, purchases, null);
        } else if (billingResult.getResponseCode() != BillingClient.BillingResponseCode.USER_CANCELED) {
            postToast("Play Billing error: " + billingResult.getDebugMessage(), Toast.LENGTH_LONG);
        }
    };

    PlayBillingBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    Grants grants() {
        return GrantStore.readGrants(this.context, PREVIEW_UNLOCK_ALL, Trial.NONE);
    }

    boolean isProPass() {
        return grants().hasPro();
    }

    String starterCity() {
        return grants().starterCity();
    }

    boolean isCityUnlocked(String cityId) {
        return Entitlements.canEnterCity(cityId, grants());
    }

    ContentTier cityContentTier(String cityId) {
        return Entitlements.cityContentTier(cityId, grants());
    }

    boolean isCarUnlocked(int carModel) {
        return Entitlements.isCarAllowed(carModel, grants(), System.currentTimeMillis());
    }

    String tierSummary() {
        return Entitlements.tierSummary(grants());
    }

    void reconcileQuietly(Runnable onUpdated) {
        if (PREVIEW_UNLOCK_ALL) {
            if (onUpdated != null) {
                onUpdated.run();
            }
            return;
        }
        withConnectedClient(
                () -> queryPurchasesInternal(null, onUpdated),
                () -> {
                    if (onUpdated != null) {
                        this.mainHandler.post(onUpdated);
                    }
                }
        );
    }

    void launchProUpgrade(Activity activity, Runnable onUpdated) {
        launchSkuPurchase(activity, Entitlements.SKU_PRO_PASS, onUpdated);
    }

    void launchCityPackUpgrade(Activity activity, String cityId, Runnable onUpdated) {
        String sku = Entitlements.skuForCity(cityId);
        if (sku.isEmpty()) {
            sku = Entitlements.SKU_PRO_PASS;
        }
        launchSkuPurchase(activity, sku, onUpdated);
    }

    private void launchSkuPurchase(Activity activity, String sku, Runnable onUpdated) {
        this.activeUpdateCallback = onUpdated;
        if (PREVIEW_UNLOCK_ALL) {
            Grants current = grants();
            Set<String> updated = new HashSet<>(current.verifiedSkus());
            boolean granted;
            if (updated.contains(sku)) {
                updated.remove(sku);
                granted = false;
            } else {
                updated.add(sku);
                granted = true;
            }
            GrantStore.writeVerifiedGrants(this.context, updated, System.currentTimeMillis());
            Toast.makeText(
                    activity,
                    granted
                            ? "Preview SKU activated locally (" + sku + ")."
                            : "Preview SKU toggled off (" + sku + ").",
                    Toast.LENGTH_LONG
            ).show();
            if (onUpdated != null) {
                onUpdated.run();
            }
            return;
        }

        withConnectedClient(
                () -> queryAndLaunchProduct(activity, sku),
                () -> postToast(
                        "Google Play Billing unavailable on this device. Connect to Play Store and try again.",
                        Toast.LENGTH_LONG
                )
        );
    }

    void restorePurchases(Activity activity, Runnable onUpdated) {
        this.activeUpdateCallback = onUpdated;
        if (PREVIEW_UNLOCK_ALL) {
            Toast.makeText(activity, tierSummary(), Toast.LENGTH_SHORT).show();
            if (onUpdated != null) {
                onUpdated.run();
            }
            return;
        }
        withConnectedClient(
                () -> queryPurchasesInternal(activity, onUpdated),
                () -> postToast("Could not connect to Google Play Billing; existing grants preserved.", Toast.LENGTH_SHORT)
        );
    }

    void close() {
        this.pendingReadyActions.clear();
        this.activeUpdateCallback = null;
        if (this.billingClient != null) {
            try {
                this.billingClient.endConnection();
            } catch (RuntimeException ignored) {
            }
            this.billingClient = null;
        }
        this.connecting = false;
    }

    private void withConnectedClient(Runnable onReady, Runnable onUnavailable) {
        if (this.billingClient == null) {
            PendingPurchasesParams pendingParams = PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build();
            this.billingClient = BillingClient.newBuilder(this.context)
                    .setListener(this.purchasesUpdatedListener)
                    .enablePendingPurchases(pendingParams)
                    .build();
        }
        if (this.billingClient.isReady()) {
            onReady.run();
            return;
        }
        this.pendingReadyActions.add(onReady);
        if (this.connecting) {
            return;
        }
        this.connecting = true;
        this.billingClient.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult billingResult) {
                PlayBillingBridge.this.connecting = false;
                List<Runnable> queued = new ArrayList<>(PlayBillingBridge.this.pendingReadyActions);
                PlayBillingBridge.this.pendingReadyActions.clear();
                if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    for (Runnable action : queued) {
                        action.run();
                    }
                } else if (onUnavailable != null) {
                    onUnavailable.run();
                }
            }

            @Override
            public void onBillingServiceDisconnected() {
                PlayBillingBridge.this.connecting = false;
            }
        });
    }

    private void queryPurchasesInternal(Activity toastActivity, Runnable onUpdated) {
        if (this.billingClient == null || !this.billingClient.isReady()) {
            if (toastActivity != null) {
                postToast("Google Play Billing not ready.", Toast.LENGTH_SHORT);
            }
            return;
        }
        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build();
        this.billingClient.queryPurchasesAsync(params, (billingResult, purchases) -> {
            boolean ok = billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK;
            PurchaseReconciler.ReconciliationResult result = applyVerifiedPurchases(ok, purchases, onUpdated);
            if (toastActivity != null) {
                postToast(ok ? tierSummary() : result.summary(), Toast.LENGTH_SHORT);
            }
        });
    }

    private void queryAndLaunchProduct(Activity activity, String sku) {
        if (this.billingClient == null || !this.billingClient.isReady()) {
            return;
        }
        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
                .setProductId(sku)
                .setProductType(BillingClient.ProductType.INAPP)
                .build();
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(product))
                .build();
        this.billingClient.queryProductDetailsAsync(params, (billingResult, detailsList) -> {
            if (billingResult.getResponseCode() != BillingClient.BillingResponseCode.OK
                    || detailsList == null
                    || detailsList.isEmpty()) {
                postToast("Product " + sku + " unavailable on Play Console.", Toast.LENGTH_LONG);
                return;
            }
            ProductDetails details = detailsList.get(0);
            BillingFlowParams.ProductDetailsParams pdp = BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(details)
                    .build();
            BillingFlowParams flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(Collections.singletonList(pdp))
                    .build();
            this.mainHandler.post(() -> {
                if (!activity.isFinishing() && this.billingClient != null) {
                    this.billingClient.launchBillingFlow(activity, flowParams);
                }
            });
        });
    }

    private PurchaseReconciler.ReconciliationResult applyVerifiedPurchases(
            boolean querySucceeded,
            List<Purchase> purchases,
            Runnable explicitCallback
    ) {
        List<PurchaseReconciler.PurchaseRecord> records = toRecords(purchases);
        Grants current = grants();
        PurchaseReconciler.ReconciliationResult result = PurchaseReconciler.reconcile(current, querySucceeded, records);
        if (result.querySucceeded()) {
            GrantStore.writeVerifiedGrants(this.context, result.verifiedSkus(), System.currentTimeMillis());
            acknowledgePendingTokens(result.tokensToAcknowledge());
        }
        Runnable cb = explicitCallback != null ? explicitCallback : this.activeUpdateCallback;
        if (cb != null) {
            this.mainHandler.post(cb);
        }
        return result;
    }

    private void acknowledgePendingTokens(List<String> tokens) {
        if (tokens == null || tokens.isEmpty() || this.billingClient == null || !this.billingClient.isReady()) {
            return;
        }
        for (String token : tokens) {
            if (token != null && !token.isEmpty()) {
                AcknowledgePurchaseParams params = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(token)
                        .build();
                this.billingClient.acknowledgePurchase(params, billingResult -> {
                });
            }
        }
    }

    private static List<PurchaseReconciler.PurchaseRecord> toRecords(List<Purchase> purchases) {
        if (purchases == null || purchases.isEmpty()) {
            return Collections.emptyList();
        }
        List<PurchaseReconciler.PurchaseRecord> out = new ArrayList<>();
        for (Purchase purchase : purchases) {
            if (purchase == null) {
                continue;
            }
            PurchaseReconciler.PurchaseState state;
            if (purchase.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                state = PurchaseReconciler.PurchaseState.PURCHASED;
            } else if (purchase.getPurchaseState() == Purchase.PurchaseState.PENDING) {
                state = PurchaseReconciler.PurchaseState.PENDING;
            } else {
                state = PurchaseReconciler.PurchaseState.UNSPECIFIED;
            }
            boolean verified = verifyLocalPurchase(purchase);
            for (String productId : purchase.getProducts()) {
                out.add(new PurchaseReconciler.PurchaseRecord(
                        productId,
                        purchase.getPurchaseToken(),
                        state,
                        purchase.isAcknowledged(),
                        verified
                ));
            }
        }
        return out;
    }

    private static boolean verifyLocalPurchase(Purchase purchase) {
        return purchase != null
                && purchase.getPurchaseToken() != null
                && !purchase.getPurchaseToken().isEmpty()
                && !purchase.getProducts().isEmpty()
                && purchase.getOriginalJson() != null
                && !purchase.getOriginalJson().isEmpty();
    }

    private void postToast(String message, int duration) {
        this.mainHandler.post(() -> Toast.makeText(this.context, message, duration).show());
    }
}
