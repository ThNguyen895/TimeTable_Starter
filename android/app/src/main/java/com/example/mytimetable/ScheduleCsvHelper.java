package com.example.mytimetable;

import com.example.mytimetable.model.Category;
import com.example.mytimetable.model.Schedule;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offline RFC-4180 CSV import/export helper for schedules (zero external dependencies).
 * Format: subject_name,day_of_week,start_time,end_time,room,class_name[,category]
 */
final class ScheduleCsvHelper {

    static final String HEADER = "subject_name,day_of_week,start_time,end_time,room,class_name";
    static final String HEADER_WITH_CATEGORY = HEADER + ",category";
    private static final String UTF8_BOM = "\uFEFF";

    private ScheduleCsvHelper() {
    }

    static final class ParseResult {
        final List<Schedule> valid;
        final List<String> errors;
        final List<String> categoryNames;

        ParseResult(List<Schedule> valid, List<String> errors) {
            this(valid, errors, new ArrayList<>());
        }

        ParseResult(List<Schedule> valid, List<String> errors, List<String> categoryNames) {
            this.valid = valid;
            this.errors = errors;
            this.categoryNames = categoryNames;
        }
    }

    static ParseResult parseCsv(InputStream inputStream) throws IOException {
        List<Schedule> valid = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        List<String> categoryNames = new ArrayList<>();

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        String line;
        int lineNo = 0;
        boolean checkedHeader = false;

        while ((line = reader.readLine()) != null) {
            lineNo++;
            if (lineNo == 1 && line.startsWith(UTF8_BOM)) {
                line = line.substring(1);
            }
            if (line.trim().isEmpty()) {
                continue;
            }

            List<String> cols = parseCsvLine(line);
            if (!checkedHeader) {
                checkedHeader = true;
                if (isHeaderRow(cols)) {
                    continue;
                }
            }

            if (cols.size() < 4) {
                errors.add("Dòng " + lineNo + ": Thiếu cột bắt buộc (cần tối thiểu 4 cột: môn, thứ, giờ bắt đầu, giờ kết thúc).");
                continue;
            }

            String subject = cols.get(0).trim();
            String dayRaw = cols.get(1).trim();
            String startRaw = cols.get(2).trim();
            String endRaw = cols.get(3).trim();
            String room = cols.size() > 4 ? cols.get(4).trim() : "";
            String className = cols.size() > 5 ? cols.get(5).trim() : "";
            String categoryName = cols.size() > 6 ? cols.get(6).trim() : "";

            if (subject.isEmpty()) {
                errors.add("Dòng " + lineNo + ": Tên môn học không được để trống.");
                continue;
            }

            int dayOfWeek = parseDayOfWeek(dayRaw);
            if (dayOfWeek < 1 || dayOfWeek > 7) {
                errors.add("Dòng " + lineNo + ": Thứ không hợp lệ (\"" + dayRaw + "\"). Dùng 1–7 (1=CN, 2=T2..7=T7) hoặc Thứ 2..CN.");
                continue;
            }

            String startTime = normalizeTime(startRaw);
            if (startTime == null) {
                errors.add("Dòng " + lineNo + ": Giờ bắt đầu không hợp lệ (\"" + startRaw + "\").");
                continue;
            }

            String endTime = normalizeTime(endRaw);
            if (endTime == null) {
                errors.add("Dòng " + lineNo + ": Giờ kết thúc không hợp lệ (\"" + endRaw + "\").");
                continue;
            }

            if (startTime.compareTo(endTime) >= 0) {
                errors.add("Dòng " + lineNo + ": Giờ kết thúc (" + endTime + ") phải sau giờ bắt đầu (" + startTime + ").");
                continue;
            }

            valid.add(new Schedule(subject, dayOfWeek, startTime, endTime, room, className));
            categoryNames.add(categoryName);
        }

        return new ParseResult(valid, errors, categoryNames);
    }

    static void writeSchedulesCsv(List<Schedule> schedules, OutputStream outputStream) throws IOException {
        writeSchedulesCsv(schedules, null, outputStream);
    }

    static void writeSchedulesCsv(
            List<Schedule> schedules,
            Map<Integer, Category> categoriesById,
            OutputStream outputStream
    ) throws IOException {
        boolean includeCategory = categoriesById != null;
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        writer.write(UTF8_BOM);
        writer.write(includeCategory ? HEADER_WITH_CATEGORY : HEADER);
        writer.write("\r\n");
        for (Schedule s : schedules) {
            writer.write(escapeCsv(s.subjectName));
            writer.write(',');
            writer.write(String.valueOf(s.dayOfWeek));
            writer.write(',');
            writer.write(escapeCsv(s.startTime));
            writer.write(',');
            writer.write(escapeCsv(s.endTime));
            writer.write(',');
            writer.write(escapeCsv(s.room));
            writer.write(',');
            writer.write(escapeCsv(s.className));
            if (includeCategory) {
                writer.write(',');
                Category cat = s.categoryId != null ? categoriesById.get(s.categoryId) : null;
                writer.write(escapeCsv(cat != null ? cat.name : ""));
            }
            writer.write("\r\n");
        }
        writer.flush();
    }

    static void writeSampleCsv(OutputStream outputStream) throws IOException {
        List<Schedule> samples = new ArrayList<>();
        samples.add(new Schedule("Lập trình Java", 2, "07:00", "09:30", "A101", "23DTHA1"));
        samples.add(new Schedule("Cơ sở dữ liệu", 3, "13:00", "15:30", "B203", "23DTHA1"));
        samples.add(new Schedule("Mạng máy tính", 5, "07:00", "09:30", "C102", "23DTHA1"));
        samples.add(new Schedule("Lập trình Web", 6, "09:30", "12:00", "A202", "23DTHA1"));
        writeSchedulesCsv(samples, outputStream);
    }

    private static boolean isHeaderRow(List<String> cols) {
        if (cols.isEmpty()) return false;
        String first = cols.get(0).trim().toLowerCase(Locale.ROOT);
        return first.equals("subject_name")
                || first.equals("subject")
                || first.equals("môn học")
                || first.equals("mon hoc")
                || first.equals("tên môn")
                || first.equals("ten mon")
                || first.equals("tên môn học")
                || first.equals("ten mon hoc");
    }

    static int parseDayOfWeek(String raw) {
        if (raw == null) return -1;
        String s = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (s.isEmpty()) return -1;

        // Numeric 1..7 (1=CN, 2=T2..7=T7)
        if (s.length() == 1 && s.charAt(0) >= '1' && s.charAt(0) <= '7') {
            return s.charAt(0) - '0';
        }

        // Vietnamese & English variants
        switch (s) {
            case "cn":
            case "chủ nhật":
            case "chu nhat":
            case "sun":
            case "sunday":
                return 1;
            case "t2":
            case "th 2":
            case "thứ 2":
            case "thu 2":
            case "thứ hai":
            case "thu hai":
            case "mon":
            case "monday":
                return 2;
            case "t3":
            case "th 3":
            case "thứ 3":
            case "thu 3":
            case "thứ ba":
            case "thu ba":
            case "tue":
            case "tuesday":
                return 3;
            case "t4":
            case "th 4":
            case "thứ 4":
            case "thu 4":
            case "thứ tư":
            case "thu tu":
            case "wed":
            case "wednesday":
                return 4;
            case "t5":
            case "th 5":
            case "thứ 5":
            case "thu 5":
            case "thứ năm":
            case "thu nam":
            case "thu":
            case "thursday":
                return 5;
            case "t6":
            case "th 6":
            case "thứ 6":
            case "thu 6":
            case "thứ sáu":
            case "thu sau":
            case "fri":
            case "friday":
                return 6;
            case "t7":
            case "th 7":
            case "thứ 7":
            case "thu 7":
            case "thứ bảy":
            case "thu bay":
            case "thứ bẩy":
            case "sat":
            case "saturday":
                return 7;
            default:
                return -1;
        }
    }

    static String normalizeTime(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        String[] parts = s.split(":");
        if (parts.length < 2 || parts.length > 3) return null;
        try {
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);
            if (parts.length == 3) {
                int sec = Integer.parseInt(parts[2]);
                if (sec < 0 || sec > 59) return null;
            }
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return null;
            return String.format(Locale.US, "%02d:%02d", hour, minute);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        int len = line.length();

        for (int i = 0; i < len; i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(ch);
                }
            }
        }
        fields.add(current.toString());
        return fields;
    }

    private static String escapeCsv(String value) {
        if (value == null) return "";
        boolean needsQuotes = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) return value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
