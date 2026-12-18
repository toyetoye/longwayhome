package com.sprocky.longwayhome;

import android.content.Context;
import android.content.SharedPreferences;
import com.sprocky.longwayhome.core.Grants;
import com.sprocky.longwayhome.core.OwnerState;
import com.sprocky.longwayhome.core.Trial;
import com.sprocky.longwayhome.core.TrialPolicy;

/**
 * Companion & wallpaper shared trial state persisted strictly inside
 * {@code lwh_trial_v1} — completely isolated from commercial billing grant stores.
 */
final class TrialStore {
    static final String STORE_NAME = "lwh_trial_v1";
    private static final String KEY_CAR_MODEL = "trial_car_model";
    private static final String KEY_STARTED_MS = "trial_started_ms";
    private static final String KEY_EXPIRES_MS = "trial_expires_ms";
    private static final String KEY_HIGH_WATER_MS = "trial_high_water_ms";
    private static final String KEY_REVISION = "trial_revision";

    private TrialStore() {
    }

    static Trial readAndAdvance(Context context, long nowEpochMs) {
        if (context == null) {
            return Trial.NONE;
        }
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(STORE_NAME, 0);
        int carModel = prefs.getInt(KEY_CAR_MODEL, -1);
        long started = prefs.getLong(KEY_STARTED_MS, 0L);
        long expires = prefs.getLong(KEY_EXPIRES_MS, 0L);
        long highWater = prefs.getLong(KEY_HIGH_WATER_MS, 0L);
        if (carModel < 0) {
            return Trial.NONE;
        }
        Trial raw = new Trial(carModel, started, expires, highWater);
        TrialPolicy.Evaluation eval = TrialPolicy.evaluate(raw, nowEpochMs);
        Trial next = eval.updatedTrial();
        if (next.highWaterEpochMs() > highWater) {
            prefs.edit().putLong(KEY_HIGH_WATER_MS, next.highWaterEpochMs()).apply();
        }
        return next;
    }

    static int revision(Context context) {
        if (context == null) {
            return 0;
        }
        return context.getApplicationContext().getSharedPreferences(STORE_NAME, 0).getInt(KEY_REVISION, 0);
    }

    static Trial activateFromCompanion(Context context, int carModel, Grants currentGrants, long nowEpochMs) {
        if (context == null) {
            return Trial.NONE;
        }
        Trial created = TrialPolicy.startTrial(carModel, nowEpochMs, currentGrants);
        if (created == Trial.NONE) {
            return Trial.NONE;
        }
        Context app = context.getApplicationContext();
        SharedPreferences trialPrefs = app.getSharedPreferences(STORE_NAME, 0);
        int nextRev = trialPrefs.getInt(KEY_REVISION, 0) + 1;
        trialPrefs.edit()
                .putInt(KEY_CAR_MODEL, created.carModel())
                .putLong(KEY_STARTED_MS, created.startedEpochMs())
                .putLong(KEY_EXPIRES_MS, created.expiresEpochMs())
                .putLong(KEY_HIGH_WATER_MS, created.highWaterEpochMs())
                .putInt(KEY_REVISION, nextRev)
                .commit();

        // Nudge settings owner_state_v1 cleanly so wallpaper notices without polling journey_progress.
        SharedPreferences settings = app.getSharedPreferences(AndroidJourneyPlatform.PREFERENCES, 0);
        OwnerState updatedOwner = AndroidJourneyPlatform.loadRequestedOwnerState(settings)
                .toBuilder()
                .carModel(created.carModel())
                .trialRevision(nextRev)
                .build();
        settings.edit()
                .putInt("car_model", created.carModel())
                .putString("owner_state_v1", updatedOwner.toJson())
                .apply();
        return created;
    }
}
