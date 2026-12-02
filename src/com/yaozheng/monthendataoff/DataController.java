package com.yaozheng.monthendataoff;

import android.content.Context;
import android.util.Log;

public final class DataController {

    private static final String TAG = "MonthEndDataOff";
    private static final String SVC_EXIT_MARKER = "__MONTHEND_SVC_EXIT__=";
    private static final String MOBILE_DATA_MARKER = "__MONTHEND_MOBILE_DATA__=";

    private DataController() {
    }

    public static Result setMobileData(Context context, boolean enabled, String source) {
        String action = enabled ? "enable" : "disable";
        String command = "svc data " + action
                + "; rc=$?"
                + "; state=$(settings get global mobile_data 2>/dev/null)"
                + "; echo \"" + SVC_EXIT_MARKER + "$rc\""
                + "; echo \"" + MOBILE_DATA_MARKER + "$state\""
                + "; exit $rc";

        int timeoutSeconds = AppState.SOURCE_AUTO.equals(source) ? 30 : 60;
        RootShell.Result shell = RootShell.runAsRoot(command, timeoutSeconds);

        int svcExit = readMarkerInt(shell.output, SVC_EXIT_MARKER, Integer.MIN_VALUE);
        String mobileDataState = readMarkerText(shell.output, MOBILE_DATA_MARKER);
        boolean rootShellRan = shell.launched && svcExit != Integer.MIN_VALUE;
        if (rootShellRan) {
            AppState.setRootVerified(context);
        }

        boolean success = rootShellRan && svcExit == 0;
        String detail = buildDetail(action, shell, svcExit, mobileDataState);
        AppState.recordAction(
                context,
                source,
                success,
                success ? 0 : shell.exitCode,
                mobileDataState,
                detail);

        Log.i(TAG, "svc data " + action + " success=" + success
                + " exit=" + shell.exitCode + " output=" + shell.output);

        return new Result(success, rootShellRan, mobileDataState, detail);
    }

    private static String buildDetail(
            String action,
            RootShell.Result shell,
            int svcExit,
            String mobileDataState) {
        StringBuilder builder = new StringBuilder();
        builder.append("$ su -c \"svc data ").append(action).append("\"\n");
        builder.append("su path: ").append(shell.suPath.isEmpty() ? "(not found)" : shell.suPath)
                .append('\n');
        builder.append("su exit: ").append(shell.exitCode).append('\n');
        if (svcExit != Integer.MIN_VALUE) {
            builder.append("svc exit: ").append(svcExit).append('\n');
        }
        if (mobileDataState != null && !mobileDataState.isEmpty()) {
            builder.append("mobile_data: ").append(mobileDataState).append('\n');
        }
        if (!shell.output.isEmpty()) {
            builder.append("--- output ---\n").append(shell.output.trim());
        }
        return builder.toString().trim();
    }

    private static int readMarkerInt(String output, String marker, int fallback) {
        String value = readMarkerText(output, marker);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static String readMarkerText(String output, String marker) {
        int start = output.indexOf(marker);
        if (start < 0) {
            return null;
        }
        start += marker.length();
        int end = output.indexOf('\n', start);
        if (end < 0) {
            end = output.length();
        }
        return output.substring(start, end).trim();
    }

    public static final class Result {
        public final boolean success;
        public final boolean rootVerified;
        public final String mobileDataState;
        public final String detail;

        Result(boolean success, boolean rootVerified, String mobileDataState, String detail) {
            this.success = success;
            this.rootVerified = rootVerified;
            this.mobileDataState = mobileDataState;
            this.detail = detail;
        }
    }
}
