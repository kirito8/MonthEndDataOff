package com.yaozheng.monthendataoff;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.util.Calendar;

public final class Scheduler {

    public static final String ACTION_AUTO_DISABLE =
            "com.yaozheng.monthendataoff.action.AUTO_DISABLE";
    public static final String ACTION_DEBUG_DISABLE =
            "com.yaozheng.monthendataoff.action.DEBUG_DISABLE";
    public static final String EXTRA_DEBUG_TRIGGER_AT = "debug_trigger_at";
    private static final String TAG = "MonthEndDataOff";
    private static final int REQUEST_CODE = 2350;
    private static final int DEBUG_REQUEST_CODE = 2351;
    private static final long DEBUG_DELAY_MILLIS = 60_000L;

    private Scheduler() {
    }

    public static long scheduleNext(Context context) {
        Calendar next = MonthEndCalculator.nextTrigger(Calendar.getInstance());
        long triggerAtMillis = next.getTimeInMillis();

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            Log.e(TAG, "AlarmManager unavailable");
            return triggerAtMillis;
        }

        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(ACTION_AUTO_DISABLE);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        boolean exact = canScheduleExactAlarms(alarmManager);
        boolean scheduled = false;
        try {
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent);
            } else {
                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent);
            }
            scheduled = true;
        } catch (SecurityException error) {
            Log.w(TAG, "Exact alarm denied, falling back to inexact", error);
            exact = false;
            try {
                alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent);
                scheduled = true;
            } catch (RuntimeException fallbackError) {
                Log.e(TAG, "Could not schedule inexact alarm", fallbackError);
            }
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not schedule alarm", error);
        }

        if (scheduled) {
            AppState.setNextRun(context, triggerAtMillis, exact);
        }
        Log.i(TAG, "Next run " + (scheduled ? "scheduled" : "not scheduled")
                + " at " + next.getTime() + " exact=" + exact);
        return triggerAtMillis;
    }

    public static long scheduleDebugInOneMinute(Context context) {
        if (!canScheduleExactAlarms(context)) {
            return -1L;
        }

        final long triggerAtMillis = System.currentTimeMillis() + DEBUG_DELAY_MILLIS;
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return -1L;
        }

        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(ACTION_DEBUG_DISABLE);
        intent.putExtra(EXTRA_DEBUG_TRIGGER_AT, triggerAtMillis);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                DEBUG_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        try {
            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent);
            Log.i(TAG, "Debug auto-disable scheduled at " + triggerAtMillis);
            return triggerAtMillis;
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not schedule debug alarm", error);
            return -1L;
        }
    }

    public static boolean canScheduleExactAlarms(Context context) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return alarmManager != null && canScheduleExactAlarms(alarmManager);
    }

    private static boolean canScheduleExactAlarms(AlarmManager alarmManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return alarmManager.canScheduleExactAlarms();
        }
        return true;
    }
}
