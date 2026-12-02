package com.yaozheng.monthendataoff;

import java.util.Calendar;

public final class MonthEndCalculator {

    private MonthEndCalculator() {
    }

    public static Calendar nextTrigger(Calendar now) {
        Calendar currentMonth = triggerForMonth(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH));
        if (currentMonth.after(now)) {
            return currentMonth;
        }

        Calendar nextMonth = (Calendar) now.clone();
        nextMonth.set(Calendar.DAY_OF_MONTH, 1);
        nextMonth.set(Calendar.HOUR_OF_DAY, 0);
        nextMonth.set(Calendar.MINUTE, 0);
        nextMonth.set(Calendar.SECOND, 0);
        nextMonth.set(Calendar.MILLISECOND, 0);
        nextMonth.add(Calendar.MONTH, 1);

        return triggerForMonth(
                nextMonth.get(Calendar.YEAR),
                nextMonth.get(Calendar.MONTH));
    }

    public static Calendar triggerForMonth(int year, int month) {
        Calendar result = Calendar.getInstance();
        result.clear();
        result.set(Calendar.YEAR, year);
        result.set(Calendar.MONTH, month);
        result.set(Calendar.DAY_OF_MONTH, 1);
        result.set(Calendar.HOUR_OF_DAY, 23);
        result.set(Calendar.MINUTE, 50);
        result.set(Calendar.SECOND, 0);
        result.set(Calendar.MILLISECOND, 0);
        result.add(Calendar.MONTH, 1);
        result.add(Calendar.DAY_OF_MONTH, -1);
        return result;
    }

    public static boolean isLastDayEvening(Calendar now) {
        int day = now.get(Calendar.DAY_OF_MONTH);
        int lastDay = now.getActualMaximum(Calendar.DAY_OF_MONTH);
        int minutesOfDay = now.get(Calendar.HOUR_OF_DAY) * 60
                + now.get(Calendar.MINUTE);
        return day == lastDay && minutesOfDay >= (23 * 60 + 50);
    }
}
