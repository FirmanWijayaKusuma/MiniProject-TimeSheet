package com.eksad.timesheet.api.report;

public final class DurationFormatter {

    private DurationFormatter() {
    }

    public static String formatMinutes(long totalMinutes) {
        return (totalMinutes / 60) + " jam " + (totalMinutes % 60) + " menit";
    }
}
