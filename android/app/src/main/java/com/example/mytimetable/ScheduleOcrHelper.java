package com.example.mytimetable;

import android.content.Context;
import android.graphics.Rect;
import android.net.Uri;

import com.example.mytimetable.model.Schedule;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline on-device Image OCR & Vietnamese timetable parser powered by Google ML Kit.
 */
public final class ScheduleOcrHelper {

    public interface OcrCallback {
        void onSuccess(OcrResult result);
        void onError(String message);
    }

    public static class OcrResult {
        public final List<Schedule> schedules;
        public final String rawText;

        public OcrResult(List<Schedule> schedules, String rawText) {
            this.schedules = schedules != null ? schedules : new ArrayList<>();
            this.rawText = rawText != null ? rawText : "";
        }
    }

    // Standard Vietnamese university periods 1..12 (50 minutes each)
    private static final String[] PERIOD_START = {
            "",
            "07:00", // 1
            "07:50", // 2
            "08:40", // 3
            "09:40", // 4
            "10:30", // 5
            "12:30", // 6
            "13:20", // 7
            "14:10", // 8
            "15:10", // 9
            "16:00", // 10
            "17:45", // 11
            "18:35"  // 12
    };

    private static final String[] PERIOD_END = {
            "",
            "07:50", // 1
            "08:40", // 2
            "09:30", // 3
            "10:30", // 4
            "11:20", // 5
            "13:20", // 6
            "14:10", // 7
            "15:00", // 8
            "16:00", // 9
            "16:50", // 10
            "18:35", // 11
            "19:25"  // 12
    };

    // Direct time range: 07:30 - 09:30, 7h30-9h30, 7:00–9:30, 07.30 - 09.30, 13:30 đến 15:30
    private static final Pattern TIME_RANGE_PATTERN = Pattern.compile(
            "(?i)(?<!\\d)(\\d{1,2})\\s*[:hH.]\\s*(\\d{2})(?:\\s*[:.]\\s*\\d{2})?\\s*(?:-|–|—|~|đến|den|to)\\s*(\\d{1,2})\\s*[:hH.]\\s*(\\d{2})(?:\\s*[:.]\\s*\\d{2})?(?!\\d)"
    );

    // Hour-only or mixed 'h' format: 7h - 9h30, 7h30 - 9h, 7h-9h
    private static final Pattern HOUR_H_RANGE_PATTERN = Pattern.compile(
            "(?i)(?<!\\d)(\\d{1,2})\\s*[hH]\\s*(\\d{2})?\\s*(?:-|–|—|~|đến|den|to)\\s*(\\d{1,2})\\s*[hH]\\s*(\\d{2})?(?!\\d)"
    );

    // Vietnamese period range: Tiết 1-3, Tiet 1 - 3, T1-3, Tiết 1 đến 3
    private static final Pattern TIET_RANGE_PATTERN = Pattern.compile(
            "(?i)(?:ti[ếeệ]t|tiet|\\bt)\\s*\\.?\\s*(\\d{1,2})\\s*(?:-|–|—|~|đến|den|->|to)\\s*(?:ti[ếeệ]t\\s*|tiet\\s*)?(\\d{1,2})(?!\\d)"
    );

    // Day-of-week patterns (order matters: Vietnamese "Thứ X" / "Thu X" before English "Thu")
    private static final Pattern DAY_VN_NUM_PATTERN = Pattern.compile(
            "(?i)(?:th[ứuư]\\s*\\.?|th\\s*\\.?)\\s*([2-7])(?!\\d)"
    );
    private static final Pattern DAY_T_NUM_PATTERN = Pattern.compile(
            "(?i)(?<![A-Za-z0-9])t\\s*([2-7])(?![0-9]|\\s*[-–—~])"
    );
    private static final Pattern DAY_VN_WORD_PATTERN = Pattern.compile(
            "(?i)(ch[ủu]\\s*nh[ậa]t|\\bcn\\b|th[ứuư]\\s*hai|th[ứuư]\\s*ba|th[ứuư]\\s*t[ưuw]|th[ứuư]\\s*n[ăa]m|th[ứuư]\\s*s[áa]u|th[ứuư]\\s*b[ảaẩ]y)"
    );
    private static final Pattern DAY_EN_PATTERN = Pattern.compile(
            "(?i)\\b(sunday|sun|monday|mon|tuesday|tue|wednesday|wed|thursday|thu|friday|fri|saturday|sat)\\b"
    );

    // Room patterns: Phòng A101, Phòng: B204, P.503, P503, Room C301
    private static final Pattern ROOM_EXPLICIT_PATTERN = Pattern.compile(
            "(?i)(?:ph[òo]ng(?:\\s*h[ọo]c)?|room|\\bp\\s*\\.)\\s*:?\\s*([A-Za-z0-9][A-Za-z0-9._-]{0,14})"
    );
    private static final Pattern ROOM_COMPACT_PATTERN = Pattern.compile(
            "(?i)(?<![A-Za-z0-9])P(\\d{2,4}[A-Za-z]?)(?![A-Za-z0-9])"
    );

    // Class patterns: Lớp 23DTHA1, Lớp: DTH2B, Class SE101
    private static final Pattern CLASS_PATTERN = Pattern.compile(
            "(?i)(?:l[ớoơ]p(?:\\s*h[ọo]c)?|class)\\s*:?\\s*([A-Za-z0-9][A-Za-z0-9._-]{1,18})"
    );

    private ScheduleOcrHelper() {
    }

    public static void scanImage(Context context, Uri imageUri, OcrCallback callback) {
        if (callback == null) {
            return;
        }
        if (context == null || imageUri == null) {
            callback.onError("Không tìm thấy ảnh để quét.");
            return;
        }

        final InputImage inputImage;
        try {
            inputImage = InputImage.fromFilePath(context.getApplicationContext(), imageUri);
        } catch (Exception e) {
            callback.onError("Không thể đọc ảnh: " + (e.getMessage() != null ? e.getMessage() : "lỗi không xác định"));
            return;
        }

        final TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        recognizer.process(inputImage)
                .addOnSuccessListener(mlKitText -> {
                    try {
                        OcrResult result = parseOcrText(mlKitText);
                        callback.onSuccess(result);
                    } catch (Exception e) {
                        callback.onError("Lỗi phân tích văn bản: " + (e.getMessage() != null ? e.getMessage() : ""));
                    } finally {
                        recognizer.close();
                    }
                })
                .addOnFailureListener(e -> {
                    recognizer.close();
                    callback.onError("Không thể nhận diện văn bản: " + (e.getMessage() != null ? e.getMessage() : "vui lòng thử ảnh rõ nét hơn"));
                });
    }

    public static OcrResult parseOcrText(Text mlKitText) {
        if (mlKitText == null) {
            return new OcrResult(new ArrayList<>(), "");
        }

        List<LineBox> boxedLines = new ArrayList<>();
        List<Text.TextBlock> blocks = mlKitText.getTextBlocks();
        if (blocks != null) {
            for (Text.TextBlock block : blocks) {
                if (block == null || block.getLines() == null) continue;
                for (Text.Line line : block.getLines()) {
                    if (line == null) continue;
                    String text = line.getText() != null ? line.getText().trim() : "";
                    if (text.isEmpty()) continue;
                    Rect rect = line.getBoundingBox();
                    if (rect != null) {
                        boxedLines.add(new LineBox(text, rect));
                    }
                }
            }
        }

        if (boxedLines.isEmpty()) {
            return parseRawText(mlKitText.getText());
        }

        // Compute median line height for dynamic row grouping threshold
        List<Integer> heights = new ArrayList<>(boxedLines.size());
        for (LineBox lb : boxedLines) {
            heights.add(Math.max(1, lb.rect.height()));
        }
        Collections.sort(heights);
        int medianHeight = heights.get(heights.size() / 2);
        int yThreshold = Math.max(10, Math.round(medianHeight * 0.6f));

        // Sort top-to-bottom by centerY, then left-to-right
        Collections.sort(boxedLines, new Comparator<LineBox>() {
            @Override
            public int compare(LineBox a, LineBox b) {
                int dy = Integer.compare(a.centerY, b.centerY);
                if (dy != 0) return dy;
                return Integer.compare(a.rect.left, b.rect.left);
            }
        });

        // Group into horizontal rows
        List<List<LineBox>> rows = new ArrayList<>();
        for (LineBox lb : boxedLines) {
            List<LineBox> targetRow = null;
            for (int i = rows.size() - 1; i >= 0; i--) {
                List<LineBox> row = rows.get(i);
                int rowCenterY = averageCenterY(row);
                if (Math.abs(lb.centerY - rowCenterY) <= yThreshold) {
                    targetRow = row;
                    break;
                }
                if (lb.centerY - rowCenterY > yThreshold * 2) {
                    break;
                }
            }
            if (targetRow == null) {
                targetRow = new ArrayList<>();
                rows.add(targetRow);
            }
            targetRow.add(lb);
        }

        // Sort rows top-to-bottom and items within each row left-to-right
        Collections.sort(rows, new Comparator<List<LineBox>>() {
            @Override
            public int compare(List<LineBox> a, List<LineBox> b) {
                return Integer.compare(averageCenterY(a), averageCenterY(b));
            }
        });

        StringBuilder reconstructed = new StringBuilder();
        for (int r = 0; r < rows.size(); r++) {
            List<LineBox> row = rows.get(r);
            Collections.sort(row, new Comparator<LineBox>() {
                @Override
                public int compare(LineBox a, LineBox b) {
                    return Integer.compare(a.rect.left, b.rect.left);
                }
            });

            if (r > 0) {
                reconstructed.append('\n');
            }
            for (int i = 0; i < row.size(); i++) {
                LineBox curr = row.get(i);
                if (i > 0) {
                    LineBox prev = row.get(i - 1);
                    int gap = curr.rect.left - prev.rect.right;
                    if (gap > medianHeight * 0.8f) {
                        reconstructed.append(" | ");
                    } else {
                        reconstructed.append(' ');
                    }
                }
                reconstructed.append(curr.text);
            }
        }

        return parseRawText(reconstructed.toString());
    }

    public static OcrResult parseRawText(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new OcrResult(new ArrayList<>(), rawText != null ? rawText : "");
        }

        String[] splitLines = rawText.split("\\r?\\n");
        List<String> lines = new ArrayList<>();
        for (String line : splitLines) {
            String trimmed = line != null ? line.trim() : "";
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }

        List<Schedule> schedules = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        boolean[] consumedAsSubject = new boolean[lines.size()];

        int currentDay = -1;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);

            // Extract time range first (so Tiết 1-3 is not confused with Thứ/T2)
            TimeRangeMatch timeMatch = extractTimeRange(line);

            // Remove matched time range before detecting day of week
            String lineWithoutTime = timeMatch != null ? removeSpan(line, timeMatch.startIdx, timeMatch.endIdx) : line;
            DayMatch dayMatch = extractDayOfWeek(lineWithoutTime);

            if (dayMatch != null) {
                currentDay = dayMatch.dayOfWeek;
            }

            if (timeMatch == null) {
                continue;
            }

            // Build schedule from this line (and neighboring lines if needed)
            int dayOfWeek = dayMatch != null ? dayMatch.dayOfWeek : (currentDay != -1 ? currentDay : 2);

            String work = lineWithoutTime;
            if (dayMatch != null) {
                work = removeSpan(work, dayMatch.startIdx, dayMatch.endIdx);
            }

            FieldMatch roomMatch = extractRoom(work);
            String room = "";
            if (roomMatch != null) {
                room = roomMatch.value;
                work = removeSpan(work, roomMatch.startIdx, roomMatch.endIdx);
            }

            FieldMatch classMatch = extractClass(work);
            String className = "";
            if (classMatch != null) {
                className = classMatch.value;
                work = removeSpan(work, classMatch.startIdx, classMatch.endIdx);
            }

            String subject = cleanSubjectText(work);

            // If room/class/subject wasn't on the same line, check adjacent non-time lines
            if (subject.isEmpty() && i > 0 && !consumedAsSubject[i - 1]) {
                String prev = lines.get(i - 1);
                if (extractTimeRange(prev) == null) {
                    String prevCandidate = stripMetadataForSubjectCandidate(prev);
                    if (!prevCandidate.isEmpty()) {
                        subject = prevCandidate;
                        consumedAsSubject[i - 1] = true;
                        if (room.isEmpty()) {
                            FieldMatch prevRoom = extractRoom(prev);
                            if (prevRoom != null) room = prevRoom.value;
                        }
                        if (className.isEmpty()) {
                            FieldMatch prevClass = extractClass(prev);
                            if (prevClass != null) className = prevClass.value;
                        }
                    }
                }
            }

            if (subject.isEmpty() && i + 1 < lines.size()) {
                String next = lines.get(i + 1);
                if (extractTimeRange(next) == null && !isStandaloneDayHeader(next)) {
                    String nextCandidate = stripMetadataForSubjectCandidate(next);
                    if (!nextCandidate.isEmpty()) {
                        subject = nextCandidate;
                        consumedAsSubject[i + 1] = true;
                        if (room.isEmpty()) {
                            FieldMatch nextRoom = extractRoom(next);
                            if (nextRoom != null) room = nextRoom.value;
                        }
                        if (className.isEmpty()) {
                            FieldMatch nextClass = extractClass(next);
                            if (nextClass != null) className = nextClass.value;
                        }
                    }
                }
            }

            // Also check immediately following metadata-only line for room/class if missing
            if ((room.isEmpty() || className.isEmpty()) && i + 1 < lines.size() && !consumedAsSubject[i + 1]) {
                String next = lines.get(i + 1);
                if (extractTimeRange(next) == null && extractDayOfWeek(next) == null) {
                    boolean usedNext = false;
                    if (room.isEmpty()) {
                        FieldMatch nextRoom = extractRoom(next);
                        if (nextRoom != null) {
                            room = nextRoom.value;
                            usedNext = true;
                        }
                    }
                    if (className.isEmpty()) {
                        FieldMatch nextClass = extractClass(next);
                        if (nextClass != null) {
                            className = nextClass.value;
                            usedNext = true;
                        }
                    }
                    if (usedNext && stripMetadataForSubjectCandidate(next).isEmpty()) {
                        consumedAsSubject[i + 1] = true;
                    }
                }
            }

            if (subject.isEmpty()) {
                subject = "Môn học (OCR)";
            }

            if (timeMatch.startTime.compareTo(timeMatch.endTime) >= 0) {
                continue;
            }

            String dedupKey = subject.toLowerCase(Locale.ROOT)
                    + "|" + dayOfWeek
                    + "|" + timeMatch.startTime
                    + "|" + timeMatch.endTime;
            if (seenKeys.add(dedupKey)) {
                consumedAsSubject[i] = true;
                schedules.add(new Schedule(
                        subject,
                        dayOfWeek,
                        timeMatch.startTime,
                        timeMatch.endTime,
                        room,
                        className
                ));
            }
        }

        return new OcrResult(schedules, rawText);
    }

    private static TimeRangeMatch extractTimeRange(String text) {
        if (text == null || text.isEmpty()) return null;

        Matcher m = TIME_RANGE_PATTERN.matcher(text);
        while (m.find()) {
            String start = formatTime(m.group(1), m.group(2));
            String end = formatTime(m.group(3), m.group(4));
            if (start != null && end != null && start.compareTo(end) < 0) {
                return new TimeRangeMatch(start, end, m.start(), m.end());
            }
        }

        Matcher mh = HOUR_H_RANGE_PATTERN.matcher(text);
        while (mh.find()) {
            String startMin = mh.group(2) != null ? mh.group(2) : "00";
            String endMin = mh.group(4) != null ? mh.group(4) : "00";
            String start = formatTime(mh.group(1), startMin);
            String end = formatTime(mh.group(3), endMin);
            if (start != null && end != null && start.compareTo(end) < 0) {
                return new TimeRangeMatch(start, end, mh.start(), mh.end());
            }
        }

        Matcher mt = TIET_RANGE_PATTERN.matcher(text);
        while (mt.find()) {
            try {
                int pStart = Integer.parseInt(mt.group(1));
                int pEnd = Integer.parseInt(mt.group(2));
                if (pStart >= 1 && pStart <= 12 && pEnd >= pStart && pEnd <= 12) {
                    return new TimeRangeMatch(PERIOD_START[pStart], PERIOD_END[pEnd], mt.start(), mt.end());
                }
            } catch (NumberFormatException ignored) {
            }
        }

        return null;
    }

    private static DayMatch extractDayOfWeek(String text) {
        if (text == null || text.isEmpty()) return null;

        Matcher m = DAY_VN_NUM_PATTERN.matcher(text);
        if (m.find()) {
            try {
                int day = Integer.parseInt(m.group(1));
                if (day >= 2 && day <= 7) {
                    return new DayMatch(day, m.start(), m.end());
                }
            } catch (NumberFormatException ignored) {
            }
        }

        m = DAY_VN_WORD_PATTERN.matcher(text);
        if (m.find()) {
            String token = m.group(1).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            int day = parseVietnameseDayWord(token);
            if (day >= 1 && day <= 7) {
                return new DayMatch(day, m.start(), m.end());
            }
        }

        m = DAY_T_NUM_PATTERN.matcher(text);
        if (m.find()) {
            try {
                int day = Integer.parseInt(m.group(1));
                if (day >= 2 && day <= 7) {
                    return new DayMatch(day, m.start(), m.end());
                }
            } catch (NumberFormatException ignored) {
            }
        }

        m = DAY_EN_PATTERN.matcher(text);
        if (m.find()) {
            String token = m.group(1).toLowerCase(Locale.ROOT);
            int day = parseEnglishDayWord(token);
            if (day >= 1 && day <= 7) {
                return new DayMatch(day, m.start(), m.end());
            }
        }

        return null;
    }

    private static int parseVietnameseDayWord(String token) {
        if (token.equals("cn") || token.startsWith("ch")) return 1;
        if (token.endsWith("hai")) return 2;
        if (token.endsWith("ba")) return 3;
        if (token.endsWith("tư") || token.endsWith("tu") || token.endsWith("tw")) return 4;
        if (token.endsWith("năm") || token.endsWith("nam")) return 5;
        if (token.endsWith("sáu") || token.endsWith("sau")) return 6;
        if (token.endsWith("bảy") || token.endsWith("bay") || token.endsWith("bẩy")) return 7;
        return -1;
    }

    private static int parseEnglishDayWord(String token) {
        if (token.startsWith("sun")) return 1;
        if (token.startsWith("mon")) return 2;
        if (token.startsWith("tue")) return 3;
        if (token.startsWith("wed")) return 4;
        if (token.startsWith("thu")) return 5;
        if (token.startsWith("fri")) return 6;
        if (token.startsWith("sat")) return 7;
        return -1;
    }

    private static FieldMatch extractRoom(String text) {
        if (text == null || text.isEmpty()) return null;

        Matcher m = ROOM_EXPLICIT_PATTERN.matcher(text);
        if (m.find()) {
            String value = cleanTokenValue(m.group(1));
            if (!value.isEmpty()) {
                return new FieldMatch(value, m.start(), m.end());
            }
        }

        m = ROOM_COMPACT_PATTERN.matcher(text);
        if (m.find()) {
            String value = "P" + cleanTokenValue(m.group(1));
            return new FieldMatch(value, m.start(), m.end());
        }

        return null;
    }

    private static FieldMatch extractClass(String text) {
        if (text == null || text.isEmpty()) return null;

        Matcher m = CLASS_PATTERN.matcher(text);
        if (m.find()) {
            String value = cleanTokenValue(m.group(1));
            if (!value.isEmpty()) {
                return new FieldMatch(value, m.start(), m.end());
            }
        }
        return null;
    }

    private static boolean isStandaloneDayHeader(String line) {
        DayMatch day = extractDayOfWeek(line);
        if (day == null) return false;
        String remainder = removeSpan(line, day.startIdx, day.endIdx);
        return cleanSubjectText(remainder).isEmpty();
    }

    private static String stripMetadataForSubjectCandidate(String line) {
        String work = line;
        DayMatch day = extractDayOfWeek(work);
        if (day != null) {
            work = removeSpan(work, day.startIdx, day.endIdx);
        }
        FieldMatch room = extractRoom(work);
        if (room != null) {
            work = removeSpan(work, room.startIdx, room.endIdx);
        }
        FieldMatch cls = extractClass(work);
        if (cls != null) {
            work = removeSpan(work, cls.startIdx, cls.endIdx);
        }
        return cleanSubjectText(work);
    }

    private static String cleanSubjectText(String raw) {
        if (raw == null) return "";
        // Remove common labels left behind (e.g. "Môn:", "Môn học:")
        String s = raw.replaceAll("(?i)\\b(?:m[ôo]n(?:\\s*h[ọo]c)?|subject)\\s*:?", " ");
        // Replace separator clusters with spaces
        s = s.replaceAll("[|•·]+", " ");
        // Trim leading/trailing punctuation and whitespace
        s = s.replaceAll("^[\\s\\-–—:,;./()\\[\\]]+", "");
        s = s.replaceAll("[\\s\\-–—:,;./()\\[\\]]+$", "");
        s = s.replaceAll("\\s{2,}", " ").trim();

        // Must contain at least 2 letter/digit characters and at least 1 letter
        int letterCount = 0;
        int alnumCount = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                letterCount++;
                alnumCount++;
            } else if (Character.isDigit(c)) {
                alnumCount++;
            }
        }
        if (letterCount < 1 || alnumCount < 2) {
            return "";
        }
        return s;
    }

    private static String cleanTokenValue(String val) {
        if (val == null) return "";
        return val.replaceAll("[.,;:]+$", "").trim();
    }

    private static String formatTime(String hourStr, String minStr) {
        try {
            int hour = Integer.parseInt(hourStr);
            int min = Integer.parseInt(minStr);
            if (hour < 0 || hour > 23 || min < 0 || min > 59) {
                return null;
            }
            return String.format(Locale.US, "%02d:%02d", hour, min);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String removeSpan(String text, int start, int end) {
        if (text == null || start < 0 || end > text.length() || start > end) {
            return text != null ? text : "";
        }
        return text.substring(0, start) + " " + text.substring(end);
    }

    private static int averageCenterY(List<LineBox> row) {
        int sum = 0;
        for (LineBox lb : row) {
            sum += lb.centerY;
        }
        return row.isEmpty() ? 0 : sum / row.size();
    }

    private static final class LineBox {
        final String text;
        final Rect rect;
        final int centerY;

        LineBox(String text, Rect rect) {
            this.text = text;
            this.rect = rect;
            this.centerY = rect.centerY();
        }
    }

    private static final class TimeRangeMatch {
        final String startTime;
        final String endTime;
        final int startIdx;
        final int endIdx;

        TimeRangeMatch(String startTime, String endTime, int startIdx, int endIdx) {
            this.startTime = startTime;
            this.endTime = endTime;
            this.startIdx = startIdx;
            this.endIdx = endIdx;
        }
    }

    private static final class DayMatch {
        final int dayOfWeek;
        final int startIdx;
        final int endIdx;

        DayMatch(int dayOfWeek, int startIdx, int endIdx) {
            this.dayOfWeek = dayOfWeek;
            this.startIdx = startIdx;
            this.endIdx = endIdx;
        }
    }

    private static final class FieldMatch {
        final String value;
        final int startIdx;
        final int endIdx;

        FieldMatch(String value, int startIdx, int endIdx) {
            this.value = value;
            this.startIdx = startIdx;
            this.endIdx = endIdx;
        }
    }
}
