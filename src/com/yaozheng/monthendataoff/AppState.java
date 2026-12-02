package com.yaozheng.monthendataoff;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class AppState {

    public static final String SOURCE_MANUAL = "manual";
    public static final String SOURCE_AUTO = "auto";
    public static final String SOURCE_DEBUG = "debug";

    private static final String PREFS = "month_end_data_off";
    private static final String KEY_NEXT_RUN = "next_run";
    private static final String KEY_NEXT_EXACT = "next_exact";
    private static final String KEY_ROOT_VERIFIED = "root_verified";
    private static final String KEY_LAST_TIME = "last_time";
    private static final String KEY_LAST_SOURCE = "last_source";
    private static final String KEY_LAST_SUCCESS = "last_success";
    private static final String KEY_LAST_EXIT_CODE = "last_exit_code";
    private static final String KEY_LAST_MOBILE_DATA = "last_mobile_data";
    private static final String KEY_LAST_DETAIL = "last_detail";
    private static final int MAX_DETAIL_LENGTH = 6000;

    private AppState() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void setNextRun(Context context, long triggerAtMillis, boolean exact) {
        prefs(context).edit()
                .putLong(KEY_NEXT_RUN, triggerAtMillis)
                .putBoolean(KEY_NEXT_EXACT, exact)
                .apply();
    }

    public static long getNextRun(Context context) {
        return prefs(context).getLong(KEY_NEXT_RUN, 0L);
    }

    public static boolean isNextRunExact(Context context) {
        return prefs(context).getBoolean(KEY_NEXT_EXACT, false);
    }

    public static void setRootVerified(Context context) {
        prefs(context).edit().putBoolean(KEY_ROOT_VERIFIED, true).apply();
    }

    public static boolean isRootVerified(Context context) {
        return prefs(context).getBoolean(KEY_ROOT_VERIFIED, false);
    }

    public static void recordAction(
            Context context,
            String source,
            boolean success,
            int exitCode,
            String mobileDataState,
            String detail) {
        String safeDetail = detail == null ? "" : detail;
        if (safeDetail.length() > MAX_DETAIL_LENGTH) {
            safeDetail = safeDetail.substring(safeDetail.length() - MAX_DETAIL_LENGTH);
        }
        prefs(context).edit()
                .putLong(KEY_LAST_TIME, System.currentTimeMillis())
                .putString(KEY_LAST_SOURCE, source)
                .putBoolean(KEY_LAST_SUCCESS, success)
                .putInt(KEY_LAST_EXIT_CODE, exitCode)
                .putString(KEY_LAST_MOBILE_DATA, mobileDataState == null ? "" : mobileDataState)
                .putString(KEY_LAST_DETAIL, safeDetail)
                .apply();
    }

    public static LastAction getLastAction(Context context) {
        SharedPreferences p = prefs(context);
        return new LastAction(
                p.getLong(KEY_LAST_TIME, 0L),
                p.getString(KEY_LAST_SOURCE, ""),
                p.getBoolean(KEY_LAST_SUCCESS, false),
                p.getInt(KEY_LAST_EXIT_CODE, Integer.MIN_VALUE),
                p.getString(KEY_LAST_MOBILE_DATA, ""),
                p.getString(KEY_LAST_DETAIL, ""));
    }

    public static String formatDateTime(long millis) {
        if (millis <= 0L) {
            return "--";
        }
        return new SimpleDateFormat("yyyy年M月d日 EEEE HH:mm", Locale.CHINA)
                .format(new Date(millis));
    }

    public static String formatShortDateTime(long millis) {
        if (millis <= 0L) {
            return "--";
        }
        return new SimpleDateFormat("M月d日 HH:mm:ss", Locale.CHINA)
                .format(new Date(millis));
    }

    public static String formatClockTime(long millis) {
        return new SimpleDateFormat("HH:mm:ss", Locale.CHINA)
                .format(new Date(millis));
    }

    public static final class LastAction {
        public final long time;
        public final String source;
        public final boolean success;
        public final int exitCode;
        public final String mobileDataState;
        public final String detail;

        LastAction(
                long time,
                String source,
                boolean success,
                int exitCode,
                String mobileDataState,
                String detail) {
            this.time = time;
            this.source = source;
            this.success = success;
            this.exitCode = exitCode;
            this.mobileDataState = mobileDataState;
            this.detail = detail;
        }
    }
}
