package com.yaozheng.monthendataoff;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class RootShell {

    private static final String TAG = "MonthEndDataOff";
    private static final String[] SU_CANDIDATES = new String[]{
            "su",
            "/system/bin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/ksu/bin/su"
    };

    private RootShell() {
    }

    public static Result runAsRoot(String command, int timeoutSeconds) {
        IOException lastError = null;

        for (String suPath : SU_CANDIDATES) {
            try {
                return runWithSu(suPath, command, timeoutSeconds);
            } catch (IOException error) {
                lastError = error;
                Log.w(TAG, "Could not start " + suPath + ": " + error.getMessage());
            } catch (SecurityException error) {
                lastError = new IOException("权限不足: " + suPath, error);
                Log.w(TAG, "Could not start " + suPath, error);
            }
        }

        String message = lastError == null
                ? "没有可用的 su 可执行文件"
                : "无法启动 su: " + lastError.getMessage();
        return new Result(false, -1, message, "", false);
    }

    private static Result runWithSu(
            final String suPath,
            String command,
            final int timeoutSeconds) throws IOException {
        final Process process = new ProcessBuilder(suPath, "-c", command)
                .redirectErrorStream(true)
                .start();

        try {
            process.getOutputStream().close();
        } catch (IOException ignored) {
        }

        final ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buffer = new byte[4096];
                int count;
                try {
                    InputStream input = process.getInputStream();
                    while ((count = input.read(buffer)) != -1) {
                        outputBuffer.write(buffer, 0, count);
                    }
                } catch (IOException error) {
                    Log.w(TAG, "Error while reading su output", error);
                }
            }
        }, "MonthEndDataOff-su-reader");
        reader.setDaemon(true);
        reader.start();

        final boolean[] timedOut = new boolean[]{false};
        final boolean[] finished = new boolean[]{false};
        Thread watchdog = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(timeoutSeconds * 1000L);
                    synchronized (finished) {
                        if (!finished[0]) {
                            timedOut[0] = true;
                            process.destroy();
                        }
                    }
                } catch (InterruptedException ignored) {
                }
            }
        }, "MonthEndDataOff-su-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();

        int exitCode;
        try {
            exitCode = process.waitFor();
            synchronized (finished) {
                finished[0] = true;
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            process.destroy();
            watchdog.interrupt();
            return new Result(false, -3, "等待 root 命令时被中断", "", false);
        }

        watchdog.interrupt();
        try {
            reader.join(2000L);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }

        String output = new String(
                outputBuffer.toByteArray(),
                StandardCharsets.UTF_8);

        if (timedOut[0]) {
            return new Result(
                    true,
                    -2,
                    output + "\nroot 命令执行超时（" + timeoutSeconds + " 秒）",
                    suPath,
                    true);
        }

        return new Result(true, exitCode, output, suPath, false);
    }

    public static final class Result {
        public final boolean launched;
        public final int exitCode;
        public final String output;
        public final String suPath;
        public final boolean timedOut;

        Result(boolean launched, int exitCode, String output, String suPath, boolean timedOut) {
            this.launched = launched;
            this.exitCode = exitCode;
            this.output = output == null ? "" : output;
            this.suPath = suPath == null ? "" : suPath;
            this.timedOut = timedOut;
        }
    }
}
