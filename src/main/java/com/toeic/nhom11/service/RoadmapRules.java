package com.toeic.nhom11.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;

/** Quy tắc lộ trình, không phụ thuộc giao diện hay cơ sở dữ liệu. */
public final class RoadmapRules {
    private RoadmapRules() {}
    public static int readingLevel(int part, String instructions) {
        if (part < 5 || part > 7 || instructions == null) return 0;
        var m = Pattern.compile("^\\[READING_PART"+part+"_LEVEL:([1-5])\\]").matcher(instructions);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }
    public static LocalDate due(LocalDate start, LocalDate end, int index, int total) {
        if (start == null || end == null || end.isBefore(start) || total < 1 || index < 0 || index >= total)
            throw new IllegalArgumentException("Khoảng thời gian hoặc thứ tự nhiệm vụ không hợp lệ.");
        return start.plusDays(ChronoUnit.DAYS.between(start,end)*(index+1L)/total);
    }
    public static int weeks(LocalDate start, LocalDate end) {
        return (int)Math.max(1, Math.min(12, (ChronoUnit.DAYS.between(start,end)+7)/7));
    }
}
