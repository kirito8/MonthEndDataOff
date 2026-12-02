package com.yaozheng.monthendataoff;

import android.app.Activity;
import android.app.AlarmManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQUEST_EXACT_ALARM = 3101;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;
    private boolean busy;

    private TextView tvNextRun;
    private TextView tvScheduleHint;
    private TextView tvLastAction;
    private TextView tvExactAlarm;
    private TextView tvRoot;
    private TextView tvResultLabel;
    private TextView tvResult;
    private Button btnDisableNow;
    private Button btnEnableNow;
    private Button btnDebugOneMinute;
    private Button btnExactAlarm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        executor = Executors.newSingleThreadExecutor();
        bindViews();

        btnDisableNow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runRootAction(false);
            }
        });
        btnEnableNow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runRootAction(true);
            }
        });
        btnDebugOneMinute.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                scheduleDebugOneMinute();
            }
        });
        btnExactAlarm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestExactAlarmPermission();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.scheduleNext(this);
        refreshUi();
    }

    @Override
    protected void onDestroy() {
        if (executor != null) {
            executor.shutdownNow();
        }
        super.onDestroy();
    }

    private void bindViews() {
        tvNextRun = (TextView) findViewById(R.id.tvNextRun);
        tvScheduleHint = (TextView) findViewById(R.id.tvScheduleHint);
        tvLastAction = (TextView) findViewById(R.id.tvLastAction);
        tvExactAlarm = (TextView) findViewById(R.id.tvExactAlarm);
        tvRoot = (TextView) findViewById(R.id.tvRoot);
        tvResultLabel = (TextView) findViewById(R.id.tvResultLabel);
        tvResult = (TextView) findViewById(R.id.tvResult);
        btnDisableNow = (Button) findViewById(R.id.btnDisableNow);
        btnEnableNow = (Button) findViewById(R.id.btnEnableNow);
        btnDebugOneMinute = (Button) findViewById(R.id.btnDebugOneMinute);
        btnExactAlarm = (Button) findViewById(R.id.btnExactAlarm);
    }

    private void refreshUi() {
        updateSchedule();
        updateExactAlarm();
        updateRootStatus();
        updateLastAction();
    }

    private void updateSchedule() {
        long nextRun = AppState.getNextRun(this);
        if (nextRun <= 0L) {
            nextRun = Scheduler.scheduleNext(this);
        }
        tvNextRun.setText(AppState.formatDateTime(nextRun));

        boolean exact = AppState.isNextRunExact(this);
        tvScheduleHint.setText(exact
                ? R.string.next_run_hint_exact
                : R.string.next_run_hint_inexact);
        tvScheduleHint.setTextColor(color(exact ? R.color.muted : R.color.amber));
    }

    private void updateExactAlarm() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            tvExactAlarm.setText(R.string.exact_alarm_granted);
            tvExactAlarm.setTextColor(color(R.color.green));
            btnExactAlarm.setVisibility(View.GONE);
            return;
        }

        AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
        boolean granted = alarmManager != null && alarmManager.canScheduleExactAlarms();
        tvExactAlarm.setText(granted
                ? R.string.exact_alarm_granted
                : R.string.exact_alarm_missing);
        tvExactAlarm.setTextColor(color(granted ? R.color.green : R.color.amber));
        btnExactAlarm.setVisibility(granted ? View.GONE : View.VISIBLE);
    }

    private void updateRootStatus() {
        boolean verified = AppState.isRootVerified(this);
        tvRoot.setText(verified ? R.string.root_verified : R.string.root_unknown);
        tvRoot.setTextColor(color(verified ? R.color.green : R.color.amber));
    }

    private void updateLastAction() {
        AppState.LastAction last = AppState.getLastAction(this);
        if (last.time <= 0L) {
            tvLastAction.setText(R.string.last_action_empty);
            tvLastAction.setTextColor(color(R.color.muted));
            return;
        }

        StringBuilder text = new StringBuilder();
        text.append(lastActionSource(last.source))
                .append(" · ")
                .append(AppState.formatShortDateTime(last.time))
                .append(" · ")
                .append(getString(last.success ? R.string.action_success : R.string.action_failure));
        if (last.mobileDataState != null && !last.mobileDataState.isEmpty()) {
            text.append(" · mobile_data=").append(last.mobileDataState);
        }
        tvLastAction.setText(text.toString());
        tvLastAction.setTextColor(color(last.success ? R.color.green : R.color.danger));
    }

    private String lastActionSource(String source) {
        if (AppState.SOURCE_AUTO.equals(source)) {
            return getString(R.string.auto_source);
        }
        if (AppState.SOURCE_MANUAL.equals(source)) {
            return getString(R.string.manual_source);
        }
        if (AppState.SOURCE_DEBUG.equals(source)) {
            return getString(R.string.debug_source);
        }
        return source == null || source.isEmpty() ? "--" : source;
    }

    private void requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQUEST_EXACT_ALARM);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, R.string.permission_unavailable, Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, R.string.permission_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EXACT_ALARM) {
            Scheduler.scheduleNext(this);
            refreshUi();
        }
    }

    private void runRootAction(final boolean enable) {
        if (busy) {
            return;
        }
        busy = true;
        setButtonsEnabled(false);
        showResult(getString(enable ? R.string.working_enable : R.string.working_disable));

        executor.execute(new Runnable() {
            @Override
            public void run() {
                final DataController.Result result;
                try {
                    result = DataController.setMobileData(
                            getApplicationContext(),
                            enable,
                            AppState.SOURCE_MANUAL);
                } catch (Throwable error) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) {
                                return;
                            }
                            busy = false;
                            setButtonsEnabled(true);
                            showResult("执行异常:\n" + error);
                            updateRootStatus();
                            Toast.makeText(
                                    MainActivity.this,
                                    R.string.action_failed,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        busy = false;
                        setButtonsEnabled(true);
                        showResult(result.detail);
                        updateRootStatus();
                        updateLastAction();
                        int toast = result.success
                                ? (enable
                                        ? R.string.action_success_enable
                                        : R.string.action_success_disable)
                                : R.string.action_failed;
                        Toast.makeText(MainActivity.this, toast, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void scheduleDebugOneMinute() {
        if (!Scheduler.canScheduleExactAlarms(this)) {
            Toast.makeText(this, R.string.debug_needs_exact, Toast.LENGTH_LONG).show();
            requestExactAlarmPermission();
            return;
        }

        long triggerAt = Scheduler.scheduleDebugInOneMinute(this);
        if (triggerAt <= 0L) {
            Toast.makeText(this, R.string.debug_schedule_failed, Toast.LENGTH_LONG).show();
            return;
        }

        String message = getString(
                R.string.debug_scheduled,
                AppState.formatClockTime(triggerAt));
        showResult(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void setButtonsEnabled(boolean enabled) {
        btnDisableNow.setEnabled(enabled);
        btnEnableNow.setEnabled(enabled);
        btnDebugOneMinute.setEnabled(enabled);
        btnDisableNow.setAlpha(enabled ? 1.0f : 0.65f);
        btnEnableNow.setAlpha(enabled ? 1.0f : 0.65f);
        btnDebugOneMinute.setAlpha(enabled ? 1.0f : 0.65f);
    }

    private void showResult(String text) {
        tvResultLabel.setVisibility(View.VISIBLE);
        tvResult.setVisibility(View.VISIBLE);
        tvResult.setText(text == null || text.trim().isEmpty() ? "(no output)" : text);
    }

    private int color(int colorRes) {
        return getResources().getColor(colorRes, getTheme());
    }
}
