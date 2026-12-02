package com.yaozheng.monthendataoff;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.util.Log;

public class AlarmReceiver extends BroadcastReceiver {

    private static final String TAG = "MonthEndDataOff";

    @Override
    public void onReceive(final Context context, Intent intent) {
        final String action = intent == null ? null : intent.getAction();
        final boolean isDebug = Scheduler.ACTION_DEBUG_DISABLE.equals(action);
        if (!isDebug && !Scheduler.ACTION_AUTO_DISABLE.equals(action)) {
            Scheduler.scheduleNext(context);
            return;
        }

        final long debugTriggerAt = intent == null
                ? 0L
                : intent.getLongExtra(Scheduler.EXTRA_DEBUG_TRIGGER_AT, 0L);
        final Context appContext = context.getApplicationContext();
        final PendingResult pendingResult = goAsync();
        final PowerManager.WakeLock wakeLock = acquireWakeLock(appContext);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (isDebug) {
                        long now = System.currentTimeMillis();
                        if (debugTriggerAt > 0L
                                && now >= debugTriggerAt - 1000L
                                && now <= debugTriggerAt + 300_000L) {
                            DataController.setMobileData(
                                    appContext,
                                    false,
                                    AppState.SOURCE_DEBUG);
                        } else {
                            Log.w(TAG, "Debug alarm outside its test window; skipped");
                        }
                    } else if (MonthEndCalculator.isLastDayEvening(
                            java.util.Calendar.getInstance())) {
                        DataController.setMobileData(
                                appContext,
                                false,
                                AppState.SOURCE_AUTO);
                    } else {
                        Log.w(TAG, "Alarm arrived outside the expected month-end window; skipped");
                    }
                } catch (Throwable error) {
                    Log.e(TAG, "Automatic data disable failed", error);
                } finally {
                    Scheduler.scheduleNext(appContext);
                    if (wakeLock != null && wakeLock.isHeld()) {
                        wakeLock.release();
                    }
                    pendingResult.finish();
                }
            }
        }, "MonthEndDataOff-auto-disable").start();
    }

    private PowerManager.WakeLock acquireWakeLock(Context context) {
        try {
            PowerManager powerManager =
                    (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (powerManager == null) {
                return null;
            }
            PowerManager.WakeLock wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "MonthEndDataOff:auto-disable");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(90_000L);
            return wakeLock;
        } catch (Throwable error) {
            Log.w(TAG, "Could not acquire wake lock", error);
            return null;
        }
    }
}
