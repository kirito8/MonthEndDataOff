import com.yaozheng.monthendataoff.MonthEndCalculator;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

public final class MonthEndCalculatorTest {

    private static int failures;

    private MonthEndCalculatorTest() {
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));

        assertNext(2026, 12, 2, 11, 0, 2026, 12, 31, 23, 50);
        assertNext(2026, 12, 31, 23, 49, 2026, 12, 31, 23, 50);
        assertNext(2026, 12, 31, 23, 51, 2027, 1, 31, 23, 50);
        assertNext(2028, 2, 1, 0, 0, 2028, 2, 29, 23, 50);
        assertNext(2027, 2, 28, 23, 51, 2027, 3, 31, 23, 50);
        assertNext(2027, 1, 31, 23, 51, 2027, 2, 28, 23, 50);

        assertDue(2026, 1, 31, 23, 50, true);
        assertDue(2026, 1, 31, 23, 59, true);
        assertDue(2026, 1, 31, 23, 49, false);
        assertDue(2026, 2, 1, 0, 0, false);
        assertDue(2028, 2, 29, 23, 50, true);

        if (failures > 0) {
            System.err.println(failures + " test(s) failed");
            System.exit(1);
        }
        System.out.println("All MonthEndCalculator tests passed");
    }

    private static void assertNext(
            int nowYear,
            int nowMonth,
            int nowDay,
            int nowHour,
            int nowMinute,
            int expectedYear,
            int expectedMonth,
            int expectedDay,
            int expectedHour,
            int expectedMinute) {
        Calendar now = calendar(nowYear, nowMonth, nowDay, nowHour, nowMinute);
        Calendar actual = MonthEndCalculator.nextTrigger(now);
        Calendar expected = calendar(
                expectedYear,
                expectedMonth,
                expectedDay,
                expectedHour,
                expectedMinute);
        if (!sameMinute(actual, expected)) {
            fail("nextTrigger", expected, actual);
        }
    }

    private static void assertDue(
            int year,
            int month,
            int day,
            int hour,
            int minute,
            boolean expected) {
        boolean actual = MonthEndCalculator.isLastDayEvening(
                calendar(year, month, day, hour, minute));
        if (actual != expected) {
            failures++;
            System.err.println("isLastDayEvening failed for "
                    + format(calendar(year, month, day, hour, minute))
                    + ": expected " + expected + " but was " + actual);
        }
    }

    private static boolean sameMinute(Calendar left, Calendar right) {
        return left.get(Calendar.YEAR) == right.get(Calendar.YEAR)
                && left.get(Calendar.MONTH) == right.get(Calendar.MONTH)
                && left.get(Calendar.DAY_OF_MONTH) == right.get(Calendar.DAY_OF_MONTH)
                && left.get(Calendar.HOUR_OF_DAY) == right.get(Calendar.HOUR_OF_DAY)
                && left.get(Calendar.MINUTE) == right.get(Calendar.MINUTE);
    }

    private static Calendar calendar(int year, int month, int day, int hour, int minute) {
        Calendar result = Calendar.getInstance();
        result.clear();
        result.set(year, month - 1, day, hour, minute, 0);
        return result;
    }

    private static void fail(String operation, Calendar expected, Calendar actual) {
        failures++;
        System.err.println(operation + " failed: expected "
                + format(expected) + " but was " + format(actual));
    }

    private static String format(Calendar calendar) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                .format(calendar.getTime());
    }
}
