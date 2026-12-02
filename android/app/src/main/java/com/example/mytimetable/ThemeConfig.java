package com.example.mytimetable;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

/**
 * Theme mode (light/dark/system) and accent color configuration persisted in SharedPreferences.
 */
final class ThemeConfig {

    static final String PREFS_NAME = "smart_timetable_prefs";
    static final String KEY_THEME_MODE = "theme_mode";
    static final String KEY_ACCENT_KEY = "accent_key";

    static final String KEY_USER_NAME = "user_name";
    static final String KEY_USER_STUDENT_ID = "user_student_id";
    static final String KEY_USER_CLASS_DEPT = "user_class_dept";
    static final String KEY_USER_EMAIL = "user_email";
    static final String DEFAULT_USER_NAME = "Sinh viên Smart Table";

    static final String MODE_LIGHT = "light";
    static final String MODE_DARK = "dark";
    static final String MODE_SYSTEM = "system";

    static final AccentPreset[] ACCENTS = new AccentPreset[]{
            new AccentPreset("blue", "Xanh dương",
                    "#1D4ED8", "#2563EB", "#1537A8", "#2563EB",
                    "#EAF2FF", "#60A5FA", "#1D4ED8",
                    "#172554", "#3B82F6", "#93C5FD"),
            new AccentPreset("indigo", "Tím",
                    "#6D28D9", "#7C3AED", "#4C1D95", "#7C3AED",
                    "#F3E8FF", "#A78BFA", "#6D28D9",
                    "#2E1065", "#8B5CF6", "#C4B5FD"),
            new AccentPreset("emerald", "Xanh lá",
                    "#059669", "#10B981", "#065F46", "#10B981",
                    "#ECFDF5", "#34D399", "#059669",
                    "#064E3B", "#10B981", "#6EE7B7"),
            new AccentPreset("teal", "Xanh ngọc",
                    "#0D9488", "#14B8A6", "#115E59", "#14B8A6",
                    "#F0FDFA", "#2DD4BF", "#0D9488",
                    "#134E4A", "#14B8A6", "#5EEAD4"),
            new AccentPreset("amber", "Cam",
                    "#D97706", "#F59E0B", "#92400E", "#F59E0B",
                    "#FFFBEB", "#FBBF24", "#B45309",
                    "#451A03", "#F59E0B", "#FCD34D"),
            new AccentPreset("rose", "Hồng đỏ",
                    "#E11D48", "#F43F5E", "#9F1239", "#F43F5E",
                    "#FFF1F2", "#FB7185", "#E11D48",
                    "#4C0519", "#F43F5E", "#FDA4AF")
    };

    private ThemeConfig() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    static String getThemeMode(Context context) {
        String mode = prefs(context).getString(KEY_THEME_MODE, MODE_LIGHT);
        if (MODE_DARK.equals(mode) || MODE_SYSTEM.equals(mode)) {
            return mode;
        }
        return MODE_LIGHT;
    }

    static void setThemeMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply();
    }

    static String getAccentKey(Context context) {
        String key = prefs(context).getString(KEY_ACCENT_KEY, "blue");
        for (AccentPreset preset : ACCENTS) {
            if (preset.key.equals(key)) return key;
        }
        return "blue";
    }

    static void setAccentKey(Context context, String accentKey) {
        prefs(context).edit().putString(KEY_ACCENT_KEY, accentKey).apply();
    }

    static AccentPreset getAccentPreset(Context context) {
        String key = getAccentKey(context);
        for (AccentPreset preset : ACCENTS) {
            if (preset.key.equals(key)) return preset;
        }
        return ACCENTS[0];
    }

    static boolean isDark(Context context) {
        String mode = getThemeMode(context);
        if (MODE_DARK.equals(mode)) return true;
        if (MODE_LIGHT.equals(mode)) return false;
        int nightFlags = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    static Palette resolvePalette(Context context) {
        return new Palette(isDark(context), getAccentPreset(context));
    }

    static String getUserName(Context context) {
        String name = prefs(context).getString(KEY_USER_NAME, "");
        return name == null ? "" : name.trim();
    }

    static String getUserDisplayName(Context context) {
        String name = getUserName(context);
        return name.isEmpty() ? DEFAULT_USER_NAME : name;
    }

    static String getUserStudentId(Context context) {
        String v = prefs(context).getString(KEY_USER_STUDENT_ID, "");
        return v == null ? "" : v.trim();
    }

    static String getUserClassDept(Context context) {
        String v = prefs(context).getString(KEY_USER_CLASS_DEPT, "");
        return v == null ? "" : v.trim();
    }

    static String getUserEmail(Context context) {
        String v = prefs(context).getString(KEY_USER_EMAIL, "");
        return v == null ? "" : v.trim();
    }

    static void saveUserProfile(Context context, String name, String studentId, String classDept, String email) {
        prefs(context).edit()
                .putString(KEY_USER_NAME, name == null ? "" : name.trim())
                .putString(KEY_USER_STUDENT_ID, studentId == null ? "" : studentId.trim())
                .putString(KEY_USER_CLASS_DEPT, classDept == null ? "" : classDept.trim())
                .putString(KEY_USER_EMAIL, email == null ? "" : email.trim())
                .apply();
    }

    static String getUserInitials(Context context) {
        String name = getUserName(context);
        if (name.isEmpty()) return "ST";
        String[] parts = name.split("\\s+");
        if (parts.length == 1) {
            String p = parts[0];
            return p.length() >= 2
                    ? p.substring(0, 2).toUpperCase(java.util.Locale.forLanguageTag("vi-VN"))
                    : p.toUpperCase(java.util.Locale.forLanguageTag("vi-VN"));
        }
        String first = parts[parts.length - 2];
        String last = parts[parts.length - 1];
        String initials = (first.isEmpty() ? "" : first.substring(0, 1))
                + (last.isEmpty() ? "" : last.substring(0, 1));
        return initials.isEmpty() ? "ST" : initials.toUpperCase(java.util.Locale.forLanguageTag("vi-VN"));
    }

    static final class AccentPreset {
        final String key;
        final String label;
        final int primary;
        final int primaryBright;
        final int heroStart;
        final int heroEnd;
        final int lightSoftBg;
        final int lightSoftBorder;
        final int lightOnSoft;
        final int darkSoftBg;
        final int darkSoftBorder;
        final int darkOnSoft;

        AccentPreset(String key, String label,
                     String primary, String primaryBright, String heroStart, String heroEnd,
                     String lightSoftBg, String lightSoftBorder, String lightOnSoft,
                     String darkSoftBg, String darkSoftBorder, String darkOnSoft) {
            this.key = key;
            this.label = label;
            this.primary = Color.parseColor(primary);
            this.primaryBright = Color.parseColor(primaryBright);
            this.heroStart = Color.parseColor(heroStart);
            this.heroEnd = Color.parseColor(heroEnd);
            this.lightSoftBg = Color.parseColor(lightSoftBg);
            this.lightSoftBorder = Color.parseColor(lightSoftBorder);
            this.lightOnSoft = Color.parseColor(lightOnSoft);
            this.darkSoftBg = Color.parseColor(darkSoftBg);
            this.darkSoftBorder = Color.parseColor(darkSoftBorder);
            this.darkOnSoft = Color.parseColor(darkOnSoft);
        }
    }

    static final class Palette {
        final boolean isDark;
        final AccentPreset accent;

        final int bgCanvas;
        final int surface;
        final int surfaceSubtle;
        final int surfaceIconSoft;
        final int borderSubtle;
        final int borderInput;
        final int dividerLight;

        final int textPrimary;
        final int textSecondary;
        final int textMuted;
        final int inputHint;

        final int primary;
        final int primaryBright;
        final int heroStart;
        final int heroEnd;
        final int accentSoftBg;
        final int accentSoftBorder;
        final int accentOnSoft;

        final int statusActiveText;
        final int statusActiveBg;
        final int statusActiveStroke;

        final int statusWarnTitle;
        final int statusWarnText;
        final int statusWarnAccent;
        final int statusWarnBg;
        final int statusWarnStroke;

        final int statusMutedText;
        final int statusMutedBg;
        final int statusMutedStroke;

        final int dangerText;
        final int dangerBg;

        final int rippleDark;
        final int rippleLight;
        final int rippleDanger;

        Palette(boolean isDark, AccentPreset accent) {
            this.isDark = isDark;
            this.accent = accent;

            this.primary = isDark ? accent.primaryBright : accent.primary;
            this.primaryBright = accent.primaryBright;
            this.heroStart = accent.heroStart;
            this.heroEnd = accent.heroEnd;

            if (isDark) {
                this.bgCanvas = Color.parseColor("#0B1120");
                this.surface = Color.parseColor("#111827");
                this.surfaceSubtle = Color.parseColor("#1E293B");
                this.surfaceIconSoft = Color.parseColor("#1E293B");
                this.borderSubtle = Color.parseColor("#263248");
                this.borderInput = Color.parseColor("#334155");
                this.dividerLight = Color.parseColor("#1E293B");

                this.textPrimary = Color.parseColor("#F8FAFC");
                this.textSecondary = Color.parseColor("#CBD5E1");
                this.textMuted = Color.parseColor("#94A3B8");
                this.inputHint = Color.parseColor("#64748B");

                this.accentSoftBg = accent.darkSoftBg;
                this.accentSoftBorder = accent.darkSoftBorder;
                this.accentOnSoft = accent.darkOnSoft;

                this.statusActiveText = Color.parseColor("#34D399");
                this.statusActiveBg = Color.parseColor("#064E3B");
                this.statusActiveStroke = Color.parseColor("#065F46");

                this.statusWarnTitle = Color.parseColor("#FDE68A");
                this.statusWarnText = Color.parseColor("#FBBF24");
                this.statusWarnAccent = Color.parseColor("#F59E0B");
                this.statusWarnBg = Color.parseColor("#451A03");
                this.statusWarnStroke = Color.parseColor("#78350F");

                this.statusMutedText = Color.parseColor("#94A3B8");
                this.statusMutedBg = Color.parseColor("#1E293B");
                this.statusMutedStroke = Color.parseColor("#334155");

                this.dangerText = Color.parseColor("#F87171");
                this.dangerBg = Color.parseColor("#450A0A");

                this.rippleDark = Color.parseColor("#26FFFFFF");
                this.rippleLight = Color.parseColor("#33FFFFFF");
                this.rippleDanger = Color.parseColor("#26EF4444");
            } else {
                this.bgCanvas = Color.parseColor("#F4F5F8");
                this.surface = Color.parseColor("#FFFFFF");
                this.surfaceSubtle = Color.parseColor("#F7F8FB");
                this.surfaceIconSoft = Color.parseColor("#F1F4F9");
                this.borderSubtle = Color.parseColor("#E5E9F2");
                this.borderInput = Color.parseColor("#CBD5E1");
                this.dividerLight = Color.parseColor("#EEF1F6");

                this.textPrimary = Color.parseColor("#0F172A");
                this.textSecondary = Color.parseColor("#475569");
                this.textMuted = Color.parseColor("#64748B");
                this.inputHint = Color.parseColor("#94A3B8");

                this.accentSoftBg = accent.lightSoftBg;
                this.accentSoftBorder = accent.lightSoftBorder;
                this.accentOnSoft = accent.lightOnSoft;

                this.statusActiveText = Color.parseColor("#059669");
                this.statusActiveBg = Color.parseColor("#ECFDF5");
                this.statusActiveStroke = Color.parseColor("#A7F3D0");

                this.statusWarnTitle = Color.parseColor("#92400E");
                this.statusWarnText = Color.parseColor("#B45309");
                this.statusWarnAccent = Color.parseColor("#D97706");
                this.statusWarnBg = Color.parseColor("#FEF3C7");
                this.statusWarnStroke = Color.parseColor("#FDE68A");

                this.statusMutedText = Color.parseColor("#64748B");
                this.statusMutedBg = Color.parseColor("#F1F5F9");
                this.statusMutedStroke = Color.parseColor("#E2E8F0");

                this.dangerText = Color.parseColor("#DC2626");
                this.dangerBg = Color.parseColor("#FEF2F2");

                this.rippleDark = Color.parseColor("#1A1D4ED8");
                this.rippleLight = Color.parseColor("#33FFFFFF");
                this.rippleDanger = Color.parseColor("#1ADC2626");
            }
        }
    }
}
