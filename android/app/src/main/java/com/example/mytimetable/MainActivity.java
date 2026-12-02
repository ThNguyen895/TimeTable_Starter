package com.example.mytimetable;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.room.InvalidationTracker;

import com.example.mytimetable.dao.CategoryDao;
import com.example.mytimetable.dao.ReminderDao;
import com.example.mytimetable.dao.ScheduleDao;
import com.example.mytimetable.database.AppDatabase;
import com.example.mytimetable.model.Category;
import com.example.mytimetable.model.Reminder;
import com.example.mytimetable.model.Schedule;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int TAB_OVERVIEW = 0;
    private static final int TAB_SCHEDULES = 1;
    private static final int TAB_REMINDERS = 2;
    private static final int TAB_STATS = 3;
    private static final int TAB_PROFILE = 4;

    private static final int REQ_CSV_IMPORT = 2001;
    private static final int REQ_CSV_EXPORT = 2002;
    private static final int REQ_CSV_SAMPLE = 2003;
    private static final int REQ_OCR_CAMERA = 2004;
    private static final int REQ_OCR_GALLERY = 2005;

    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final String[] DAYS = {
            "Chủ nhật", "Thứ hai", "Thứ ba", "Thứ tư", "Thứ năm", "Thứ sáu", "Thứ bảy"
    };
    private static final String[] WEEK_SHORT_LABELS = {
            "Th 2", "Th 3", "Th 4", "Th 5", "Th 6", "Th 7", "CN"
    };
    private static final String[] CATEGORY_COLORS = {
            "#2563EB", "#059669", "#D97706", "#7C3AED",
            "#E11D48", "#0D9488", "#0284C7", "#EA580C"
    };

    private AppDatabase database;
    private ScheduleDao scheduleDao;
    private ReminderDao reminderDao;
    private CategoryDao categoryDao;

    private ThemeConfig.Palette palette;

    // Shell views updated dynamically on theme/accent switch
    private LinearLayout shellLayout;
    private LinearLayout topBar;
    private View topDivider;
    private LinearLayout bottomBar;
    private View bottomDivider;
    private ImageView brandLogo;
    private TextView brandTitle;
    private TextView brandSubtitle;
    private LinearLayout offlineChip;
    private TextView offlineChipText;
    private LinearLayout searchShortcutBtn;
    private ImageView searchShortcutIcon;
    private LinearLayout themeToggleBtn;
    private ImageView themeToggleIcon;
    private TextView avatarView;

    private ScrollView contentScroll;
    private LinearLayout contentContainer;
    private LinearLayout scanNavBtn;
    private ImageView scanNavIcon;
    private Uri pendingCameraUri;
    private View overviewSchedulesCard;
    private LinearLayout schedulesListContainer;
    private EditText scheduleSearchInput;
    private TextView scheduleSearchClear;
    private TextView schedulesCountSubtitle;
    private final LinearLayout[] navTabs = new LinearLayout[4];
    private final ImageView[] navIcons = new ImageView[4];
    private final TextView[] navLabels = new TextView[4];

    private int activeTab = TAB_OVERVIEW;
    private int lastMainTab = TAB_OVERVIEW;
    private boolean appearanceExpanded = false;
    private boolean statsShowHours = true;
    private Integer selectedCategoryFilterId = null;
    private String scheduleSearchQuery = "";
    private final Calendar selectedDate = Calendar.getInstance();
    private List<Schedule> cachedSchedules = new ArrayList<>();
    private List<Reminder> cachedReminders = new ArrayList<>();
    private List<Category> cachedCategories = new ArrayList<>();
    private Map<Integer, Category> categoryMap = new HashMap<>();

    private final InvalidationTracker.Observer dataObserver =
            new InvalidationTracker.Observer("schedules", "reminders", "categories") {
                @Override
                public void onInvalidated(Set<String> tables) {
                    if (tables.contains("schedules")) loadSchedules();
                    if (tables.contains("reminders")) loadReminders();
                    if (tables.contains("categories")) loadCategories();
                }
            };

    @Override
    protected void attachBaseContext(Context base) {
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.setLocale(VIETNAMESE);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        normalizeToMidnight(selectedDate);
        palette = ThemeConfig.resolvePalette(this);
        database = AppDatabase.getInstance(this);
        scheduleDao = database.scheduleDao();
        reminderDao = database.reminderDao();
        categoryDao = database.categoryDao();
        buildShell();
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            database.getInvalidationTracker().addObserver(dataObserver);
            AppDatabase.seedDefaultCategoriesIfEmpty(database);
            loadCategories();
        });
        loadSchedules();
        AppDatabase.DATA_EXECUTOR.execute(() ->
                OneTimeReminderScheduler.restorePending(getApplicationContext(), reminderDao));
        requestNotificationPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        palette = ThemeConfig.resolvePalette(this);
        applyThemeChrome();
        loadReminders();
        renderCurrentTab();
    }

    @Override
    protected void onDestroy() {
        AppDatabase.DATA_EXECUTOR.execute(() ->
                database.getInvalidationTracker().removeObserver(dataObserver));
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) {
            return;
        }
        if (requestCode == REQ_OCR_CAMERA) {
            if (pendingCameraUri != null) {
                Uri captured = pendingCameraUri;
                pendingCameraUri = null;
                startOcrScan(captured);
            }
            return;
        }
        if (data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_CSV_IMPORT) {
            handleCsvImportUri(uri);
        } else if (requestCode == REQ_CSV_EXPORT) {
            handleCsvExportUri(uri, false);
        } else if (requestCode == REQ_CSV_SAMPLE) {
            handleCsvExportUri(uri, true);
        } else if (requestCode == REQ_OCR_GALLERY) {
            startOcrScan(uri);
        }
    }

    private void buildShell() {
        shellLayout = column();

        // 1. Top App Bar
        topBar = buildTopBar();
        shellLayout.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        topDivider = new View(this);
        shellLayout.addView(topDivider, new LinearLayout.LayoutParams(-1, dp(1)));

        // 2. Scrollable Content Area (clean bottom padding since Scan is docked in bottom bar)
        contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setClipToPadding(false);

        contentContainer = column();
        contentContainer.setClipToPadding(false);
        contentContainer.setPadding(dp(16), dp(14), dp(16), dp(32));
        contentScroll.addView(contentContainer, new ScrollView.LayoutParams(-1, -2));
        shellLayout.addView(contentScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 3. Bottom Navigation Bar (2-1-2 symmetry with centered Scan button)
        bottomDivider = new View(this);
        shellLayout.addView(bottomDivider, new LinearLayout.LayoutParams(-1, dp(1)));

        bottomBar = buildBottomNav();
        shellLayout.addView(bottomBar, new LinearLayout.LayoutParams(-1, -2));

        ViewCompat.setOnApplyWindowInsetsListener(shellLayout, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, 0, bars.right, 0);
            topBar.setPadding(dp(16), bars.top + dp(10), dp(16), dp(10));
            bottomBar.setPadding(dp(6), dp(6), dp(6), bars.bottom + dp(6));
            return insets;
        });

        setContentView(shellLayout);
        applyThemeAndRefresh();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(16), dp(10));

        // Brand Logo
        brandLogo = new ImageView(this);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(34), dp(34));
        logoParams.rightMargin = dp(10);
        bar.addView(brandLogo, logoParams);

        // Brand Title + Subtitle
        LinearLayout brandCol = column();
        brandTitle = new TextView(this);
        brandTitle.setText("Smart Timetable");
        brandTitle.setTextSize(16);
        brandTitle.setTypeface(Typeface.DEFAULT_BOLD);
        brandCol.addView(brandTitle);

        brandSubtitle = new TextView(this);
        brandSubtitle.setText("QUẢN LÝ HỌC TẬP");
        brandSubtitle.setTextSize(9);
        brandSubtitle.setTypeface(Typeface.DEFAULT_BOLD);
        brandSubtitle.setLetterSpacing(0.08f);
        brandCol.addView(brandSubtitle);

        bar.addView(brandCol, new LinearLayout.LayoutParams(0, -2, 1f));

        // Offline dot pill
        offlineChip = row();
        offlineChip.setGravity(Gravity.CENTER_VERTICAL);
        offlineChip.setPadding(dp(8), dp(4), dp(8), dp(4));

        View greenDot = new View(this);
        greenDot.setBackground(roundedRect(Color.parseColor("#10B981"), Color.TRANSPARENT, dp(4), 0));
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(6), dp(6));
        dotParams.rightMargin = dp(5);
        offlineChip.addView(greenDot, dotParams);

        offlineChipText = new TextView(this);
        offlineChipText.setText("Offline");
        offlineChipText.setTextSize(11);
        offlineChipText.setTypeface(Typeface.DEFAULT_BOLD);
        offlineChip.addView(offlineChipText);

        LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, -2);
        chipParams.rightMargin = dp(6);
        bar.addView(offlineChip, chipParams);

        // Quick Search Shortcut Button
        searchShortcutBtn = column();
        searchShortcutBtn.setGravity(Gravity.CENTER);
        searchShortcutBtn.setContentDescription("Tìm kiếm môn học");
        searchShortcutIcon = new ImageView(this);
        searchShortcutBtn.addView(searchShortcutIcon, new LinearLayout.LayoutParams(dp(17), dp(17)));
        searchShortcutBtn.setOnClickListener(v -> openScheduleSearch());
        LinearLayout.LayoutParams searchP = new LinearLayout.LayoutParams(dp(34), dp(34));
        searchP.rightMargin = dp(6);
        bar.addView(searchShortcutBtn, searchP);

        // Quick Light/Dark Toggle Button
        themeToggleBtn = column();
        themeToggleBtn.setGravity(Gravity.CENTER);
        themeToggleBtn.setContentDescription("Đổi giao diện Sáng/Tối");
        themeToggleIcon = new ImageView(this);
        themeToggleBtn.addView(themeToggleIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        themeToggleBtn.setOnClickListener(v -> {
            String nextMode = palette.isDark ? ThemeConfig.MODE_LIGHT : ThemeConfig.MODE_DARK;
            ThemeConfig.setThemeMode(this, nextMode);
            palette = ThemeConfig.resolvePalette(this);
            applyThemeAndRefresh();
        });
        LinearLayout.LayoutParams toggleP = new LinearLayout.LayoutParams(dp(34), dp(34));
        toggleP.rightMargin = dp(6);
        bar.addView(themeToggleBtn, toggleP);

        // Top-Right User Avatar Button (#2 -> opens integrated Hồ sơ & Thiết bị screen)
        avatarView = new TextView(this);
        avatarView.setText(ThemeConfig.getUserInitials(this));
        avatarView.setTextSize(12);
        avatarView.setTypeface(Typeface.DEFAULT_BOLD);
        avatarView.setGravity(Gravity.CENTER);
        avatarView.setContentDescription("Thông tin người dùng & Thiết bị");
        avatarView.setOnClickListener(v -> {
            if (activeTab == TAB_PROFILE) {
                activeTab = lastMainTab;
            } else {
                lastMainTab = activeTab;
                activeTab = TAB_PROFILE;
            }
            applyThemeAndRefresh();
            contentScroll.scrollTo(0, 0);
        });
        bar.addView(avatarView, new LinearLayout.LayoutParams(dp(36), dp(36)));

        return bar;
    }

    private LinearLayout buildBottomNav() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));

        // 2-1-2 symmetry: [Tổng quan] [Lịch học] (Scan) [Nhắc hẹn] [Thống kê]
        addNavTabSlot(bar, TAB_OVERVIEW, "Tổng quan");
        addNavTabSlot(bar, TAB_SCHEDULES, "Lịch học");

        // Center Slot: Prominent Embedded Scan Button
        LinearLayout scanSlot = column();
        scanSlot.setGravity(Gravity.CENTER);
        scanNavBtn = column();
        scanNavBtn.setGravity(Gravity.CENTER);
        scanNavBtn.setElevation(dp(3));
        scanNavBtn.setContentDescription("Quét ảnh lịch học");
        scanNavBtn.setOnClickListener(v -> showOcrChooserDialog());
        scanNavIcon = new ImageView(this);
        scanNavBtn.addView(scanNavIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        scanSlot.addView(scanNavBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));
        bar.addView(scanSlot, new LinearLayout.LayoutParams(0, -2, 1f));

        addNavTabSlot(bar, TAB_REMINDERS, "Nhắc hẹn");
        addNavTabSlot(bar, TAB_STATS, "Thống kê");

        return bar;
    }

    private void addNavTabSlot(LinearLayout bar, int tabIndex, String title) {
        LinearLayout tab = column();
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(dp(2), dp(6), dp(2), dp(6));
        tab.setOnClickListener(v -> {
            if (activeTab != tabIndex) {
                activeTab = tabIndex;
                lastMainTab = tabIndex;
                applyThemeAndRefresh();
                contentScroll.scrollTo(0, 0);
            }
        });

        ImageView icon = new ImageView(this);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(19), dp(19));
        iconParams.bottomMargin = dp(3);
        tab.addView(icon, iconParams);

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(10.5f);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        tab.addView(label);

        navTabs[tabIndex] = tab;
        navIcons[tabIndex] = icon;
        navLabels[tabIndex] = label;

        LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(0, -2, 1f);
        tabParams.leftMargin = dp(2);
        tabParams.rightMargin = dp(2);
        bar.addView(tab, tabParams);
    }

    private void applyThemeAndRefresh() {
        applyThemeChrome();
        updateNavSelection();
        renderCurrentTab();
    }

    private void applyThemeChrome() {
        if (shellLayout == null) return;
        float d = density();

        // System bars
        if (getWindow() != null) {
            getWindow().setStatusBarColor(palette.surface);
            getWindow().setNavigationBarColor(palette.surface);
            WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), shellLayout);
            if (bars != null) {
                bars.setAppearanceLightStatusBars(!palette.isDark);
                bars.setAppearanceLightNavigationBars(!palette.isDark);
            }
        }

        shellLayout.setBackgroundColor(palette.surface);
        topBar.setBackgroundColor(palette.surface);
        topDivider.setBackgroundColor(palette.borderSubtle);
        contentScroll.setBackgroundColor(palette.bgCanvas);
        contentContainer.setBackgroundColor(palette.bgCanvas);
        bottomDivider.setBackgroundColor(palette.borderSubtle);
        bottomBar.setBackgroundColor(palette.surface);

        brandLogo.setImageDrawable(UiIcons.appLogo(palette.primary, d));
        brandTitle.setTextColor(palette.textPrimary);
        brandSubtitle.setTextColor(palette.textMuted);

        offlineChip.setBackground(roundedRect(
                palette.statusActiveBg, palette.statusActiveStroke, dp(999), dp(1)));
        offlineChipText.setTextColor(palette.statusActiveText);

        searchShortcutBtn.setBackground(rippleRounded(
                palette.surfaceSubtle, palette.borderSubtle, palette.rippleDark, dp(17), dp(1)));
        searchShortcutIcon.setImageDrawable(UiIcons.search(palette.textSecondary, d));

        themeToggleBtn.setBackground(rippleRounded(
                palette.surfaceSubtle, palette.borderSubtle, palette.rippleDark, dp(17), dp(1)));
        themeToggleIcon.setImageDrawable(palette.isDark
                ? UiIcons.sun(Color.parseColor("#FBBF24"), d)
                : UiIcons.moon(palette.textSecondary, d));

        boolean profileActive = (activeTab == TAB_PROFILE);
        avatarView.setText(ThemeConfig.getUserInitials(this));
        avatarView.setTextColor(profileActive ? Color.WHITE : palette.accentOnSoft);
        avatarView.setBackground(rippleRounded(
                profileActive ? palette.primary : palette.accentSoftBg,
                profileActive ? palette.accentSoftBorder : palette.borderSubtle,
                profileActive ? palette.rippleLight : palette.rippleDark,
                dp(18),
                profileActive ? dp(2) : dp(1)));

        if (scanNavBtn != null && scanNavIcon != null) {
            GradientDrawable fabBg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{palette.heroStart, palette.heroEnd});
            fabBg.setShape(GradientDrawable.OVAL);
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.OVAL);
            mask.setColor(Color.WHITE);
            scanNavBtn.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(palette.rippleLight), fabBg, mask));
            scanNavIcon.setImageDrawable(UiIcons.scan(Color.WHITE, d));
        }
    }

    private void updateNavSelection() {
        float d = density();
        for (int i = 0; i < 4; i++) {
            boolean selected = (i == activeTab);
            int color = selected ? palette.accentOnSoft : palette.textMuted;
            navTabs[i].setBackground(rippleRounded(
                    selected ? palette.accentSoftBg : Color.TRANSPARENT,
                    Color.TRANSPARENT, palette.rippleDark, dp(12), 0));
            navLabels[i].setTextColor(color);
            navLabels[i].setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            switch (i) {
                case TAB_OVERVIEW:
                    navIcons[i].setImageDrawable(UiIcons.dashboard(color, d));
                    break;
                case TAB_SCHEDULES:
                    navIcons[i].setImageDrawable(UiIcons.calendar(color, d));
                    break;
                case TAB_REMINDERS:
                    navIcons[i].setImageDrawable(UiIcons.bell(color, d));
                    break;
                default:
                    navIcons[i].setImageDrawable(UiIcons.stats(color, d));
                    break;
            }
        }
    }

    private void renderCurrentTab() {
        if (contentContainer == null || isDestroyed()) return;
        contentContainer.removeAllViews();
        switch (activeTab) {
            case TAB_OVERVIEW:
                renderOverviewTab();
                break;
            case TAB_SCHEDULES:
                renderAllSchedulesTab();
                break;
            case TAB_REMINDERS:
                renderAllRemindersTab();
                break;
            case TAB_STATS:
                renderStatsTab();
                break;
            case TAB_PROFILE:
                renderProfileAndDeviceTab();
                break;
        }
    }

    // ==================== TAB 1: TỔNG QUAN (MOCKUP DASHBOARD) ====================

    private void renderOverviewTab() {
        long selectedMillis = selectedDate.getTimeInMillis();
        String selectedFullDate = capitalizeFirst(format("EEEE, dd/MM/yyyy", selectedMillis));

        // 1. Hero Banner Card (prominent & balanced, date + title only, no description line)
        LinearLayout hero = column();
        hero.setPadding(dp(20), dp(20), dp(112), dp(20));
        hero.setMinimumHeight(dp(106));
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setBackground(UiIcons.heroBannerBackground(
                palette.heroStart, palette.heroEnd, palette.accent.primary, density()));
        hero.setElevation(dp(2));

        TextView dateUpper = new TextView(this);
        dateUpper.setText(format("EEEE, dd/MM/yyyy", selectedMillis).toUpperCase(VIETNAMESE));
        dateUpper.setTextSize(11.5f);
        dateUpper.setTypeface(Typeface.DEFAULT_BOLD);
        dateUpper.setLetterSpacing(0.06f);
        dateUpper.setTextColor(Color.parseColor("#E0E7FF"));
        hero.addView(dateUpper);

        TextView heroTitle = new TextView(this);
        heroTitle.setText("Tổng quan");
        heroTitle.setTextSize(26.5f);
        heroTitle.setTypeface(Typeface.DEFAULT_BOLD);
        heroTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams titleP = new LinearLayout.LayoutParams(-1, -2);
        titleP.topMargin = dp(4);
        hero.addView(heroTitle, titleP);

        contentContainer.addView(hero, marginBottom(dp(12)));

        // Optional Exact Alarm Warning Banner (API 31+)
        if (needsExactAlarmPermission()) {
            contentContainer.addView(buildExactAlarmBanner(), marginBottom(dp(12)));
        }

        // 2. 3 Stat Cards Row
        int totalSchedules = cachedSchedules.size();
        int upcomingReminders = countUpcomingReminders(cachedReminders);
        List<ConflictPair> conflictPairs = computeConflictPairs(cachedSchedules);

        LinearLayout statsRow = row();
        addStatCard(statsRow, UiIcons.calendar(palette.accentOnSoft, density()), palette.accentSoftBg,
                "Lịch học trong tuần", String.valueOf(totalSchedules), 0, null, false);
        addStatCard(statsRow, UiIcons.bell(palette.accentOnSoft, density()), palette.accentSoftBg,
                "Nhắc hẹn sắp tới", String.valueOf(upcomingReminders), 1, null, false);
        addStatCard(statsRow, UiIcons.warning(palette.statusWarnAccent, density()), palette.statusWarnBg,
                "Cặp lịch bị trùng", String.valueOf(conflictPairs.size()), 2, () -> {
                    if (conflictPairs.isEmpty()) {
                        toast("Không có cặp lịch nào bị trùng");
                    } else {
                        showConflictPairsDialog(conflictPairs);
                    }
                }, !conflictPairs.isEmpty());
        contentContainer.addView(statsRow, marginBottom(dp(12)));

        // 3. Interactive "Tuần học" Card
        contentContainer.addView(buildWeekCalendarCard(), marginBottom(dp(12)));

        // 4. Selected-Day "Lịch học" Card
        overviewSchedulesCard = buildSelectedDaySchedulesCard(selectedFullDate);
        contentContainer.addView(overviewSchedulesCard, marginBottom(dp(12)));

        // 5. Selected-Day "Nhắc hẹn" Card
        contentContainer.addView(buildSelectedDayRemindersCard(selectedFullDate), marginBottom(dp(8)));
    }

    private void addStatCard(LinearLayout parent, Drawable iconDrawable, int iconBgColor,
                             String labelText, String valueText, int pos,
                             Runnable onClick, boolean highlightWarn) {
        LinearLayout card = column();
        card.setPadding(dp(11), dp(11), dp(11), dp(11));
        int strokeColor = highlightWarn ? palette.statusWarnStroke : palette.borderSubtle;
        if (onClick != null) {
            card.setBackground(rippleRounded(palette.surface, strokeColor, palette.rippleDark, dp(14), dp(1)));
            card.setOnClickListener(v -> onClick.run());
        } else {
            card.setBackground(roundedRect(palette.surface, strokeColor, dp(14), dp(1)));
        }
        card.setElevation(dp(1));

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout iconBox = column();
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedRect(iconBgColor, Color.TRANSPARENT, dp(10), 0));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(iconDrawable);
        iconBox.addView(iv, new LinearLayout.LayoutParams(dp(17), dp(17)));
        LinearLayout.LayoutParams boxP = new LinearLayout.LayoutParams(dp(32), dp(32));
        boxP.rightMargin = dp(8);
        top.addView(iconBox, boxP);

        TextView count = new TextView(this);
        count.setText(valueText);
        count.setTextSize(20);
        count.setTypeface(Typeface.DEFAULT_BOLD);
        count.setTextColor(highlightWarn ? palette.statusWarnText : palette.textPrimary);
        top.addView(count);

        card.addView(top);

        TextView label = new TextView(this);
        label.setText(labelText);
        label.setTextSize(11);
        label.setTextColor(palette.textMuted);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lblP = new LinearLayout.LayoutParams(-1, -2);
        lblP.topMargin = dp(7);
        card.addView(label, lblP);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0, -1, 1f);
        if (pos == 0) {
            cardParams.rightMargin = dp(4);
        } else if (pos == 1) {
            cardParams.leftMargin = dp(3);
            cardParams.rightMargin = dp(3);
        } else {
            cardParams.leftMargin = dp(4);
        }
        parent.addView(card, cardParams);
    }

    private LinearLayout buildWeekCalendarCard() {
        LinearLayout card = whiteCard();

        Calendar weekStart = getWeekStart(selectedDate);
        Calendar weekEnd = (Calendar) weekStart.clone();
        weekEnd.add(Calendar.DAY_OF_YEAR, 6);

        // Header
        TextView title = new TextView(this);
        title.setText("Tuần học");
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        card.addView(title);

        TextView range = new TextView(this);
        range.setText(format("dd/MM/yyyy", weekStart.getTimeInMillis()) + " – "
                + format("dd/MM/yyyy", weekEnd.getTimeInMillis()));
        range.setTextSize(12);
        range.setTextColor(palette.textMuted);
        LinearLayout.LayoutParams rangeP = new LinearLayout.LayoutParams(-1, -2);
        rangeP.topMargin = dp(2);
        rangeP.bottomMargin = dp(10);
        card.addView(range, rangeP);

        // Controls Row: <  Hôm nay  >   [📅]
        LinearLayout controls = row();
        controls.setGravity(Gravity.CENTER_VERTICAL);

        Button prevBtn = outlineControlButton("‹");
        prevBtn.setContentDescription("Tuần trước");
        prevBtn.setOnClickListener(v -> {
            selectedDate.add(Calendar.DAY_OF_YEAR, -7);
            renderCurrentTab();
        });
        LinearLayout.LayoutParams prevP = new LinearLayout.LayoutParams(dp(34), dp(34));
        prevP.rightMargin = dp(5);
        controls.addView(prevBtn, prevP);

        Button todayBtn = outlineControlButton("Hôm nay");
        todayBtn.setTextSize(12);
        todayBtn.setPadding(dp(12), 0, dp(12), 0);
        todayBtn.setOnClickListener(v -> {
            Calendar now = Calendar.getInstance();
            selectedDate.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
            normalizeToMidnight(selectedDate);
            renderCurrentTab();
        });
        LinearLayout.LayoutParams todayP = new LinearLayout.LayoutParams(-2, dp(34));
        todayP.rightMargin = dp(5);
        controls.addView(todayBtn, todayP);

        Button nextBtn = outlineControlButton("›");
        nextBtn.setContentDescription("Tuần sau");
        nextBtn.setOnClickListener(v -> {
            selectedDate.add(Calendar.DAY_OF_YEAR, 7);
            renderCurrentTab();
        });
        controls.addView(nextBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        View spacer = new View(this);
        controls.addView(spacer, new LinearLayout.LayoutParams(0, dp(1), 1f));

        // Compact Calendar Icon Button (DatePicker)
        LinearLayout datePickerBtn = column();
        datePickerBtn.setGravity(Gravity.CENTER);
        datePickerBtn.setContentDescription("Chọn ngày");
        datePickerBtn.setBackground(rippleRounded(palette.surface, palette.borderInput, palette.rippleDark, dp(10), dp(1)));
        datePickerBtn.setOnClickListener(v -> new DatePickerDialog(this, dialogThemeRes(), (picker, year, month, day) -> {
            selectedDate.set(year, month, day);
            normalizeToMidnight(selectedDate);
            renderCurrentTab();
        }, selectedDate.get(Calendar.YEAR), selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)).show());

        ImageView calIv = new ImageView(this);
        calIv.setImageDrawable(UiIcons.calendar(palette.accentOnSoft, density()));
        datePickerBtn.addView(calIv, new LinearLayout.LayoutParams(dp(17), dp(17)));

        controls.addView(datePickerBtn, new LinearLayout.LayoutParams(dp(36), dp(34)));
        card.addView(controls, marginBottom(dp(12)));

        // 7 Day Tiles Row (Mon..Sun)
        LinearLayout daysRow = row();
        for (int i = 0; i < 7; i++) {
            Calendar dayCal = (Calendar) weekStart.clone();
            dayCal.add(Calendar.DAY_OF_YEAR, i);
            boolean isSelected = isSameDay(dayCal, selectedDate);
            boolean hasItems = hasScheduleOnDayOfWeek(dayCal.get(Calendar.DAY_OF_WEEK))
                    || hasReminderOnDate(dayCal);

            LinearLayout tile = column();
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(2), dp(9), dp(2), dp(8));
            if (isSelected) {
                tile.setBackground(rippleRounded(
                        palette.accentSoftBg, palette.accentSoftBorder, palette.rippleDark, dp(12), dp(2)));
            } else {
                tile.setBackground(rippleRounded(
                        palette.surfaceSubtle, palette.borderSubtle, palette.rippleDark, dp(12), dp(1)));
            }
            final Calendar targetDay = (Calendar) dayCal.clone();
            tile.setOnClickListener(v -> {
                selectedDate.setTimeInMillis(targetDay.getTimeInMillis());
                normalizeToMidnight(selectedDate);
                renderCurrentTab();
            });

            TextView dowLbl = new TextView(this);
            dowLbl.setText(WEEK_SHORT_LABELS[i]);
            dowLbl.setTextSize(11);
            dowLbl.setGravity(Gravity.CENTER);
            dowLbl.setTypeface(isSelected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            dowLbl.setTextColor(isSelected ? palette.accentOnSoft : palette.textSecondary);
            tile.addView(dowLbl, new LinearLayout.LayoutParams(-2, -2));

            TextView domLbl = new TextView(this);
            domLbl.setText(String.valueOf(dayCal.get(Calendar.DAY_OF_MONTH)));
            domLbl.setTextSize(15);
            domLbl.setTypeface(Typeface.DEFAULT_BOLD);
            domLbl.setTextColor(isSelected ? palette.accentOnSoft : palette.textPrimary);
            LinearLayout.LayoutParams domP = new LinearLayout.LayoutParams(-2, -2);
            domP.topMargin = dp(3);
            tile.addView(domLbl, domP);

            View dot = new View(this);
            dot.setBackground(roundedRect(
                    hasItems ? palette.primaryBright : Color.TRANSPARENT, Color.TRANSPARENT, dp(3), 0));
            LinearLayout.LayoutParams dotP = new LinearLayout.LayoutParams(dp(5), dp(5));
            dotP.topMargin = dp(4);
            tile.addView(dot, dotP);

            LinearLayout.LayoutParams tileP = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) tileP.leftMargin = dp(3);
            if (i < 6) tileP.rightMargin = dp(3);
            daysRow.addView(tile, tileP);
        }
        card.addView(daysRow);

        return card;
    }

    private LinearLayout buildSelectedDaySchedulesCard(String selectedFullDate) {
        LinearLayout card = whiteCard();
        int selectedDow = selectedDate.get(Calendar.DAY_OF_WEEK);

        card.addView(buildSectionCardHeader(
                UiIcons.calendar(palette.accentOnSoft, density()),
                "Lịch học",
                selectedFullDate,
                "+ Thêm lịch",
                () -> showScheduleDialog(null, selectedDow)
        ), marginBottom(dp(12)));

        List<Schedule> daySchedules = new ArrayList<>();
        for (Schedule s : cachedSchedules) {
            if (s.dayOfWeek == selectedDow) {
                daySchedules.add(s);
            }
        }

        if (daySchedules.isEmpty()) {
            card.addView(buildInlineEmptyState(
                    UiIcons.calendar(palette.accentOnSoft, density()),
                    "Chưa có lịch học cho ngày này."));
        } else {
            for (Schedule s : daySchedules) {
                addScheduleItemView(card, s, true);
            }
        }
        return card;
    }

    private LinearLayout buildSelectedDayRemindersCard(String selectedFullDate) {
        LinearLayout card = whiteCard();

        card.addView(buildSectionCardHeader(
                UiIcons.bell(palette.accentOnSoft, density()),
                "Nhắc hẹn",
                selectedFullDate,
                "+ Thêm nhắc hẹn",
                () -> showReminderDialog(null, null, false, selectedDate)
        ), marginBottom(dp(12)));

        List<Reminder> dayReminders = new ArrayList<>();
        for (Reminder r : cachedReminders) {
            Calendar rc = Calendar.getInstance();
            rc.setTimeInMillis(r.remindTimeMillis);
            if (isSameDay(rc, selectedDate)) {
                dayReminders.add(r);
            }
        }

        if (dayReminders.isEmpty()) {
            card.addView(buildInlineEmptyState(
                    UiIcons.bell(palette.accentOnSoft, density()),
                    "Chưa có nhắc hẹn cho ngày này."));
        } else {
            for (Reminder r : dayReminders) {
                addReminderItemView(card, r, true);
            }
        }
        return card;
    }

    private LinearLayout buildSectionCardHeader(Drawable icon, String titleText, String dateSubtitle,
                                                String buttonText, Runnable onAdd) {
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = column();
        LinearLayout titleRow = row();
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        LinearLayout.LayoutParams ivP = new LinearLayout.LayoutParams(dp(18), dp(18));
        ivP.rightMargin = dp(7);
        titleRow.addView(iv, ivP);

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        titleRow.addView(title);
        left.addView(titleRow);

        TextView sub = new TextView(this);
        sub.setText(dateSubtitle);
        sub.setTextSize(12);
        sub.setTextColor(palette.textMuted);
        LinearLayout.LayoutParams subP = new LinearLayout.LayoutParams(-1, -2);
        subP.topMargin = dp(2);
        left.addView(sub, subP);

        header.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        Button addBtn = styledButton(buttonText, palette.primary, Color.WHITE,
                Color.TRANSPARENT, palette.rippleLight, 10, true);
        addBtn.setTextSize(12);
        addBtn.setPadding(dp(12), 0, dp(12), 0);
        addBtn.setOnClickListener(v -> onAdd.run());
        header.addView(addBtn, new LinearLayout.LayoutParams(-2, dp(36)));

        return header;
    }

    private LinearLayout buildInlineEmptyState(Drawable icon, String message) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(16), dp(22), dp(16), dp(22));

        LinearLayout iconBox = column();
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedRect(palette.surfaceIconSoft, Color.TRANSPARENT, dp(12), 0));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        iconBox.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout.LayoutParams iconP = new LinearLayout.LayoutParams(dp(42), dp(42));
        iconP.bottomMargin = dp(10);
        box.addView(iconBox, iconP);

        TextView txt = new TextView(this);
        txt.setText(message);
        txt.setTextSize(13);
        txt.setTextColor(palette.textMuted);
        txt.setGravity(Gravity.CENTER);
        box.addView(txt);

        return box;
    }

    // ==================== TAB 2: LỊCH HỌC (ALL WEEKLY SCHEDULES + SEARCH) ====================

    private void openScheduleSearch() {
        if (activeTab != TAB_SCHEDULES) {
            activeTab = TAB_SCHEDULES;
            lastMainTab = TAB_SCHEDULES;
            applyThemeAndRefresh();
        }
        if (contentScroll != null) {
            contentScroll.scrollTo(0, 0);
        }
        if (scheduleSearchInput != null) {
            scheduleSearchInput.post(() -> {
                if (isDestroyed() || scheduleSearchInput == null) return;
                scheduleSearchInput.requestFocus();
                scheduleSearchInput.setSelection(scheduleSearchInput.getText().length());
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(scheduleSearchInput, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        }
    }

    private void renderAllSchedulesTab() {
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = column();
        TextView title = new TextView(this);
        title.setText("Lịch học trong tuần");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        left.addView(title);

        schedulesCountSubtitle = new TextView(this);
        schedulesCountSubtitle.setText(cachedSchedules.size() + " môn học đã lưu");
        schedulesCountSubtitle.setTextSize(12);
        schedulesCountSubtitle.setTextColor(palette.textMuted);
        left.addView(schedulesCountSubtitle);
        header.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        Button csvBtn = styledButton("CSV", palette.surface, palette.accentOnSoft,
                palette.borderInput, palette.rippleDark, 10, true);
        csvBtn.setTextSize(13);
        csvBtn.setPadding(dp(12), 0, dp(12), 0);
        csvBtn.setOnClickListener(v -> showCsvMenuDialog());
        LinearLayout.LayoutParams csvBtnP = new LinearLayout.LayoutParams(-2, dp(38));
        csvBtnP.rightMargin = dp(6);
        header.addView(csvBtn, csvBtnP);

        Button addBtn = styledButton("+ Thêm lịch", palette.primary, Color.WHITE,
                Color.TRANSPARENT, palette.rippleLight, 10, true);
        addBtn.setTextSize(13);
        addBtn.setPadding(dp(14), 0, dp(14), 0);
        addBtn.setOnClickListener(v -> showScheduleDialog(null, 0, selectedCategoryFilterId));
        header.addView(addBtn, new LinearLayout.LayoutParams(-2, dp(38)));
        contentContainer.addView(header, marginBottom(dp(10)));

        // Live Search Bar (never rebuilt on keystroke — updates schedulesListContainer in-place)
        contentContainer.addView(buildScheduleSearchBar(), marginBottom(dp(10)));

        // Category Filter Chip Strip + Manage Button
        contentContainer.addView(buildCategoryFilterStrip(), marginBottom(dp(12)));

        // Dedicated container for filtered schedule cards
        schedulesListContainer = column();
        contentContainer.addView(schedulesListContainer);
        populateSchedulesList();
    }

    private LinearLayout buildScheduleSearchBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(2), dp(8), dp(2));
        bar.setBackground(roundedRect(palette.surface, palette.borderInput, dp(12), dp(1)));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(UiIcons.search(palette.textMuted, density()));
        LinearLayout.LayoutParams iconP = new LinearLayout.LayoutParams(dp(18), dp(18));
        iconP.rightMargin = dp(8);
        bar.addView(icon, iconP);

        scheduleSearchInput = new EditText(this);
        scheduleSearchInput.setHint("Tìm môn học, phòng, lớp...");
        scheduleSearchInput.setHintTextColor(palette.inputHint);
        scheduleSearchInput.setTextColor(palette.textPrimary);
        scheduleSearchInput.setTextSize(14);
        scheduleSearchInput.setSingleLine(true);
        scheduleSearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        scheduleSearchInput.setBackground(null);
        scheduleSearchInput.setPadding(0, dp(9), 0, dp(9));
        scheduleSearchInput.setText(scheduleSearchQuery);
        scheduleSearchInput.setSelection(scheduleSearchQuery.length());
        scheduleSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleSearchQuery = s == null ? "" : s.toString();
                if (scheduleSearchClear != null) {
                    scheduleSearchClear.setVisibility(scheduleSearchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                }
                populateSchedulesList();
            }
        });
        bar.addView(scheduleSearchInput, new LinearLayout.LayoutParams(0, -2, 1f));

        scheduleSearchClear = new TextView(this);
        scheduleSearchClear.setText("✕");
        scheduleSearchClear.setTextSize(13);
        scheduleSearchClear.setTypeface(Typeface.DEFAULT_BOLD);
        scheduleSearchClear.setTextColor(palette.textMuted);
        scheduleSearchClear.setGravity(Gravity.CENTER);
        scheduleSearchClear.setContentDescription("Xóa từ khóa tìm kiếm");
        scheduleSearchClear.setBackground(rippleRounded(
                palette.surfaceSubtle, Color.TRANSPARENT, palette.rippleDark, dp(14), 0));
        scheduleSearchClear.setVisibility(scheduleSearchQuery.isEmpty() ? View.GONE : View.VISIBLE);
        scheduleSearchClear.setOnClickListener(v -> {
            if (scheduleSearchInput != null) {
                scheduleSearchInput.setText("");
            }
        });
        bar.addView(scheduleSearchClear, new LinearLayout.LayoutParams(dp(28), dp(28)));

        return bar;
    }

    private void populateSchedulesList() {
        if (schedulesListContainer == null || isDestroyed()) return;
        schedulesListContainer.removeAllViews();

        String normalizedQuery = normalizeSearchText(scheduleSearchQuery);
        boolean hasSearch = !normalizedQuery.isEmpty();
        boolean hasFilter = selectedCategoryFilterId != null;

        List<Schedule> filtered = new ArrayList<>();
        for (Schedule s : cachedSchedules) {
            if (hasFilter && !selectedCategoryFilterId.equals(s.categoryId)) {
                continue;
            }
            if (hasSearch && !matchesScheduleQuery(s, normalizedQuery)) {
                continue;
            }
            filtered.add(s);
        }

        if (schedulesCountSubtitle != null) {
            if (hasSearch || hasFilter) {
                schedulesCountSubtitle.setText(filtered.size() + " / " + cachedSchedules.size() + " môn học");
            } else {
                schedulesCountSubtitle.setText(cachedSchedules.size() + " môn học đã lưu");
            }
        }

        if (filtered.isEmpty()) {
            LinearLayout card = whiteCard();
            String emptyMsg;
            if (hasSearch) {
                emptyMsg = "Không tìm thấy môn học phù hợp với \"" + scheduleSearchQuery.trim() + "\".";
            } else if (hasFilter) {
                emptyMsg = "Chưa có lịch học trong danh mục này.";
            } else {
                emptyMsg = "Chưa có lịch học nào. Nhấn \"+ Thêm lịch\" để tạo thời khóa biểu.";
            }
            card.addView(buildInlineEmptyState(
                    hasSearch ? UiIcons.search(palette.accentOnSoft, density())
                            : UiIcons.calendar(palette.accentOnSoft, density()),
                    emptyMsg));

            if (hasSearch || hasFilter) {
                LinearLayout btnWrap = column();
                btnWrap.setGravity(Gravity.CENTER_HORIZONTAL);
                Button clearFilterBtn = styledButton("Xóa bộ lọc",
                        palette.accentSoftBg, palette.accentOnSoft, palette.accentSoftBorder,
                        palette.rippleDark, 10, true);
                clearFilterBtn.setTextSize(13);
                clearFilterBtn.setPadding(dp(16), 0, dp(16), 0);
                clearFilterBtn.setOnClickListener(v -> {
                    scheduleSearchQuery = "";
                    selectedCategoryFilterId = null;
                    renderCurrentTab();
                });
                btnWrap.addView(clearFilterBtn, new LinearLayout.LayoutParams(-2, dp(36)));
                card.addView(btnWrap, marginBottom(dp(8)));
            }
            schedulesListContainer.addView(card);
            return;
        }

        int previousDay = 0;
        for (Schedule schedule : filtered) {
            if (schedule.dayOfWeek != previousDay) {
                int day = schedule.dayOfWeek;
                addGroupHeader(schedulesListContainer, day >= 1 && day <= 7 ? DAYS[day - 1] : "Ngày chưa xác định");
                previousDay = day;
            }
            addScheduleItemView(schedulesListContainer, schedule, false);
        }
    }

    private boolean matchesScheduleQuery(Schedule s, String normalizedQuery) {
        if (normalizeSearchText(s.subjectName).contains(normalizedQuery)) return true;
        if (normalizeSearchText(s.room).contains(normalizedQuery)) return true;
        if (normalizeSearchText(s.className).contains(normalizedQuery)) return true;
        if (s.categoryId != null) {
            Category cat = categoryMap.get(s.categoryId);
            if (cat != null && normalizeSearchText(cat.name).contains(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeSearchText(String text) {
        if (text == null) return "";
        String trimmed = text.trim().toLowerCase(VIETNAMESE)
                .replace('đ', 'd')
                .replace('Đ', 'd');
        if (trimmed.isEmpty()) return "";
        String decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    // ==================== TAB 3: NHẮC HẸN (ALL REMINDERS) ====================

    private void renderAllRemindersTab() {
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = column();
        TextView title = new TextView(this);
        title.setText("Tất cả nhắc hẹn");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        left.addView(title);

        TextView sub = new TextView(this);
        sub.setText(cachedReminders.size() + " nhắc hẹn · " + countUpcomingReminders(cachedReminders) + " sắp tới");
        sub.setTextSize(12);
        sub.setTextColor(palette.textMuted);
        left.addView(sub);
        header.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        Button addBtn = styledButton("+ Thêm nhắc hẹn", palette.primary, Color.WHITE,
                Color.TRANSPARENT, palette.rippleLight, 10, true);
        addBtn.setTextSize(13);
        addBtn.setPadding(dp(14), 0, dp(14), 0);
        addBtn.setOnClickListener(v -> showReminderDialog(null, null, false, null));
        header.addView(addBtn, new LinearLayout.LayoutParams(-2, dp(38)));
        contentContainer.addView(header, marginBottom(dp(12)));

        if (cachedReminders.isEmpty()) {
            LinearLayout card = whiteCard();
            card.addView(buildInlineEmptyState(
                    UiIcons.bell(palette.accentOnSoft, density()),
                    "Chưa có nhắc hẹn nào. Nhấn \"+ Thêm nhắc hẹn\" để tạo nhắc nhở một lần."));
            contentContainer.addView(card);
            return;
        }

        String previousDate = "";
        for (Reminder reminder : cachedReminders) {
            String date = capitalizeFirst(format("EEEE, dd/MM/yyyy", reminder.remindTimeMillis));
            if (!date.equals(previousDate)) {
                addGroupHeader(contentContainer, date);
                previousDate = date;
            }
            addReminderItemView(contentContainer, reminder, false);
        }
    }

    // ==================== HỒ SƠ & THIẾT BỊ (USER PROFILE + INTEGRATED DEVICE SETTINGS) ====================

    private void renderProfileAndDeviceTab() {
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Hồ sơ & Thiết bị");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        Button backBtn = cardActionButton("← Quay lại",
                palette.surface, palette.textSecondary, palette.borderSubtle, palette.rippleDark);
        backBtn.setPadding(dp(12), 0, dp(12), 0);
        backBtn.setOnClickListener(v -> {
            activeTab = lastMainTab;
            applyThemeAndRefresh();
            contentScroll.scrollTo(0, 0);
        });
        header.addView(backBtn, new LinearLayout.LayoutParams(-2, dp(34)));
        contentContainer.addView(header, marginBottom(dp(12)));

        // 0. Top Card — Thông tin người dùng (User Profile)
        contentContainer.addView(buildUserProfileCard(), marginBottom(dp(14)));

        // 1. Giao diện & Màu sắc Card (collapsed by default)
        contentContainer.addView(buildAppearanceCard(), marginBottom(dp(14)));

        // 2. Bảng danh mục lịch học Card
        contentContainer.addView(buildCategoryDeviceCard(), marginBottom(dp(14)));

        // 3. Nhập / Xuất lịch học (CSV) Card
        contentContainer.addView(buildCsvDeviceCard(), marginBottom(dp(14)));

        // 4. Offline Status Card
        LinearLayout offlineCard = whiteCard();
        LinearLayout offRow = row();
        offRow.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        dot.setBackground(roundedRect(Color.parseColor("#10B981"), Color.TRANSPARENT, dp(5), 0));
        LinearLayout.LayoutParams dotP = new LinearLayout.LayoutParams(dp(10), dp(10));
        dotP.rightMargin = dp(10);
        offRow.addView(dot, dotP);

        TextView offTitle = new TextView(this);
        offTitle.setText("Lưu trên thiết bị");
        offTitle.setTextSize(16);
        offTitle.setTypeface(Typeface.DEFAULT_BOLD);
        offTitle.setTextColor(palette.textPrimary);
        offRow.addView(offTitle);
        offlineCard.addView(offRow);

        TextView offSub = new TextView(this);
        offSub.setText("Có thể mở lại khi mất mạng. Toàn bộ lịch học và nhắc hẹn được lưu trực tiếp trong Room Database trên thiết bị của bạn.");
        offSub.setTextSize(13);
        offSub.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams offSubP = new LinearLayout.LayoutParams(-1, -2);
        offSubP.topMargin = dp(6);
        offlineCard.addView(offSub, offSubP);
        contentContainer.addView(offlineCard, marginBottom(dp(14)));

        // 5. Permissions Card
        LinearLayout permCard = whiteCard();
        TextView permTitle = new TextView(this);
        permTitle.setText("Quyền thông báo & báo thức");
        permTitle.setTextSize(16);
        permTitle.setTypeface(Typeface.DEFAULT_BOLD);
        permTitle.setTextColor(palette.textPrimary);
        permCard.addView(permTitle, marginBottom(dp(12)));

        boolean notifGranted = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        addPermissionRow(permCard, "Thông báo (Notifications)",
                "Cho phép gửi thông báo lịch học và nhắc hẹn.",
                notifGranted, () -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
                    }
                });

        addDivider(permCard);

        boolean exactGranted = !needsExactAlarmPermission();
        addPermissionRow(permCard, "Báo thức chính xác",
                "Đảm bảo nhắc hẹn đổ chuông đúng giờ trên Android 12+.",
                exactGranted, this::openExactAlarmSettings);

        contentContainer.addView(permCard, marginBottom(dp(14)));
    }

    private LinearLayout buildUserProfileCard() {
        LinearLayout card = whiteCard();

        String displayName = ThemeConfig.getUserDisplayName(this);
        String initials = ThemeConfig.getUserInitials(this);
        String studentId = ThemeConfig.getUserStudentId(this);
        String classDept = ThemeConfig.getUserClassDept(this);
        String email = ThemeConfig.getUserEmail(this);

        // Top row: Large gradient avatar + Name/subtitle + Chỉnh sửa pill
        LinearLayout topRow = row();
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView bigAvatar = new TextView(this);
        bigAvatar.setText(initials);
        bigAvatar.setTextSize(18);
        bigAvatar.setTypeface(Typeface.DEFAULT_BOLD);
        bigAvatar.setTextColor(Color.WHITE);
        bigAvatar.setGravity(Gravity.CENTER);
        GradientDrawable avBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{palette.heroStart, palette.heroEnd});
        avBg.setShape(GradientDrawable.OVAL);
        bigAvatar.setBackground(avBg);
        LinearLayout.LayoutParams avP = new LinearLayout.LayoutParams(dp(52), dp(52));
        avP.rightMargin = dp(12);
        topRow.addView(bigAvatar, avP);

        LinearLayout nameCol = column();
        TextView nameTv = new TextView(this);
        nameTv.setText(displayName);
        nameTv.setTextSize(16);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setTextColor(palette.textPrimary);
        nameTv.setMaxLines(2);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameCol.addView(nameTv);

        String quickSub;
        if (!studentId.isEmpty() && !classDept.isEmpty()) {
            quickSub = studentId + " · " + classDept;
        } else if (!studentId.isEmpty()) {
            quickSub = "MSSV: " + studentId;
        } else if (!classDept.isEmpty()) {
            quickSub = classDept;
        } else {
            quickSub = "Thông tin cá nhân lưu offline";
        }
        TextView subTv = new TextView(this);
        subTv.setText(quickSub);
        subTv.setTextSize(12);
        subTv.setTextColor(palette.textMuted);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subP = new LinearLayout.LayoutParams(-1, -2);
        subP.topMargin = dp(2);
        nameCol.addView(subTv, subP);

        topRow.addView(nameCol, new LinearLayout.LayoutParams(0, -2, 1f));

        Button editBtn = cardActionButton("Chỉnh sửa",
                palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT, palette.rippleDark);
        editBtn.setPadding(dp(12), 0, dp(12), 0);
        editBtn.setOnClickListener(v -> showEditProfileDialog());
        LinearLayout.LayoutParams editP = new LinearLayout.LayoutParams(-2, dp(32));
        editP.leftMargin = dp(8);
        topRow.addView(editBtn, editP);

        card.addView(topRow);
        addDivider(card);

        addProfileInfoRow(card, "Mã sinh viên", studentId);
        addProfileInfoRow(card, "Lớp / Khoa", classDept);
        addProfileInfoRow(card, "Email", email);

        return card;
    }

    private void addProfileInfoRow(LinearLayout parent, String label, String val) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(4), 0, dp(4));

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextSize(12.5f);
        lbl.setTextColor(palette.textMuted);
        r.addView(lbl, new LinearLayout.LayoutParams(dp(100), -2));

        boolean empty = (val == null || val.isEmpty());
        TextView valueTv = new TextView(this);
        valueTv.setText(empty ? "Chưa cập nhật" : val);
        valueTv.setTextSize(13);
        valueTv.setTypeface(empty ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD);
        valueTv.setTextColor(empty ? palette.inputHint : palette.textPrimary);
        valueTv.setSingleLine(true);
        valueTv.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(valueTv, new LinearLayout.LayoutParams(0, -2, 1f));

        parent.addView(r);
    }

    private void showEditProfileDialog() {
        LinearLayout form = form();
        EditText nameInput = field(form, "Họ và tên", "Ví dụ: Nguyễn Văn An",
                ThemeConfig.getUserName(this));
        EditText studentIdInput = field(form, "Mã sinh viên", "Ví dụ: 2380600123",
                ThemeConfig.getUserStudentId(this));
        EditText classDeptInput = field(form, "Lớp / Khoa", "Ví dụ: 23DTHA1 · CNTT",
                ThemeConfig.getUserClassDept(this));
        EditText emailInput = field(form, "Email", "Ví dụ: an.nv@student.edu.vn",
                ThemeConfig.getUserEmail(this));

        AlertDialog dialog = editor("Chỉnh sửa thông tin người dùng", form);
        Button saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        saveBtn.setOnClickListener(v -> {
            ThemeConfig.saveUserProfile(
                    this,
                    value(nameInput),
                    value(studentIdInput),
                    value(classDeptInput),
                    value(emailInput));
            dialog.dismiss();
            applyThemeAndRefresh();
            toast("Đã lưu thông tin người dùng.");
        });
    }

    // ==================== TAB 4: THỐNG KÊ (GREEN CHARTS) ====================

    private void renderStatsTab() {
        int greenPrimary = palette.isDark ? Color.parseColor("#10B981") : Color.parseColor("#059669");
        int greenText = palette.isDark ? Color.parseColor("#34D399") : Color.parseColor("#047857");
        int greenSoftBg = palette.isDark ? Color.parseColor("#064E3B") : Color.parseColor("#ECFDF5");
        int greenSoftBorder = palette.isDark ? Color.parseColor("#065F46") : Color.parseColor("#A7F3D0");

        // Header
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = column();
        TextView title = new TextView(this);
        title.setText("Thống kê");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        left.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Tổng quan thời lượng và phân bổ học tập");
        sub.setTextSize(12);
        sub.setTextColor(palette.textMuted);
        left.addView(sub);
        header.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView badge = createPill("Tuần này", greenSoftBg, greenText, greenSoftBorder);
        header.addView(badge);
        contentContainer.addView(header, marginBottom(dp(14)));

        // Compute weekly hours & sessions (Mon=0..Sat=5, Sun=6)
        float[] hoursByDay = new float[7];
        float[] sessionsByDay = new float[7];
        float totalHours = 0f;
        Map<String, Float> hoursBySubject = new LinkedHashMap<>();

        for (Schedule s : cachedSchedules) {
            float dur = scheduleDurationHours(s);
            totalHours += dur;
            int idx = dayOfWeekToMonIndex(s.dayOfWeek);
            if (idx >= 0 && idx < 7) {
                hoursByDay[idx] += dur;
                sessionsByDay[idx] += 1f;
            }
            String subjKey = (s.subjectName == null || s.subjectName.trim().isEmpty())
                    ? "Khác" : s.subjectName.trim();
            Float prev = hoursBySubject.get(subjKey);
            hoursBySubject.put(subjKey, (prev == null ? 0f : prev) + (dur > 0f ? dur : 1f));
        }

        int upcomingRem = countUpcomingReminders(cachedReminders);
        int totalRem = cachedReminders.size();

        // 1. 3 Green KPI Stat Cards
        LinearLayout kpiRow = row();
        addGreenKpiCard(kpiRow, "Tổng giờ/tuần", StatsCharts.formatHours(totalHours),
                greenText, greenSoftBg, greenSoftBorder, 0);
        addGreenKpiCard(kpiRow, "Buổi học", String.valueOf(cachedSchedules.size()),
                greenText, greenSoftBg, greenSoftBorder, 1);
        addGreenKpiCard(kpiRow, "Nhắc hẹn", upcomingRem + "/" + totalRem,
                greenText, greenSoftBg, greenSoftBorder, 2);
        contentContainer.addView(kpiRow, marginBottom(dp(14)));

        // 2. Card 1 — Biểu đồ cột (Phân bổ theo ngày)
        LinearLayout barCard = whiteCard();
        LinearLayout barHeader = row();
        barHeader.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout barTitleCol = column();
        TextView barTitle = new TextView(this);
        barTitle.setText("Phân bổ theo ngày");
        barTitle.setTextSize(15);
        barTitle.setTypeface(Typeface.DEFAULT_BOLD);
        barTitle.setTextColor(palette.textPrimary);
        barTitleCol.addView(barTitle);

        TextView barSub = new TextView(this);
        barSub.setText(statsShowHours ? "Số giờ học từ Thứ 2 đến Chủ nhật" : "Số buổi học từ Thứ 2 đến Chủ nhật");
        barSub.setTextSize(11);
        barSub.setTextColor(palette.textMuted);
        barTitleCol.addView(barSub);
        barHeader.addView(barTitleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        // Green metric toggle pills (Giờ học | Số buổi)
        LinearLayout toggleWrap = row();
        toggleWrap.setPadding(dp(3), dp(3), dp(3), dp(3));
        toggleWrap.setBackground(roundedRect(greenSoftBg, greenSoftBorder, dp(10), dp(1)));

        Button hoursBtn = styledButton("Giờ học",
                statsShowHours ? greenPrimary : Color.TRANSPARENT,
                statsShowHours ? Color.WHITE : greenText,
                Color.TRANSPARENT, palette.rippleLight, 8, statsShowHours);
        hoursBtn.setTextSize(11);
        hoursBtn.setPadding(dp(8), 0, dp(8), 0);
        hoursBtn.setOnClickListener(v -> {
            if (!statsShowHours) {
                statsShowHours = true;
                renderCurrentTab();
            }
        });
        toggleWrap.addView(hoursBtn, new LinearLayout.LayoutParams(-2, dp(28)));

        Button sessionsBtn = styledButton("Số buổi",
                !statsShowHours ? greenPrimary : Color.TRANSPARENT,
                !statsShowHours ? Color.WHITE : greenText,
                Color.TRANSPARENT, palette.rippleLight, 8, !statsShowHours);
        sessionsBtn.setTextSize(11);
        sessionsBtn.setPadding(dp(8), 0, dp(8), 0);
        sessionsBtn.setOnClickListener(v -> {
            if (statsShowHours) {
                statsShowHours = false;
                renderCurrentTab();
            }
        });
        toggleWrap.addView(sessionsBtn, new LinearLayout.LayoutParams(-2, dp(28)));

        barHeader.addView(toggleWrap);
        barCard.addView(barHeader, marginBottom(dp(12)));

        StatsCharts.WeeklyBarChartView barChart = new StatsCharts.WeeklyBarChartView(this);
        barChart.setData(
                statsShowHours ? hoursByDay : sessionsByDay,
                statsShowHours,
                palette.isDark,
                palette.textPrimary,
                palette.textMuted,
                palette.dividerLight
        );
        barCard.addView(barChart, new LinearLayout.LayoutParams(-1, dp(196)));
        contentContainer.addView(barCard, marginBottom(dp(14)));

        // 3. Card 2 — Biểu đồ vòng tròn (Tỉ lệ theo môn học)
        LinearLayout donutCard = whiteCard();
        TextView donutTitle = new TextView(this);
        donutTitle.setText("Tỉ lệ theo môn học");
        donutTitle.setTextSize(15);
        donutTitle.setTypeface(Typeface.DEFAULT_BOLD);
        donutTitle.setTextColor(palette.textPrimary);
        donutCard.addView(donutTitle);

        TextView donutSub = new TextView(this);
        donutSub.setText("Phân bổ thời lượng học tập trong tuần");
        donutSub.setTextSize(11);
        donutSub.setTextColor(palette.textMuted);
        donutCard.addView(donutSub, marginBottom(dp(14)));

        // Sort subjects descending by hours; group >5 into "Khác"
        List<Map.Entry<String, Float>> entries = new ArrayList<>(hoursBySubject.entrySet());
        Collections.sort(entries, (a, b) -> Float.compare(b.getValue(), a.getValue()));

        List<StatsCharts.Slice> slices = new ArrayList<>();
        float sliceTotal = 0f;
        int maxDirect = entries.size() > 6 ? 5 : entries.size();
        for (int i = 0; i < maxDirect; i++) {
            Map.Entry<String, Float> e = entries.get(i);
            slices.add(new StatsCharts.Slice(e.getKey(), e.getValue(),
                    StatsCharts.GREEN_SHADES[i % StatsCharts.GREEN_SHADES.length]));
            sliceTotal += e.getValue();
        }
        if (entries.size() > 6) {
            float otherSum = 0f;
            for (int i = 5; i < entries.size(); i++) {
                otherSum += entries.get(i).getValue();
            }
            slices.add(new StatsCharts.Slice("Khác", otherSum, StatsCharts.GREEN_SHADES[5]));
            sliceTotal += otherSum;
        }

        LinearLayout donutWrap = column();
        donutWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        StatsCharts.GreenDonutChartView donutChart = new StatsCharts.GreenDonutChartView(this);
        donutChart.setData(slices, StatsCharts.formatHours(totalHours), "Tổng tuần",
                palette.isDark, palette.textPrimary, palette.textMuted);
        donutWrap.addView(donutChart, new LinearLayout.LayoutParams(dp(176), dp(176)));
        donutCard.addView(donutWrap, marginBottom(dp(14)));

        if (slices.isEmpty()) {
            TextView emptyLegend = new TextView(this);
            emptyLegend.setText("Chưa có dữ liệu môn học. Thêm lịch học hoặc nhập CSV để xem tỉ lệ.");
            emptyLegend.setTextSize(12);
            emptyLegend.setTextColor(palette.textMuted);
            emptyLegend.setGravity(Gravity.CENTER);
            donutCard.addView(emptyLegend);
        } else {
            for (StatsCharts.Slice s : slices) {
                int pct = sliceTotal > 0f ? Math.round((s.value / sliceTotal) * 100f) : 0;
                LinearLayout legendRow = row();
                legendRow.setGravity(Gravity.CENTER_VERTICAL);
                legendRow.setPadding(0, dp(5), 0, dp(5));

                View dot = new View(this);
                dot.setBackground(roundedRect(s.color, Color.TRANSPARENT, dp(5), 0));
                LinearLayout.LayoutParams dotP = new LinearLayout.LayoutParams(dp(10), dp(10));
                dotP.rightMargin = dp(10);
                legendRow.addView(dot, dotP);

                TextView name = new TextView(this);
                name.setText(s.label);
                name.setTextSize(13);
                name.setTextColor(palette.textPrimary);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams nameP = new LinearLayout.LayoutParams(0, -2, 1f);
                nameP.rightMargin = dp(8);
                legendRow.addView(name, nameP);

                TextView hrs = new TextView(this);
                hrs.setText(StatsCharts.formatHours(s.value));
                hrs.setTextSize(12);
                hrs.setTypeface(Typeface.DEFAULT_BOLD);
                hrs.setTextColor(palette.textSecondary);
                LinearLayout.LayoutParams hrsP = new LinearLayout.LayoutParams(-2, -2);
                hrsP.rightMargin = dp(8);
                legendRow.addView(hrs, hrsP);

                TextView pctPill = createPill(pct + "%", greenSoftBg, greenText, Color.TRANSPARENT);
                pctPill.setTextSize(11);
                legendRow.addView(pctPill);

                donutCard.addView(legendRow);
            }
        }
        contentContainer.addView(donutCard, marginBottom(dp(14)));

        // 4. Card 3 — Tiến độ nhắc hẹn (green progress bar card)
        LinearLayout remCard = whiteCard();
        TextView remTitle = new TextView(this);
        remTitle.setText("Tiến độ nhắc hẹn");
        remTitle.setTextSize(15);
        remTitle.setTypeface(Typeface.DEFAULT_BOLD);
        remTitle.setTextColor(palette.textPrimary);
        remCard.addView(remTitle, marginBottom(dp(10)));

        int activeCount = 0;
        int notifiedCount = 0;
        int offOrPastCount = 0;
        long now = System.currentTimeMillis();
        for (Reminder r : cachedReminders) {
            if (r.notified) {
                notifiedCount++;
            } else if (r.enabled && r.remindTimeMillis > now) {
                activeCount++;
            } else {
                offOrPastCount++;
            }
        }

        // Segmented horizontal green progress bar
        LinearLayout barTrack = row();
        barTrack.setBackground(roundedRect(palette.surfaceSubtle, palette.borderSubtle, dp(6), dp(1)));
        barTrack.setPadding(dp(2), dp(2), dp(2), dp(2));
        if (totalRem > 0) {
            if (activeCount > 0) {
                View v1 = new View(this);
                v1.setBackground(roundedRect(Color.parseColor("#10B981"), Color.TRANSPARENT, dp(4), 0));
                barTrack.addView(v1, new LinearLayout.LayoutParams(0, dp(8), activeCount));
            }
            if (notifiedCount > 0) {
                View v2 = new View(this);
                v2.setBackground(roundedRect(Color.parseColor("#6EE7B7"), Color.TRANSPARENT, dp(4), 0));
                barTrack.addView(v2, new LinearLayout.LayoutParams(0, dp(8), notifiedCount));
            }
            if (offOrPastCount > 0) {
                View v3 = new View(this);
                v3.setBackground(roundedRect(palette.borderInput, Color.TRANSPARENT, dp(4), 0));
                barTrack.addView(v3, new LinearLayout.LayoutParams(0, dp(8), offOrPastCount));
            }
        } else {
            View emptyBar = new View(this);
            emptyBar.setBackground(roundedRect(greenSoftBg, Color.TRANSPARENT, dp(4), 0));
            barTrack.addView(emptyBar, new LinearLayout.LayoutParams(-1, dp(8)));
        }
        remCard.addView(barTrack, marginBottom(dp(12)));

        LinearLayout remStatsRow = row();
        addMiniLegendCount(remStatsRow, Color.parseColor("#10B981"), "Đang bật", activeCount);
        addMiniLegendCount(remStatsRow, Color.parseColor("#6EE7B7"), "Đã nhắc", notifiedCount);
        addMiniLegendCount(remStatsRow, palette.borderInput, "Đã tắt/qua", offOrPastCount);
        remCard.addView(remStatsRow);

        contentContainer.addView(remCard, marginBottom(dp(8)));
    }

    private void addGreenKpiCard(LinearLayout parent, String labelText, String valueText,
                                 int greenText, int greenSoftBg, int greenSoftBorder, int pos) {
        LinearLayout card = column();
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(roundedRect(palette.surface, greenSoftBorder, dp(14), dp(1)));
        card.setElevation(dp(1));

        TextView val = new TextView(this);
        val.setText(valueText);
        val.setTextSize(20);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setTextColor(greenText);
        card.addView(val);

        TextView lbl = new TextView(this);
        lbl.setText(labelText);
        lbl.setTextSize(11);
        lbl.setTextColor(palette.textMuted);
        lbl.setSingleLine(true);
        lbl.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        card.addView(lbl, lp);

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (pos == 0) {
            cp.rightMargin = dp(5);
        } else if (pos == 1) {
            cp.leftMargin = dp(3);
            cp.rightMargin = dp(3);
        } else {
            cp.leftMargin = dp(5);
        }
        parent.addView(card, cp);
    }

    private void addMiniLegendCount(LinearLayout parent, int dotColor, String label, int count) {
        LinearLayout col = row();
        col.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        dot.setBackground(roundedRect(dotColor, Color.TRANSPARENT, dp(4), 0));
        LinearLayout.LayoutParams dpP = new LinearLayout.LayoutParams(dp(8), dp(8));
        dpP.rightMargin = dp(5);
        col.addView(dot, dpP);

        TextView tv = new TextView(this);
        tv.setText(label + ": " + count);
        tv.setTextSize(12);
        tv.setTextColor(palette.textSecondary);
        col.addView(tv);

        parent.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private static float scheduleDurationHours(Schedule s) {
        if (s == null || !validTime(s.startTime) || !validTime(s.endTime)) return 0f;
        int startMin = Integer.parseInt(s.startTime.substring(0, 2)) * 60
                + Integer.parseInt(s.startTime.substring(3));
        int endMin = Integer.parseInt(s.endTime.substring(0, 2)) * 60
                + Integer.parseInt(s.endTime.substring(3));
        return endMin > startMin ? (endMin - startMin) / 60f : 0f;
    }

    private static int dayOfWeekToMonIndex(int dayOfWeek) {
        // Calendar.MONDAY=2 -> 0 ... Calendar.SATURDAY=7 -> 5, Calendar.SUNDAY=1 -> 6
        if (dayOfWeek == Calendar.SUNDAY) return 6;
        if (dayOfWeek >= Calendar.MONDAY && dayOfWeek <= Calendar.SATURDAY) return dayOfWeek - 2;
        return -1;
    }

    private LinearLayout buildAppearanceCard() {
        LinearLayout card = whiteCard();

        String currentMode = ThemeConfig.getThemeMode(this);
        String currentModeLabel = ThemeConfig.MODE_DARK.equals(currentMode) ? "Tối"
                : ThemeConfig.MODE_SYSTEM.equals(currentMode) ? "Theo máy" : "Sáng";

        // Compact clickable header row (always visible)
        LinearLayout headerRow = row();
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), dp(2), dp(4), dp(2));
        headerRow.setBackground(rippleRounded(
                Color.TRANSPARENT, Color.TRANSPARENT, palette.rippleDark, dp(12), 0));
        headerRow.setOnClickListener(v -> {
            appearanceExpanded = !appearanceExpanded;
            renderCurrentTab();
        });

        // Left tinted icon box
        LinearLayout iconBox = column();
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedRect(palette.accentSoftBg, Color.TRANSPARENT, dp(10), 0));
        ImageView themeIv = new ImageView(this);
        themeIv.setImageDrawable(palette.isDark
                ? UiIcons.sun(palette.accentOnSoft, density())
                : UiIcons.moon(palette.accentOnSoft, density()));
        iconBox.addView(themeIv, new LinearLayout.LayoutParams(dp(18), dp(18)));
        LinearLayout.LayoutParams iconBoxP = new LinearLayout.LayoutParams(dp(36), dp(36));
        iconBoxP.rightMargin = dp(10);
        headerRow.addView(iconBox, iconBoxP);

        // Center title + live summary (colored dot + mode · accent)
        LinearLayout titleCol = column();
        TextView cardTitle = new TextView(this);
        cardTitle.setText("Giao diện & Màu sắc");
        cardTitle.setTextSize(15);
        cardTitle.setTypeface(Typeface.DEFAULT_BOLD);
        cardTitle.setTextColor(palette.textPrimary);
        titleCol.addView(cardTitle);

        LinearLayout summaryRow = row();
        summaryRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sumRowP = new LinearLayout.LayoutParams(-1, -2);
        sumRowP.topMargin = dp(2);

        View colorDot = new View(this);
        colorDot.setBackground(roundedRect(palette.primaryBright, Color.TRANSPARENT, dp(4), 0));
        LinearLayout.LayoutParams cDotP = new LinearLayout.LayoutParams(dp(8), dp(8));
        cDotP.rightMargin = dp(6);
        summaryRow.addView(colorDot, cDotP);

        TextView summaryTxt = new TextView(this);
        summaryTxt.setText(currentModeLabel + " · " + palette.accent.label);
        summaryTxt.setTextSize(12);
        summaryTxt.setTextColor(palette.textMuted);
        summaryRow.addView(summaryTxt);
        titleCol.addView(summaryRow, sumRowP);

        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        // Right expand/collapse indicator pill
        TextView togglePill = createPill(
                appearanceExpanded ? "Thu gọn ▴" : "Chỉnh sửa ▾",
                palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT);
        togglePill.setTextSize(11);
        headerRow.addView(togglePill);

        card.addView(headerRow);

        if (!appearanceExpanded) {
            return card;
        }

        // Expanded editor body
        addDivider(card);

        // 1. Chế độ hiển thị (3-button segmented control)
        TextView modeLabel = new TextView(this);
        modeLabel.setText("Chế độ hiển thị");
        modeLabel.setTextSize(13);
        modeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        modeLabel.setTextColor(palette.textSecondary);
        card.addView(modeLabel, marginBottom(dp(8)));

        LinearLayout segmented = row();
        segmented.setPadding(dp(4), dp(4), dp(4), dp(4));
        segmented.setBackground(roundedRect(palette.surfaceSubtle, palette.borderSubtle, dp(12), dp(1)));

        String[] modes = {ThemeConfig.MODE_LIGHT, ThemeConfig.MODE_DARK, ThemeConfig.MODE_SYSTEM};
        String[] modeNames = {"Sáng", "Tối", "Theo máy"};
        for (int i = 0; i < 3; i++) {
            final String mode = modes[i];
            boolean active = mode.equals(currentMode);
            Button btn = styledButton(
                    modeNames[i],
                    active ? palette.primary : Color.TRANSPARENT,
                    active ? Color.WHITE : palette.textSecondary,
                    Color.TRANSPARENT,
                    active ? palette.rippleLight : palette.rippleDark,
                    9,
                    active
            );
            btn.setTextSize(13);
            btn.setOnClickListener(v -> {
                if (!mode.equals(ThemeConfig.getThemeMode(this))) {
                    ThemeConfig.setThemeMode(this, mode);
                    palette = ThemeConfig.resolvePalette(this);
                    applyThemeAndRefresh();
                }
            });
            LinearLayout.LayoutParams segP = new LinearLayout.LayoutParams(0, dp(36), 1f);
            if (i > 0) segP.leftMargin = dp(4);
            segmented.addView(btn, segP);
        }
        card.addView(segmented, marginBottom(dp(16)));

        // 2. Màu chủ đạo (2 rows x 3 circular swatches)
        TextView accentLabel = new TextView(this);
        accentLabel.setText("Màu chủ đạo");
        accentLabel.setTextSize(13);
        accentLabel.setTypeface(Typeface.DEFAULT_BOLD);
        accentLabel.setTextColor(palette.textSecondary);
        card.addView(accentLabel, marginBottom(dp(10)));

        String currentAccent = ThemeConfig.getAccentKey(this);
        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout swatchRow = row();
            for (int colIdx = 0; colIdx < 3; colIdx++) {
                int idx = rowIdx * 3 + colIdx;
                ThemeConfig.AccentPreset preset = ThemeConfig.ACCENTS[idx];
                boolean selected = preset.key.equals(currentAccent);

                LinearLayout item = column();
                item.setGravity(Gravity.CENTER_HORIZONTAL);
                item.setPadding(dp(6), dp(8), dp(6), dp(8));
                item.setBackground(rippleRounded(
                        selected ? palette.accentSoftBg : palette.surfaceSubtle,
                        selected ? palette.accentSoftBorder : palette.borderSubtle,
                        palette.rippleDark, dp(12), dp(1)));
                item.setOnClickListener(v -> {
                    if (!preset.key.equals(ThemeConfig.getAccentKey(this))) {
                        ThemeConfig.setAccentKey(this, preset.key);
                        palette = ThemeConfig.resolvePalette(this);
                        applyThemeAndRefresh();
                    }
                });

                // Circular swatch with optional white checkmark
                LinearLayout ring = column();
                ring.setGravity(Gravity.CENTER);
                ring.setBackground(roundedRect(
                        preset.primaryBright,
                        selected ? palette.textPrimary : Color.TRANSPARENT,
                        dp(18),
                        selected ? dp(2) : 0));
                if (selected) {
                    ImageView checkIv = new ImageView(this);
                    checkIv.setImageDrawable(UiIcons.check(Color.WHITE, density()));
                    ring.addView(checkIv, new LinearLayout.LayoutParams(dp(16), dp(16)));
                }
                LinearLayout.LayoutParams ringP = new LinearLayout.LayoutParams(dp(34), dp(34));
                ringP.bottomMargin = dp(6);
                item.addView(ring, ringP);

                TextView lbl = new TextView(this);
                lbl.setText(preset.label);
                lbl.setTextSize(11);
                lbl.setSingleLine(true);
                lbl.setGravity(Gravity.CENTER);
                lbl.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                lbl.setTextColor(selected ? palette.accentOnSoft : palette.textSecondary);
                item.addView(lbl, new LinearLayout.LayoutParams(-2, -2));

                LinearLayout.LayoutParams itemP = new LinearLayout.LayoutParams(0, -2, 1f);
                if (colIdx > 0) itemP.leftMargin = dp(4);
                if (colIdx < 2) itemP.rightMargin = dp(4);
                swatchRow.addView(item, itemP);
            }
            card.addView(swatchRow, rowIdx == 0 ? marginBottom(dp(8)) : new LinearLayout.LayoutParams(-1, -2));
        }

        return card;
    }

    private HorizontalScrollView buildCategoryFilterStrip() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout chipRow = row();
        chipRow.setGravity(Gravity.CENTER_VERTICAL);

        // "Tất cả (N)" chip
        boolean allActive = selectedCategoryFilterId == null;
        LinearLayout allChip = createSelectableCategoryChip(
                "Tất cả (" + cachedSchedules.size() + ")",
                palette.primary, allActive, false);
        allChip.setOnClickListener(v -> {
            if (selectedCategoryFilterId != null) {
                selectedCategoryFilterId = null;
                renderCurrentTab();
            }
        });
        LinearLayout.LayoutParams allP = new LinearLayout.LayoutParams(-2, -2);
        allP.rightMargin = dp(6);
        chipRow.addView(allChip, allP);

        // One color-coded chip per category
        for (Category cat : cachedCategories) {
            boolean active = selectedCategoryFilterId != null && selectedCategoryFilterId.equals(cat.id);
            int catColor = parseColorSafe(cat.colorHex, palette.primaryBright);
            int count = countSchedulesInCategory(cat.id);
            LinearLayout chip = createSelectableCategoryChip(
                    cat.name + " (" + count + ")", catColor, active, true);
            chip.setOnClickListener(v -> {
                selectedCategoryFilterId = active ? null : cat.id;
                renderCurrentTab();
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dp(6);
            chipRow.addView(chip, cp);
        }

        // Manage Categories button chip
        LinearLayout manageChip = row();
        manageChip.setGravity(Gravity.CENTER_VERTICAL);
        manageChip.setPadding(dp(11), dp(7), dp(11), dp(7));
        manageChip.setBackground(rippleRounded(
                palette.accentSoftBg, palette.accentSoftBorder, palette.rippleDark, dp(999), dp(1)));
        manageChip.setOnClickListener(v -> showCategoryManagerDialog());

        TextView manageTxt = new TextView(this);
        manageTxt.setText("⚙ Danh mục");
        manageTxt.setTextSize(12);
        manageTxt.setTypeface(Typeface.DEFAULT_BOLD);
        manageTxt.setTextColor(palette.accentOnSoft);
        manageChip.addView(manageTxt);
        chipRow.addView(manageChip);

        scroll.addView(chipRow);
        return scroll;
    }

    private LinearLayout buildCategoryDeviceCard() {
        LinearLayout card = whiteCard();

        LinearLayout headerRow = row();
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), dp(2), dp(4), dp(2));
        headerRow.setBackground(rippleRounded(
                Color.TRANSPARENT, Color.TRANSPARENT, palette.rippleDark, dp(12), 0));
        headerRow.setOnClickListener(v -> showCategoryManagerDialog());

        LinearLayout iconBox = column();
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedRect(palette.accentSoftBg, Color.TRANSPARENT, dp(10), 0));
        ImageView tagIv = new ImageView(this);
        tagIv.setImageDrawable(UiIcons.tag(palette.accentOnSoft, density()));
        iconBox.addView(tagIv, new LinearLayout.LayoutParams(dp(18), dp(18)));
        LinearLayout.LayoutParams iconBoxP = new LinearLayout.LayoutParams(dp(36), dp(36));
        iconBoxP.rightMargin = dp(10);
        headerRow.addView(iconBox, iconBoxP);

        LinearLayout titleCol = column();
        TextView cardTitle = new TextView(this);
        cardTitle.setText("Bảng danh mục lịch học");
        cardTitle.setTextSize(15);
        cardTitle.setTypeface(Typeface.DEFAULT_BOLD);
        cardTitle.setTextColor(palette.textPrimary);
        titleCol.addView(cardTitle);

        TextView subTxt = new TextView(this);
        subTxt.setText(cachedCategories.size() + " danh mục theo mục đích & màu sắc");
        subTxt.setTextSize(12);
        subTxt.setTextColor(palette.textMuted);
        LinearLayout.LayoutParams subP = new LinearLayout.LayoutParams(-1, -2);
        subP.topMargin = dp(2);
        titleCol.addView(subTxt, subP);

        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView openPill = createPill("Quản lý ▸",
                palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT);
        openPill.setTextSize(11);
        headerRow.addView(openPill);

        card.addView(headerRow);
        return card;
    }

    private LinearLayout createSelectableCategoryChip(String text, int color, boolean active, boolean showDot) {
        LinearLayout chip = row();
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(11), dp(7), dp(11), dp(7));
        if (active) {
            chip.setBackground(rippleRounded(color, Color.TRANSPARENT, palette.rippleLight, dp(999), 0));
        } else {
            chip.setBackground(rippleRounded(palette.surface, palette.borderSubtle, palette.rippleDark, dp(999), dp(1)));
        }

        if (showDot) {
            View dot = new View(this);
            dot.setBackground(roundedRect(active ? Color.WHITE : color, Color.TRANSPARENT, dp(4), 0));
            LinearLayout.LayoutParams dotP = new LinearLayout.LayoutParams(dp(8), dp(8));
            dotP.rightMargin = dp(6);
            chip.addView(dot, dotP);
        }

        TextView lbl = new TextView(this);
        lbl.setText(text);
        lbl.setTextSize(12);
        lbl.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        lbl.setTextColor(active ? Color.WHITE : palette.textPrimary);
        chip.addView(lbl);

        return chip;
    }

    private LinearLayout createCategoryBadgePill(Category cat, int catColor) {
        LinearLayout pill = row();
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(8), dp(3), dp(9), dp(3));
        int bg = softTint(catColor, palette.isDark ? 48 : 26);
        int stroke = softTint(catColor, palette.isDark ? 110 : 75);
        pill.setBackground(roundedRect(bg, stroke, dp(999), dp(1)));

        View dot = new View(this);
        dot.setBackground(roundedRect(catColor, Color.TRANSPARENT, dp(3), 0));
        LinearLayout.LayoutParams dpP = new LinearLayout.LayoutParams(dp(6), dp(6));
        dpP.rightMargin = dp(5);
        pill.addView(dot, dpP);

        TextView tv = new TextView(this);
        tv.setText(cat.name);
        tv.setTextSize(11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(palette.isDark ? palette.textPrimary : catColor);
        pill.addView(tv);
        return pill;
    }

    private void showCategoryManagerDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout listContainer = column();
        listContainer.setPadding(dp(18), dp(10), dp(18), dp(10));
        scroll.addView(listContainer);

        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Bảng danh mục lịch học")
                .setView(scroll)
                .setNegativeButton("Đóng", null)
                .setPositiveButton("+ Thêm danh mục", null)
                .create();

        Runnable[] populate = new Runnable[1];
        populate[0] = () -> {
            listContainer.removeAllViews();
            if (cachedCategories.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("Chưa có danh mục nào.");
                empty.setTextSize(13);
                empty.setTextColor(palette.textMuted);
                empty.setPadding(0, dp(12), 0, dp(12));
                listContainer.addView(empty);
                return;
            }
            for (Category cat : cachedCategories) {
                int catColor = parseColorSafe(cat.colorHex, palette.primaryBright);
                int count = countSchedulesInCategory(cat.id);

                LinearLayout rowCard = row();
                rowCard.setGravity(Gravity.CENTER_VERTICAL);
                rowCard.setPadding(dp(12), dp(10), dp(10), dp(10));
                rowCard.setBackground(roundedRect(
                        palette.surfaceSubtle, palette.borderSubtle, dp(12), dp(1)));

                View dot = new View(this);
                dot.setBackground(roundedRect(catColor, Color.TRANSPARENT, dp(7), 0));
                LinearLayout.LayoutParams dotP = new LinearLayout.LayoutParams(dp(14), dp(14));
                dotP.rightMargin = dp(10);
                rowCard.addView(dot, dotP);

                LinearLayout info = column();
                TextView nameTv = new TextView(this);
                nameTv.setText(cat.name);
                nameTv.setTextSize(14);
                nameTv.setTypeface(Typeface.DEFAULT_BOLD);
                nameTv.setTextColor(palette.textPrimary);
                info.addView(nameTv);

                TextView countTv = new TextView(this);
                countTv.setText(count + " lịch học");
                countTv.setTextSize(11);
                countTv.setTextColor(palette.textMuted);
                info.addView(countTv);
                rowCard.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

                Button editBtn = cardActionButton("Sửa",
                        palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT, palette.rippleDark);
                editBtn.setPadding(dp(10), 0, dp(10), 0);
                editBtn.setOnClickListener(v -> showCategoryEditorDialog(cat, populate[0]));
                LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-2, dp(32));
                ep.rightMargin = dp(6);
                rowCard.addView(editBtn, ep);

                Button delBtn = cardActionButton("Xóa",
                        palette.dangerBg, palette.dangerText, Color.TRANSPARENT, palette.rippleDanger);
                delBtn.setPadding(dp(10), 0, dp(10), 0);
                delBtn.setOnClickListener(v -> confirmDelete(
                        "Xóa danh mục \"" + cat.name + "\"?\nCác lịch học thuộc danh mục này vẫn được giữ nguyên (chỉ bỏ gắn danh mục).",
                        () -> {
                            scheduleDao.clearCategory(cat.id);
                            categoryDao.delete(cat);
                            List<Category> updated = categoryDao.getAllCategories();
                            List<Schedule> updatedSchedules = scheduleDao.getAllSchedules();
                            Map<Integer, Category> map = new HashMap<>();
                            for (Category c : updated) map.put(c.id, c);
                            runOnUiThread(() -> {
                                if (isDestroyed()) return;
                                cachedCategories = updated;
                                categoryMap = map;
                                cachedSchedules = updatedSchedules;
                                if (selectedCategoryFilterId != null && selectedCategoryFilterId.equals(cat.id)) {
                                    selectedCategoryFilterId = null;
                                }
                                renderCurrentTab();
                                if (dialog.isShowing()) populate[0].run();
                            });
                        }));
                rowCard.addView(delBtn, new LinearLayout.LayoutParams(-2, dp(32)));

                listContainer.addView(rowCard, marginBottom(dp(8)));
            }
        };
        populate[0].run();

        dialog.show();
        styleDialogButtons(dialog, palette.accentOnSoft);

        Button addBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (addBtn != null) {
            addBtn.setOnClickListener(v -> showCategoryEditorDialog(null, populate[0]));
        }
    }

    private void showCategoryEditorDialog(Category existing, Runnable onSaved) {
        LinearLayout form = form();
        EditText nameInput = field(form, "Tên danh mục", "Ví dụ: Thực hành / Lab",
                existing == null ? "" : existing.name);

        fieldLabel(form, "Màu sắc danh mục");
        final String[] selectedHex = new String[]{
                existing != null ? existing.colorHex : CATEGORY_COLORS[0]
        };

        LinearLayout swatchGrid = column();
        Runnable[] refreshSwatches = new Runnable[1];
        refreshSwatches[0] = () -> {
            swatchGrid.removeAllViews();
            for (int r = 0; r < 2; r++) {
                LinearLayout rowLayout = row();
                rowLayout.setGravity(Gravity.CENTER_VERTICAL);
                for (int c = 0; c < 4; c++) {
                    String hex = CATEGORY_COLORS[r * 4 + c];
                    boolean isSel = hex.equalsIgnoreCase(selectedHex[0]);
                    int color = parseColorSafe(hex, palette.primaryBright);

                    LinearLayout wrap = column();
                    wrap.setGravity(Gravity.CENTER);
                    wrap.setPadding(dp(4), dp(6), dp(4), dp(6));

                    LinearLayout circle = column();
                    circle.setGravity(Gravity.CENTER);
                    circle.setBackground(roundedRect(
                            color,
                            isSel ? palette.textPrimary : Color.TRANSPARENT,
                            dp(20),
                            isSel ? dp(2) : 0));
                    if (isSel) {
                        ImageView checkIv = new ImageView(this);
                        checkIv.setImageDrawable(UiIcons.check(Color.WHITE, density()));
                        circle.addView(checkIv, new LinearLayout.LayoutParams(dp(18), dp(18)));
                    }
                    circle.setOnClickListener(v -> {
                        selectedHex[0] = hex;
                        refreshSwatches[0].run();
                    });
                    wrap.addView(circle, new LinearLayout.LayoutParams(dp(38), dp(38)));
                    rowLayout.addView(wrap, new LinearLayout.LayoutParams(0, -2, 1f));
                }
                swatchGrid.addView(rowLayout, r == 0 ? marginBottom(dp(4)) : new LinearLayout.LayoutParams(-1, -2));
            }
        };
        refreshSwatches[0].run();
        form.addView(swatchGrid, marginBottom(dp(8)));

        AlertDialog dialog = editor(existing == null ? "Thêm danh mục" : "Sửa danh mục", form);
        Button saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        saveBtn.setOnClickListener(v -> {
            String catName = value(nameInput);
            if (catName.isEmpty()) {
                nameInput.setError("Nhập tên danh mục.");
                return;
            }
            saveBtn.setEnabled(false);
            AppDatabase.DATA_EXECUTOR.execute(() -> {
                if (existing == null) {
                    Category created = new Category(catName, selectedHex[0], cachedCategories.size());
                    categoryDao.insert(created);
                } else {
                    existing.name = catName;
                    existing.colorHex = selectedHex[0];
                    categoryDao.update(existing);
                }
                List<Category> updated = categoryDao.getAllCategories();
                Map<Integer, Category> map = new HashMap<>();
                for (Category c : updated) map.put(c.id, c);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    cachedCategories = updated;
                    categoryMap = map;
                    dialog.dismiss();
                    renderCurrentTab();
                    if (onSaved != null) onSaved.run();
                });
            });
        });
    }

    private int countSchedulesInCategory(int categoryId) {
        int count = 0;
        for (Schedule s : cachedSchedules) {
            if (s.categoryId != null && s.categoryId == categoryId) {
                count++;
            }
        }
        return count;
    }

    private static int parseColorSafe(String hex, int fallback) {
        if (hex == null || hex.isEmpty()) return fallback;
        try {
            return Color.parseColor(hex);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static int softTint(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    // ==================== IMAGE OCR SCANNING & EDITABLE PREVIEW ====================

    private void showOcrChooserDialog() {
        LinearLayout container = column();
        container.setPadding(dp(20), dp(12), dp(20), dp(8));

        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Quét ảnh nhập lịch học")
                .setView(container)
                .setNegativeButton("Đóng", null)
                .create();

        addCsvMenuOption(container, "Chụp ảnh thời khóa biểu",
                "Mở camera chụp trực tiếp lịch học trên giấy hoặc màn hình",
                () -> {
                    dialog.dismiss();
                    launchOcrCamera();
                });

        addCsvMenuOption(container, "Chọn ảnh từ thư viện",
                "Chọn ảnh chụp màn hình hoặc ảnh thời khóa biểu có sẵn trong máy",
                () -> {
                    dialog.dismiss();
                    launchOcrGallery();
                });

        dialog.show();
        styleDialogButtons(dialog, palette.accentOnSoft);
    }

    private void launchOcrCamera() {
        try {
            File dir = new File(getCacheDir(), "ocr_images");
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            File photo = new File(dir, "capture_" + System.currentTimeMillis() + ".jpg");
            pendingCameraUri = FileProvider.getUriForFile(
                    this, getPackageName() + ".fileprovider", photo);

            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCameraUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent, REQ_OCR_CAMERA);
        } catch (Exception e) {
            pendingCameraUri = null;
            toast("Không tìm thấy ứng dụng camera trên thiết bị này.");
        }
    }

    private void launchOcrGallery() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_OCR_GALLERY);
        } catch (Exception e) {
            toast("Không thể mở thư viện ảnh trên thiết bị này.");
        }
    }

    private void startOcrScan(Uri imageUri) {
        LinearLayout loadingView = row();
        loadingView.setGravity(Gravity.CENTER_VERTICAL);
        loadingView.setPadding(dp(22), dp(20), dp(22), dp(20));

        ProgressBar spinner = new ProgressBar(this);
        LinearLayout.LayoutParams spP = new LinearLayout.LayoutParams(dp(32), dp(32));
        spP.rightMargin = dp(14);
        loadingView.addView(spinner, spP);

        TextView msg = new TextView(this);
        msg.setText("Đang quét ảnh thời khóa biểu...");
        msg.setTextSize(14);
        msg.setTextColor(palette.textPrimary);
        loadingView.addView(msg, new LinearLayout.LayoutParams(0, -2, 1f));

        AlertDialog progressDialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setView(loadingView)
                .setCancelable(false)
                .create();
        progressDialog.show();

        ScheduleOcrHelper.scanImage(this, imageUri, new ScheduleOcrHelper.OcrCallback() {
            @Override
            public void onSuccess(ScheduleOcrHelper.OcrResult result) {
                if (isDestroyed()) return;
                if (progressDialog.isShowing()) progressDialog.dismiss();
                if (result == null || result.schedules.isEmpty()) {
                    showOcrEmptyDialog(result == null ? "" : result.rawText);
                } else {
                    showOcrPreviewDialog(result);
                }
            }

            @Override
            public void onError(String message) {
                if (isDestroyed()) return;
                if (progressDialog.isShowing()) progressDialog.dismiss();
                toast(message != null && !message.isEmpty() ? message : "Không thể quét ảnh này.");
            }
        });
    }

    private void showOcrEmptyDialog(String rawText) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(12), dp(20), dp(12));
        scroll.addView(body);

        TextView hint = new TextView(this);
        hint.setText("Không tìm thấy dòng lịch học rõ ràng (thứ + giờ/tiết). Bạn có thể chụp ảnh rõ nét hơn hoặc thử ảnh khác.");
        hint.setTextSize(13);
        hint.setTextColor(palette.textSecondary);
        body.addView(hint, marginBottom(dp(12)));

        TextView rawLabel = new TextView(this);
        rawLabel.setText("Văn bản quét được:");
        rawLabel.setTextSize(12);
        rawLabel.setTypeface(Typeface.DEFAULT_BOLD);
        rawLabel.setTextColor(palette.textMuted);
        body.addView(rawLabel, marginBottom(dp(6)));

        TextView rawBox = new TextView(this);
        String displayRaw = (rawText == null || rawText.trim().isEmpty())
                ? "Không tìm thấy văn bản trong ảnh." : rawText.trim();
        rawBox.setText(displayRaw);
        rawBox.setTextSize(12);
        rawBox.setTextColor(palette.textPrimary);
        rawBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        rawBox.setBackground(roundedRect(palette.surfaceSubtle, palette.borderSubtle, dp(10), dp(1)));
        body.addView(rawBox);

        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Không nhận diện được lịch học")
                .setView(scroll)
                .setNegativeButton("Đóng", null)
                .setPositiveButton("Thử ảnh khác", (d, w) -> showOcrChooserDialog())
                .show();
        styleDialogButtons(dialog, palette.accentOnSoft);
    }

    private void showOcrPreviewDialog(ScheduleOcrHelper.OcrResult result) {
        List<Schedule> editableList = new ArrayList<>(result.schedules);
        final boolean[] showRaw = new boolean[]{false};

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(18), dp(10), dp(18), dp(10));
        scroll.addView(body);

        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Kết quả quét ảnh")
                .setView(scroll)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu " + editableList.size() + " lịch học", null)
                .create();

        Runnable[] refreshPreview = new Runnable[1];
        refreshPreview[0] = () -> {
            body.removeAllViews();

            int count = editableList.size();
            boolean[] overlapFlags = new boolean[count];
            int overlapCount = 0;
            for (int i = 0; i < count; i++) {
                Schedule cand = editableList.get(i);
                boolean ov = false;
                for (Schedule ex : cachedSchedules) {
                    if (schedulesOverlap(cand, ex)) {
                        ov = true;
                        break;
                    }
                }
                if (!ov) {
                    for (int j = 0; j < count; j++) {
                        if (j != i && schedulesOverlap(cand, editableList.get(j))) {
                            ov = true;
                            break;
                        }
                    }
                }
                overlapFlags[i] = ov;
                if (ov) overlapCount++;
            }

            // Summary pills + Raw text toggle
            LinearLayout topRow = row();
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView foundPill = createPill("Tìm thấy " + count + " lịch học",
                    palette.statusActiveBg, palette.statusActiveText, palette.statusActiveStroke);
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, -2);
            fp.rightMargin = dp(6);
            topRow.addView(foundPill, fp);

            if (overlapCount > 0) {
                TextView ovPill = createPill("Trùng giờ: " + overlapCount,
                        palette.statusWarnBg, palette.statusWarnText, palette.statusWarnStroke);
                topRow.addView(ovPill);
            }
            body.addView(topRow, marginBottom(dp(8)));

            // Toggleable "Xem văn bản gốc" button
            if (result.rawText != null && !result.rawText.trim().isEmpty()) {
                Button rawToggle = cardActionButton(
                        showRaw[0] ? "Ẩn văn bản gốc ▴" : "Xem văn bản gốc ▾",
                        palette.surfaceSubtle, palette.textSecondary, palette.borderSubtle, palette.rippleDark);
                rawToggle.setPadding(dp(10), 0, dp(10), 0);
                rawToggle.setOnClickListener(v -> {
                    showRaw[0] = !showRaw[0];
                    refreshPreview[0].run();
                });
                LinearLayout.LayoutParams rtP = new LinearLayout.LayoutParams(-2, dp(30));
                rtP.bottomMargin = dp(8);
                body.addView(rawToggle, rtP);

                if (showRaw[0]) {
                    TextView rawBox = new TextView(this);
                    rawBox.setText(result.rawText.trim());
                    rawBox.setTextSize(11.5f);
                    rawBox.setTextColor(palette.textSecondary);
                    rawBox.setPadding(dp(10), dp(8), dp(10), dp(8));
                    rawBox.setBackground(roundedRect(
                            palette.surfaceSubtle, palette.borderSubtle, dp(10), dp(1)));
                    body.addView(rawBox, marginBottom(dp(10)));
                }
            }

            if (count == 0) {
                TextView empty = new TextView(this);
                empty.setText("Đã xóa hết các mục quét được. Nhấn Hủy để đóng.");
                empty.setTextSize(13);
                empty.setTextColor(palette.textMuted);
                empty.setPadding(0, dp(12), 0, dp(12));
                body.addView(empty);
            } else {
                for (int i = 0; i < count; i++) {
                    final int idx = i;
                    Schedule s = editableList.get(i);
                    LinearLayout itemCard = column();
                    itemCard.setPadding(dp(12), dp(10), dp(12), dp(10));
                    itemCard.setBackground(roundedRect(
                            palette.surfaceSubtle,
                            overlapFlags[i] ? palette.statusWarnStroke : palette.borderSubtle,
                            dp(12), dp(1)));

                    LinearLayout head = row();
                    head.setGravity(Gravity.CENTER_VERTICAL);
                    TextView subj = new TextView(this);
                    subj.setText(s.subjectName);
                    subj.setTextSize(14);
                    subj.setTypeface(Typeface.DEFAULT_BOLD);
                    subj.setTextColor(palette.textPrimary);
                    head.addView(subj, new LinearLayout.LayoutParams(0, -2, 1f));

                    if (overlapFlags[i]) {
                        TextView ov = createPill("Trùng giờ",
                                palette.statusWarnBg, palette.statusWarnText, palette.statusWarnStroke);
                        ov.setTextSize(10);
                        head.addView(ov);
                    }
                    itemCard.addView(head);

                    String dayName = s.dayOfWeek >= 1 && s.dayOfWeek <= 7 ? DAYS[s.dayOfWeek - 1] : "Thứ 2";
                    String roomClass = formatRoomAndClass(s.room, s.className);
                    String metaLine = dayName + " · " + s.startTime + " – " + s.endTime
                            + (roomClass.isEmpty() ? "" : "\n" + roomClass);
                    TextView meta = new TextView(this);
                    meta.setText(metaLine);
                    meta.setTextSize(12);
                    meta.setTextColor(palette.textSecondary);
                    LinearLayout.LayoutParams mP = new LinearLayout.LayoutParams(-1, -2);
                    mP.topMargin = dp(4);
                    mP.bottomMargin = dp(8);
                    itemCard.addView(meta, mP);

                    LinearLayout itemActions = row();
                    Button editBtn = cardActionButton("Sửa",
                            palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT, palette.rippleDark);
                    editBtn.setPadding(dp(12), 0, dp(12), 0);
                    editBtn.setOnClickListener(v -> showOcrItemEditDialog(editableList, idx, refreshPreview[0]));
                    LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-2, dp(30));
                    ep.rightMargin = dp(8);
                    itemActions.addView(editBtn, ep);

                    Button delBtn = cardActionButton("Xóa",
                            palette.dangerBg, palette.dangerText, Color.TRANSPARENT, palette.rippleDanger);
                    delBtn.setPadding(dp(12), 0, dp(12), 0);
                    delBtn.setOnClickListener(v -> {
                        editableList.remove(idx);
                        refreshPreview[0].run();
                    });
                    itemActions.addView(delBtn, new LinearLayout.LayoutParams(-2, dp(30)));
                    itemCard.addView(itemActions);

                    body.addView(itemCard, marginBottom(dp(8)));
                }
            }

            Button saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (saveBtn != null) {
                saveBtn.setText("Lưu " + count + " lịch học");
                saveBtn.setEnabled(count > 0);
            }
        };

        dialog.show();
        styleDialogButtons(dialog, palette.accentOnSoft);
        refreshPreview[0].run();

        Button saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (saveBtn != null) {
            saveBtn.setOnClickListener(v -> {
                if (editableList.isEmpty()) return;
                saveBtn.setEnabled(false);
                List<Schedule> toSave = new ArrayList<>(editableList);
                AppDatabase.DATA_EXECUTOR.execute(() -> {
                    for (Schedule s : toSave) {
                        s.id = (int) scheduleDao.insert(s);
                        ReminderScheduler.setReminder(getApplicationContext(), s);
                    }
                    runOnUiThread(() -> {
                        if (!isDestroyed()) {
                            dialog.dismiss();
                            toast("Đã lưu " + toSave.size() + " lịch học từ ảnh.");
                        }
                    });
                    loadSchedules();
                });
            });
        }
    }

    private void showOcrItemEditDialog(List<Schedule> list, int index, Runnable onUpdated) {
        Schedule target = list.get(index);
        LinearLayout form = form();
        EditText subject = field(form, "Tên môn học", "Ví dụ: Cơ sở dữ liệu", target.subjectName);

        fieldLabel(form, "Thứ trong tuần");
        LinearLayout spinnerWrap = column();
        spinnerWrap.setBackground(roundedRect(palette.surfaceSubtle, palette.borderInput, dp(12), dp(1)));
        spinnerWrap.setPadding(dp(8), dp(2), dp(8), dp(2));
        Spinner day = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, DAYS) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(palette.textPrimary);
                    ((TextView) v).setTextSize(15);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                v.setBackgroundColor(palette.surface);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(palette.textPrimary);
                    ((TextView) v).setPadding(dp(16), dp(12), dp(16), dp(12));
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        day.setAdapter(adapter);
        if (target.dayOfWeek >= 1 && target.dayOfWeek <= 7) {
            day.setSelection(target.dayOfWeek - 1);
        }
        spinnerWrap.addView(day, new LinearLayout.LayoutParams(-1, dp(42)));
        form.addView(spinnerWrap, marginBottom(dp(12)));

        TimeInputPair start = numericTimeField(form, "Giờ bắt đầu", target.startTime);
        TimeInputPair end = numericTimeField(form, "Giờ kết thúc", target.endTime);
        EditText room = field(form, "Phòng học", "Ví dụ: B201", target.room);
        EditText className = field(form, "Tên lớp", "Ví dụ: 23DTHA1", target.className);

        AlertDialog dialog = editor("Chỉnh sửa lịch quét được", form);
        Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setOnClickListener(v -> {
            if (value(subject).isEmpty()) {
                subject.setError("Nhập tên môn học.");
                return;
            }
            String startTime = parseTimePair(start, "Giờ bắt đầu");
            if (startTime == null) return;
            String endTime = parseTimePair(end, "Giờ kết thúc");
            if (endTime == null) return;
            if (endTime.compareTo(startTime) <= 0) {
                end.hourField.setError("Sau giờ bắt đầu");
                toast("Giờ kết thúc phải sau giờ bắt đầu.");
                return;
            }
            target.subjectName = value(subject);
            target.dayOfWeek = day.getSelectedItemPosition() + 1;
            target.startTime = startTime;
            target.endTime = endTime;
            target.room = value(room);
            target.className = value(className);
            dialog.dismiss();
            if (onUpdated != null) onUpdated.run();
        });
    }

    private LinearLayout buildCsvDeviceCard() {
        LinearLayout card = whiteCard();

        LinearLayout headerRow = row();
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), dp(2), dp(4), dp(2));
        headerRow.setBackground(rippleRounded(
                Color.TRANSPARENT, Color.TRANSPARENT, palette.rippleDark, dp(12), 0));
        headerRow.setOnClickListener(v -> showCsvMenuDialog());

        LinearLayout iconBox = column();
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(roundedRect(palette.accentSoftBg, Color.TRANSPARENT, dp(10), 0));
        ImageView csvIv = new ImageView(this);
        csvIv.setImageDrawable(UiIcons.csvFile(palette.accentOnSoft, density()));
        iconBox.addView(csvIv, new LinearLayout.LayoutParams(dp(18), dp(18)));
        LinearLayout.LayoutParams iconBoxP = new LinearLayout.LayoutParams(dp(36), dp(36));
        iconBoxP.rightMargin = dp(10);
        headerRow.addView(iconBox, iconBoxP);

        LinearLayout titleCol = column();
        TextView cardTitle = new TextView(this);
        cardTitle.setText("Nhập / Xuất lịch học (CSV)");
        cardTitle.setTextSize(15);
        cardTitle.setTypeface(Typeface.DEFAULT_BOLD);
        cardTitle.setTextColor(palette.textPrimary);
        titleCol.addView(cardTitle);

        TextView subTxt = new TextView(this);
        subTxt.setText("Nhập file CSV, xuất lịch hiện tại hoặc tạo file mẫu");
        subTxt.setTextSize(12);
        subTxt.setTextColor(palette.textMuted);
        LinearLayout.LayoutParams subP = new LinearLayout.LayoutParams(-1, -2);
        subP.topMargin = dp(2);
        titleCol.addView(subTxt, subP);

        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView openPill = createPill("Mở ▸",
                palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT);
        openPill.setTextSize(11);
        headerRow.addView(openPill);

        card.addView(headerRow);
        return card;
    }

    private void showCsvMenuDialog() {
        LinearLayout container = column();
        container.setPadding(dp(20), dp(12), dp(20), dp(12));

        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Nhập / Xuất lịch học (CSV)")
                .setView(container)
                .setNegativeButton("Đóng", null)
                .create();

        addCsvMenuOption(container, "Nhập lịch từ file CSV",
                "Chọn file .csv từ thiết bị để xem trước và nhập vào thời khóa biểu",
                () -> {
                    dialog.dismiss();
                    launchCsvImport();
                });

        addCsvMenuOption(container, "Xuất lịch hiện tại ra CSV",
                "Lưu toàn bộ lịch học hiện có ra file .csv (hỗ trợ tiếng Việt cho Excel)",
                () -> {
                    dialog.dismiss();
                    if (cachedSchedules.isEmpty()) {
                        toast("Chưa có lịch học để xuất.");
                    } else {
                        launchCsvExport();
                    }
                });

        addCsvMenuOption(container, "Tạo file CSV mẫu",
                "Tạo file sample_schedule.csv gồm 4 môn mẫu đúng định dạng chuẩn",
                () -> {
                    dialog.dismiss();
                    launchCsvSample();
                });

        dialog.show();
        styleDialogButtons(dialog, palette.accentOnSoft);
    }

    private void addCsvMenuOption(LinearLayout parent, String titleText, String descText, Runnable onClick) {
        LinearLayout item = column();
        item.setPadding(dp(14), dp(12), dp(14), dp(12));
        item.setBackground(rippleRounded(
                palette.surfaceSubtle, palette.borderSubtle, palette.rippleDark, dp(12), dp(1)));
        item.setOnClickListener(v -> onClick.run());

        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(palette.textPrimary);
        item.addView(t);

        TextView d = new TextView(this);
        d.setText(descText);
        d.setTextSize(12);
        d.setTextColor(palette.textMuted);
        LinearLayout.LayoutParams dP = new LinearLayout.LayoutParams(-1, -2);
        dP.topMargin = dp(3);
        item.addView(d, dP);

        parent.addView(item, marginBottom(dp(10)));
    }

    private void launchCsvImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "text/csv", "text/comma-separated-values", "text/plain", "application/csv", "*/*"
        });
        try {
            startActivityForResult(intent, REQ_CSV_IMPORT);
        } catch (Exception e) {
            toast("Không thể mở trình chọn file trên thiết bị này.");
        }
    }

    private void launchCsvExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, "smart_timetable_schedules.csv");
        try {
            startActivityForResult(intent, REQ_CSV_EXPORT);
        } catch (Exception e) {
            toast("Không thể mở trình lưu file trên thiết bị này.");
        }
    }

    private void launchCsvSample() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, "sample_schedule.csv");
        try {
            startActivityForResult(intent, REQ_CSV_SAMPLE);
        } catch (Exception e) {
            toast("Không thể mở trình lưu file trên thiết bị này.");
        }
    }

    private void handleCsvImportUri(Uri uri) {
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    runOnUiThread(() -> toast("Không đọc được nội dung file CSV."));
                    return;
                }
                ScheduleCsvHelper.ParseResult result = ScheduleCsvHelper.parseCsv(in);
                List<Schedule> existing = scheduleDao.getAllSchedules();
                int count = result.valid.size();
                boolean[] overlapFlags = new boolean[count];
                for (int i = 0; i < count; i++) {
                    Schedule candidate = result.valid.get(i);
                    boolean overlaps = false;
                    for (Schedule ex : existing) {
                        if (schedulesOverlap(candidate, ex)) {
                            overlaps = true;
                            break;
                        }
                    }
                    if (!overlaps) {
                        for (int j = 0; j < i; j++) {
                            if (schedulesOverlap(candidate, result.valid.get(j))) {
                                overlaps = true;
                                break;
                            }
                        }
                    }
                    overlapFlags[i] = overlaps;
                }
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    showCsvImportPreviewDialog(result, overlapFlags);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Lỗi đọc file CSV: " + e.getMessage()));
            }
        });
    }

    private void showCsvImportPreviewDialog(ScheduleCsvHelper.ParseResult result, boolean[] overlapFlags) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(12), dp(20), dp(12));
        scroll.addView(body);

        int validCount = result.valid.size();
        int errorCount = result.errors.size();
        int overlapCount = 0;
        for (boolean flag : overlapFlags) {
            if (flag) overlapCount++;
        }

        // Summary pills
        LinearLayout summaryRow = row();
        TextView validPill = createPill("Hợp lệ: " + validCount + " môn",
                palette.statusActiveBg, palette.statusActiveText, palette.statusActiveStroke);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
        vp.rightMargin = dp(6);
        summaryRow.addView(validPill, vp);

        if (errorCount > 0) {
            TextView errPill = createPill("Lỗi: " + errorCount,
                    palette.dangerBg, palette.dangerText, Color.TRANSPARENT);
            LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-2, -2);
            ep.rightMargin = dp(6);
            summaryRow.addView(errPill, ep);
        }
        if (overlapCount > 0) {
            TextView ovPill = createPill("Trùng giờ: " + overlapCount,
                    palette.statusWarnBg, palette.statusWarnText, palette.statusWarnStroke);
            summaryRow.addView(ovPill);
        }
        body.addView(summaryRow, marginBottom(dp(12)));

        // Error list (if any)
        if (errorCount > 0) {
            LinearLayout errBox = column();
            errBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            errBox.setBackground(roundedRect(palette.dangerBg, Color.TRANSPARENT, dp(10), 0));

            TextView errHeader = new TextView(this);
            errHeader.setText("Các dòng bị bỏ qua:");
            errHeader.setTextSize(12);
            errHeader.setTypeface(Typeface.DEFAULT_BOLD);
            errHeader.setTextColor(palette.dangerText);
            errBox.addView(errHeader, marginBottom(dp(4)));

            int limit = Math.min(errorCount, 8);
            for (int i = 0; i < limit; i++) {
                TextView lineTv = new TextView(this);
                lineTv.setText("• " + result.errors.get(i));
                lineTv.setTextSize(12);
                lineTv.setTextColor(palette.dangerText);
                errBox.addView(lineTv);
            }
            if (errorCount > limit) {
                TextView moreTv = new TextView(this);
                moreTv.setText("… và " + (errorCount - limit) + " dòng lỗi khác.");
                moreTv.setTextSize(12);
                moreTv.setTextColor(palette.dangerText);
                errBox.addView(moreTv);
            }
            body.addView(errBox, marginBottom(dp(12)));
        }

        // Valid schedule preview items
        if (validCount == 0) {
            TextView empty = new TextView(this);
            empty.setText("Không tìm thấy lịch học hợp lệ nào trong file CSV.");
            empty.setTextSize(13);
            empty.setTextColor(palette.textMuted);
            body.addView(empty);
        } else {
            for (int i = 0; i < validCount; i++) {
                Schedule s = result.valid.get(i);
                LinearLayout rowCard = column();
                rowCard.setPadding(dp(12), dp(10), dp(12), dp(10));
                rowCard.setBackground(roundedRect(
                        palette.surfaceSubtle, palette.borderSubtle, dp(12), dp(1)));

                LinearLayout top = row();
                top.setGravity(Gravity.CENTER_VERTICAL);

                TextView subj = new TextView(this);
                subj.setText(s.subjectName);
                subj.setTextSize(14);
                subj.setTypeface(Typeface.DEFAULT_BOLD);
                subj.setTextColor(palette.textPrimary);
                top.addView(subj, new LinearLayout.LayoutParams(0, -2, 1f));

                if (overlapFlags[i]) {
                    TextView ov = createPill("Trùng giờ",
                            palette.statusWarnBg, palette.statusWarnText, palette.statusWarnStroke);
                    ov.setTextSize(10);
                    top.addView(ov);
                }
                rowCard.addView(top);

                String dayName = s.dayOfWeek >= 1 && s.dayOfWeek <= 7 ? DAYS[s.dayOfWeek - 1] : "Thứ ?";
                TextView meta = new TextView(this);
                meta.setText(dayName + " · " + s.startTime + " – " + s.endTime
                        + " · Phòng: " + display(s.room) + " · Lớp: " + display(s.className));
                meta.setTextSize(12);
                meta.setTextColor(palette.textSecondary);
                LinearLayout.LayoutParams mP = new LinearLayout.LayoutParams(-1, -2);
                mP.topMargin = dp(4);
                rowCard.addView(meta, mP);

                body.addView(rowCard, marginBottom(dp(8)));
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Xem trước nhập CSV")
                .setView(scroll)
                .setNegativeButton("Hủy", null);
        if (validCount > 0) {
            builder.setPositiveButton("Nhập " + validCount + " môn", null);
        }
        AlertDialog dialog = builder.show();
        styleDialogButtons(dialog, palette.accentOnSoft);

        if (validCount > 0) {
            Button importBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            importBtn.setOnClickListener(v -> {
                importBtn.setEnabled(false);
                AppDatabase.DATA_EXECUTOR.execute(() -> {
                    for (Schedule s : result.valid) {
                        s.id = (int) scheduleDao.insert(s);
                        ReminderScheduler.setReminder(getApplicationContext(), s);
                    }
                    runOnUiThread(() -> {
                        if (!isDestroyed()) {
                            dialog.dismiss();
                            toast("Đã nhập " + validCount + " lịch học từ CSV.");
                        }
                    });
                    loadSchedules();
                });
            });
        }
    }

    private void handleCsvExportUri(Uri uri, boolean isSample) {
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    runOnUiThread(() -> toast("Không thể ghi vào file đã chọn."));
                    return;
                }
                if (isSample) {
                    ScheduleCsvHelper.writeSampleCsv(out);
                    runOnUiThread(() -> toast("Đã tạo file CSV mẫu (sample_schedule.csv)."));
                } else {
                    List<Schedule> schedules = scheduleDao.getAllSchedules();
                    ScheduleCsvHelper.writeSchedulesCsv(schedules, categoryMap, out);
                    runOnUiThread(() -> toast("Đã xuất " + schedules.size() + " lịch học ra file CSV."));
                }
            } catch (Exception e) {
                runOnUiThread(() -> toast("Lỗi xuất file CSV: " + e.getMessage()));
            }
        });
    }

    private static final class ConflictPair {
        final Schedule first;
        final Schedule second;

        ConflictPair(Schedule first, Schedule second) {
            this.first = first;
            this.second = second;
        }
    }

    private static boolean schedulesOverlap(Schedule a, Schedule b) {
        return a.dayOfWeek == b.dayOfWeek
                && validTime(a.startTime) && validTime(a.endTime)
                && validTime(b.startTime) && validTime(b.endTime)
                && a.startTime.compareTo(b.endTime) < 0
                && b.startTime.compareTo(a.endTime) < 0;
    }

    private static List<ConflictPair> computeConflictPairs(List<Schedule> schedules) {
        List<ConflictPair> pairs = new ArrayList<>();
        int n = schedules.size();
        for (int i = 0; i < n; i++) {
            Schedule a = schedules.get(i);
            for (int j = i + 1; j < n; j++) {
                Schedule b = schedules.get(j);
                if (schedulesOverlap(a, b)) {
                    pairs.add(new ConflictPair(a, b));
                }
            }
        }
        return pairs;
    }

    private List<Schedule> getConflictingSchedules(Schedule target) {
        List<Schedule> result = new ArrayList<>();
        for (Schedule other : cachedSchedules) {
            if (other.id != target.id && schedulesOverlap(target, other)) {
                result.add(other);
            }
        }
        return result;
    }

    private void showConflictPairsDialog(List<ConflictPair> pairs) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(18), dp(10), dp(18), dp(10));
        scroll.addView(body);

        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Cặp lịch bị trùng (" + pairs.size() + ")")
                .setView(scroll)
                .setNegativeButton("Đóng", null)
                .create();

        for (ConflictPair pair : pairs) {
            int dow = pair.first.dayOfWeek;
            String dayLabel = dow >= 1 && dow <= 7 ? DAYS[dow - 1] : "Ngày chưa xác định";

            LinearLayout card = column();
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackground(rippleRounded(
                    palette.statusWarnBg, palette.statusWarnStroke, palette.rippleDark, dp(12), dp(1)));
            card.setOnClickListener(v -> {
                dialog.dismiss();
                jumpSelectedDateToDayOfWeek(dow);
                if (activeTab != TAB_OVERVIEW) {
                    activeTab = TAB_OVERVIEW;
                    updateNavSelection();
                }
                renderCurrentTab();
                if (contentScroll != null && overviewSchedulesCard != null) {
                    contentScroll.post(() -> {
                        if (overviewSchedulesCard != null) {
                            contentScroll.smoothScrollTo(0, overviewSchedulesCard.getTop());
                        }
                    });
                }
            });

            LinearLayout top = row();
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView dayTv = new TextView(this);
            dayTv.setText(dayLabel);
            dayTv.setTextSize(12);
            dayTv.setTypeface(Typeface.DEFAULT_BOLD);
            dayTv.setTextColor(palette.statusWarnTitle);
            top.addView(dayTv, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView jumpTv = new TextView(this);
            jumpTv.setText("Xem →");
            jumpTv.setTextSize(12);
            jumpTv.setTypeface(Typeface.DEFAULT_BOLD);
            jumpTv.setTextColor(palette.statusWarnText);
            top.addView(jumpTv);
            card.addView(top, marginBottom(dp(5)));

            TextView line1 = new TextView(this);
            line1.setText("• " + pair.first.subjectName + " (" + pair.first.startTime + " – " + pair.first.endTime + ")");
            line1.setTextSize(13);
            line1.setTypeface(Typeface.DEFAULT_BOLD);
            line1.setTextColor(palette.textPrimary);
            card.addView(line1);

            TextView line2 = new TextView(this);
            line2.setText("• " + pair.second.subjectName + " (" + pair.second.startTime + " – " + pair.second.endTime + ")");
            line2.setTextSize(13);
            line2.setTypeface(Typeface.DEFAULT_BOLD);
            line2.setTextColor(palette.textPrimary);
            LinearLayout.LayoutParams l2P = new LinearLayout.LayoutParams(-1, -2);
            l2P.topMargin = dp(2);
            card.addView(line2, l2P);

            body.addView(card, marginBottom(dp(8)));
        }

        dialog.show();
        styleDialogButtons(dialog, palette.accentOnSoft);
    }

    private void jumpSelectedDateToDayOfWeek(int targetDayOfWeek) {
        if (targetDayOfWeek < 1 || targetDayOfWeek > 7) return;
        Calendar weekStart = getWeekStart(selectedDate);
        int offset = dayOfWeekToMonIndex(targetDayOfWeek);
        if (offset >= 0) {
            weekStart.add(Calendar.DAY_OF_YEAR, offset);
            selectedDate.setTimeInMillis(weekStart.getTimeInMillis());
            normalizeToMidnight(selectedDate);
        }
    }

    private static String formatRoomAndClass(String room, String className) {
        String r = room == null ? "" : room.trim();
        String c = className == null ? "" : className.trim();
        if (!r.isEmpty() && !c.isEmpty()) {
            return "Phòng " + r + " · Lớp " + c;
        }
        if (!r.isEmpty()) {
            return "Phòng " + r;
        }
        if (!c.isEmpty()) {
            return "Lớp " + c;
        }
        return "";
    }

    private void addPermissionRow(LinearLayout parent, String titleText, String descText,
                                  boolean granted, Runnable onGrant) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = column();
        TextView t = new TextView(this);
        t.setText(titleText);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(palette.textPrimary);
        left.addView(t);

        TextView d = new TextView(this);
        d.setText(descText);
        d.setTextSize(12);
        d.setTextColor(palette.textMuted);
        left.addView(d);
        r.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        if (granted) {
            TextView pill = createPill("Đã cấp",
                    palette.statusActiveBg, palette.statusActiveText, palette.statusActiveStroke);
            r.addView(pill);
        } else {
            Button btn = styledButton("Cấp quyền", palette.statusWarnAccent, Color.WHITE,
                    Color.TRANSPARENT, palette.rippleLight, 10, true);
            btn.setTextSize(12);
            btn.setPadding(dp(12), 0, dp(12), 0);
            btn.setOnClickListener(v -> onGrant.run());
            r.addView(btn, new LinearLayout.LayoutParams(-2, dp(34)));
        }
        parent.addView(r);
    }

    // ==================== SCHEDULE & REMINDER ITEM CARDS ====================

    private void addScheduleItemView(LinearLayout parent, Schedule schedule, boolean nested) {
        List<Schedule> conflicts = getConflictingSchedules(schedule);
        boolean hasConflict = !conflicts.isEmpty();
        Category cat = schedule.categoryId == null ? null : categoryMap.get(schedule.categoryId);
        int stripeColor = hasConflict
                ? palette.statusWarnAccent
                : (cat != null ? parseColorSafe(cat.colorHex, palette.primaryBright) : palette.primaryBright);

        LinearLayout card = column();
        card.setPadding(dp(13), dp(11), dp(13), dp(9));
        int cardBorder = hasConflict ? palette.statusWarnStroke : palette.borderSubtle;
        if (nested) {
            card.setBackground(roundedRect(palette.surfaceSubtle, cardBorder, dp(14), dp(1)));
        } else {
            card.setBackground(roundedRect(palette.surface, cardBorder, dp(15), dp(1)));
            card.setElevation(dp(1));
        }
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(9);
        parent.addView(card, cardParams);

        LinearLayout contentRow = row();
        View accent = new View(this);
        accent.setBackground(roundedRect(stripeColor, Color.TRANSPARENT, dp(4), 0));
        LinearLayout.LayoutParams accentParams = new LinearLayout.LayoutParams(dp(4), -1);
        accentParams.rightMargin = dp(11);
        contentRow.addView(accent, accentParams);

        LinearLayout body = column();

        // Top row: Subject name (wraps cleanly) + Time range pill
        LinearLayout headerRow = row();
        headerRow.setGravity(Gravity.TOP);

        TextView subject = new TextView(this);
        subject.setText(schedule.subjectName);
        subject.setTextSize(15.5f);
        subject.setTypeface(Typeface.DEFAULT_BOLD);
        subject.setTextColor(palette.textPrimary);
        subject.setSingleLine(false);
        subject.setMaxLines(3);
        subject.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subjectParams = new LinearLayout.LayoutParams(0, -2, 1f);
        subjectParams.rightMargin = dp(8);
        headerRow.addView(subject, subjectParams);

        TextView timePill = createPill(
                schedule.startTime + " – " + schedule.endTime,
                palette.accentSoftBg, palette.accentOnSoft, palette.accentSoftBorder);
        timePill.setTextSize(11.5f);
        timePill.setSingleLine(true);
        headerRow.addView(timePill);
        body.addView(headerRow);

        // Category pill (if assigned)
        if (cat != null) {
            int catColor = parseColorSafe(cat.colorHex, palette.primaryBright);
            LinearLayout catBadgeRow = row();
            LinearLayout.LayoutParams cbP = new LinearLayout.LayoutParams(-1, -2);
            cbP.topMargin = dp(5);
            catBadgeRow.addView(createCategoryBadgePill(cat, catColor));
            body.addView(catBadgeRow, cbP);
        }

        // Amber Conflict warning badge (shown on BOTH conflicting cards)
        if (hasConflict) {
            String firstConflictName = conflicts.get(0).subjectName;
            String conflictLabel = conflicts.size() == 1
                    ? "⚠ Trùng giờ · " + firstConflictName
                    : "⚠ Trùng giờ · " + firstConflictName + " (+" + (conflicts.size() - 1) + ")";
            TextView conflictBadge = new TextView(this);
            conflictBadge.setText(conflictLabel);
            conflictBadge.setTextSize(11.5f);
            conflictBadge.setTypeface(Typeface.DEFAULT_BOLD);
            conflictBadge.setTextColor(palette.statusWarnText);
            conflictBadge.setSingleLine(false);
            conflictBadge.setMaxLines(2);
            conflictBadge.setEllipsize(TextUtils.TruncateAt.END);
            conflictBadge.setPadding(dp(9), dp(4), dp(9), dp(4));
            conflictBadge.setBackground(roundedRect(
                    palette.statusWarnBg, palette.statusWarnStroke, dp(8), dp(1)));
            LinearLayout.LayoutParams cfP = new LinearLayout.LayoutParams(-2, -2);
            cfP.topMargin = dp(5);
            body.addView(conflictBadge, cfP);
        }

        // Merged 1-line Room & Class metadata (omitted if both empty)
        String metaText = formatRoomAndClass(schedule.room, schedule.className);
        if (!metaText.isEmpty()) {
            TextView metaTv = new TextView(this);
            metaTv.setText(metaText);
            metaTv.setTextSize(12.5f);
            metaTv.setTextColor(palette.textSecondary);
            metaTv.setSingleLine(false);
            metaTv.setMaxLines(2);
            metaTv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams metaP = new LinearLayout.LayoutParams(-1, -2);
            metaP.topMargin = dp(5);
            body.addView(metaTv, metaP);
        }

        contentRow.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(contentRow);

        // Compact hairline divider
        View divider = new View(this);
        divider.setBackgroundColor(palette.dividerLight);
        LinearLayout.LayoutParams divP = new LinearLayout.LayoutParams(-1, dp(1));
        divP.topMargin = dp(8);
        divP.bottomMargin = dp(6);
        card.addView(divider, divP);

        // Compact bottom bar: Nhắc hẹn on left, ⋮ overflow menu (Sửa / Xóa) on right
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER_VERTICAL);

        Button remindBtn = cardActionButton("Nhắc hẹn",
                palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT, palette.rippleDark);
        remindBtn.setPadding(dp(12), 0, dp(12), 0);
        remindBtn.setOnClickListener(v -> showReminderDialog(null, schedule, false, null));
        actions.addView(remindBtn, new LinearLayout.LayoutParams(-2, dp(32)));

        actions.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));

        Button moreBtn = styledButton("⋮",
                nested ? palette.surface : palette.surfaceSubtle,
                palette.textSecondary, palette.borderSubtle, palette.rippleDark, 10, true);
        moreBtn.setTextSize(16);
        moreBtn.setPadding(0, 0, 0, 0);
        moreBtn.setContentDescription("Tùy chọn");
        moreBtn.setOnClickListener(v -> showScheduleOverflowMenu(v, schedule));
        actions.addView(moreBtn, new LinearLayout.LayoutParams(dp(34), dp(32)));

        card.addView(actions);
    }

    private void showScheduleOverflowMenu(View anchor, Schedule schedule) {
        Context wrapper = new ContextThemeWrapper(this, dialogThemeRes());
        PopupMenu popup = new PopupMenu(wrapper, anchor);
        popup.getMenu().add(Menu.NONE, 1, 0, "Sửa");
        SpannableString deleteTitle = new SpannableString("Xóa");
        deleteTitle.setSpan(new ForegroundColorSpan(palette.dangerText), 0, deleteTitle.length(), 0);
        popup.getMenu().add(Menu.NONE, 2, 1, deleteTitle);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                showScheduleDialog(schedule, 0);
                return true;
            } else if (item.getItemId() == 2) {
                confirmDelete("Xóa lịch học môn " + schedule.subjectName + "?", () -> {
                    scheduleDao.delete(schedule);
                    ReminderScheduler.cancelReminder(getApplicationContext(), schedule.id);
                    loadSchedules();
                });
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void addReminderItemView(LinearLayout parent, Reminder reminder, boolean nested) {
        LinearLayout card = column();
        card.setPadding(dp(14), dp(12), dp(14), dp(10));
        if (nested) {
            card.setBackground(roundedRect(palette.surfaceSubtle, palette.borderSubtle, dp(14), dp(1)));
        } else {
            card.setBackground(roundedRect(palette.surface, palette.borderSubtle, dp(16), dp(1)));
            card.setElevation(dp(1));
        }
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(10);
        parent.addView(card, cardParams);

        boolean expired = reminder.remindTimeMillis <= System.currentTimeMillis();
        String state;
        int pillBg;
        int pillText;
        int pillStroke;
        int stripeColor;

        if (reminder.notified) {
            state = "Đã nhắc";
            pillBg = palette.statusMutedBg;
            pillText = palette.statusMutedText;
            pillStroke = palette.statusMutedStroke;
            stripeColor = palette.statusMutedText;
        } else if (!reminder.enabled) {
            state = "Đã tắt";
            pillBg = palette.statusMutedBg;
            pillText = palette.statusMutedText;
            pillStroke = palette.statusMutedStroke;
            stripeColor = palette.statusMutedText;
        } else if (expired) {
            state = "Đã qua giờ nhắc";
            pillBg = palette.statusWarnBg;
            pillText = palette.statusWarnText;
            pillStroke = palette.statusWarnStroke;
            stripeColor = palette.statusWarnAccent;
        } else {
            state = "Đang bật";
            pillBg = palette.statusActiveBg;
            pillText = palette.statusActiveText;
            pillStroke = palette.statusActiveStroke;
            stripeColor = palette.statusActiveText;
        }

        LinearLayout contentRow = row();
        View accent = new View(this);
        accent.setBackground(roundedRect(stripeColor, Color.TRANSPARENT, dp(4), 0));
        LinearLayout.LayoutParams accentParams = new LinearLayout.LayoutParams(dp(4), -1);
        accentParams.rightMargin = dp(12);
        contentRow.addView(accent, accentParams);

        LinearLayout body = column();

        LinearLayout headerRow = row();
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(reminder.title);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.textPrimary);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1f);
        titleParams.rightMargin = dp(8);
        headerRow.addView(title, titleParams);

        headerRow.addView(createPill(state, pillBg, pillText, pillStroke));
        body.addView(headerRow);

        LinearLayout timeRow = row();
        LinearLayout.LayoutParams timeRowParams = new LinearLayout.LayoutParams(-1, -2);
        timeRowParams.topMargin = dp(6);
        TextView timeChip = createMetaChip(format("HH:mm", reminder.remindTimeMillis));
        timeChip.setTypeface(Typeface.DEFAULT_BOLD);
        timeChip.setTextColor(palette.textPrimary);
        timeRow.addView(timeChip);
        body.addView(timeRow, timeRowParams);

        if (reminder.description != null && !reminder.description.isEmpty()) {
            TextView note = new TextView(this);
            note.setText(reminder.description);
            note.setTextSize(13);
            note.setTextColor(palette.textSecondary);
            note.setPadding(dp(10), dp(7), dp(10), dp(7));
            note.setBackground(roundedRect(palette.surface, palette.borderSubtle, dp(10), dp(1)));
            LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
            noteParams.topMargin = dp(8);
            body.addView(note, noteParams);
        }

        contentRow.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(contentRow);

        addDivider(card);

        LinearLayout actions = row();
        if (!reminder.notified) {
            boolean isOn = reminder.enabled;
            Button toggleBtn = cardActionButton(
                    isOn ? "Tắt" : "Bật",
                    isOn ? palette.statusMutedBg : palette.statusActiveBg,
                    isOn ? palette.textSecondary : palette.statusActiveText,
                    Color.TRANSPARENT,
                    palette.rippleDark
            );
            toggleBtn.setOnClickListener(v -> toggleReminder(reminder));
            LinearLayout.LayoutParams pToggle = new LinearLayout.LayoutParams(0, dp(34), 1f);
            pToggle.rightMargin = dp(6);
            actions.addView(toggleBtn, pToggle);
        }

        Button editBtn = cardActionButton("Sửa",
                palette.accentSoftBg, palette.accentOnSoft, Color.TRANSPARENT, palette.rippleDark);
        editBtn.setOnClickListener(v -> showReminderDialog(reminder, null, false, null));
        LinearLayout.LayoutParams pEdit = new LinearLayout.LayoutParams(0, dp(34), 1f);
        pEdit.rightMargin = dp(6);
        actions.addView(editBtn, pEdit);

        Button deleteBtn = cardActionButton("Xóa",
                palette.dangerBg, palette.dangerText, Color.TRANSPARENT, palette.rippleDanger);
        deleteBtn.setOnClickListener(v -> confirmDelete("Xóa nhắc hẹn này?", () -> {
            reminderDao.delete(reminder);
            OneTimeReminderScheduler.cancel(getApplicationContext(), reminder.id);
            loadReminders();
        }));
        actions.addView(deleteBtn, new LinearLayout.LayoutParams(0, dp(34), 1f));
        card.addView(actions);
    }

    private LinearLayout buildExactAlarmBanner() {
        LinearLayout banner = row();
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(14), dp(12), dp(14), dp(12));
        banner.setBackground(roundedRect(palette.statusWarnBg, palette.statusWarnStroke, dp(14), dp(1)));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(UiIcons.warning(palette.statusWarnAccent, density()));
        LinearLayout.LayoutParams iconP = new LinearLayout.LayoutParams(dp(22), dp(22));
        iconP.rightMargin = dp(10);
        banner.addView(icon, iconP);

        LinearLayout textCol = column();
        TextView title = new TextView(this);
        title.setText("Cần quyền báo thức chính xác");
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(palette.statusWarnTitle);
        textCol.addView(title);

        TextView desc = new TextView(this);
        desc.setText("Cấp quyền để nhận nhắc hẹn đúng giờ.");
        desc.setTextSize(11);
        desc.setTextColor(palette.statusWarnText);
        textCol.addView(desc);
        banner.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        Button grantBtn = styledButton("Cấp quyền", palette.statusWarnAccent, Color.WHITE,
                Color.TRANSPARENT, palette.rippleLight, 10, true);
        grantBtn.setTextSize(12);
        grantBtn.setPadding(dp(10), 0, dp(10), 0);
        grantBtn.setOnClickListener(v -> openExactAlarmSettings());
        LinearLayout.LayoutParams btnP = new LinearLayout.LayoutParams(-2, dp(34));
        btnP.leftMargin = dp(8);
        banner.addView(grantBtn, btnP);

        return banner;
    }

    // ==================== DATA LOADING & LOGIC (100% PRESERVED) ====================

    private void loadSchedules() {
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            List<Schedule> schedules = scheduleDao.getAllSchedules();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                cachedSchedules = schedules;
                renderCurrentTab();
            });
        });
    }

    private void loadReminders() {
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            List<Reminder> reminders = reminderDao.getAllReminders();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                cachedReminders = reminders;
                renderCurrentTab();
            });
        });
    }

    private void loadCategories() {
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            List<Category> cats = categoryDao.getAllCategories();
            Map<Integer, Category> map = new HashMap<>();
            for (Category c : cats) {
                map.put(c.id, c);
            }
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                cachedCategories = cats;
                categoryMap = map;
                if (selectedCategoryFilterId != null && !map.containsKey(selectedCategoryFilterId)) {
                    selectedCategoryFilterId = null;
                }
                renderCurrentTab();
            });
        });
    }

    private void showScheduleDialog(Schedule existing, int defaultDayOfWeek) {
        showScheduleDialog(existing, defaultDayOfWeek, existing == null ? null : existing.categoryId);
    }

    private void showScheduleDialog(Schedule existing, int defaultDayOfWeek, Integer defaultCategoryId) {
        LinearLayout form = form();
        EditText subject = field(form, "Tên môn học", "Ví dụ: Lập trình di động",
                existing == null ? "" : existing.subjectName);

        // Danh mục / Mục đích horizontal chip selector
        final Integer[] chosenCategoryId = new Integer[]{
                existing != null ? existing.categoryId : defaultCategoryId
        };
        if (!cachedCategories.isEmpty()) {
            fieldLabel(form, "Danh mục / Mục đích");
            HorizontalScrollView catScroll = new HorizontalScrollView(this);
            catScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout chipRow = row();
            catScroll.addView(chipRow);
            Runnable[] refreshChips = new Runnable[1];
            refreshChips[0] = () -> {
                chipRow.removeAllViews();
                boolean noneSelected = chosenCategoryId[0] == null;
                LinearLayout noneChip = createSelectableCategoryChip(
                        "Không chọn", palette.textMuted, noneSelected, false);
                noneChip.setOnClickListener(v -> {
                    chosenCategoryId[0] = null;
                    refreshChips[0].run();
                });
                LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
                np.rightMargin = dp(6);
                chipRow.addView(noneChip, np);

                for (Category c : cachedCategories) {
                    boolean active = chosenCategoryId[0] != null && chosenCategoryId[0].equals(c.id);
                    int catColor = parseColorSafe(c.colorHex, palette.primaryBright);
                    LinearLayout chip = createSelectableCategoryChip(c.name, catColor, active, true);
                    chip.setOnClickListener(v -> {
                        chosenCategoryId[0] = c.id;
                        refreshChips[0].run();
                    });
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
                    cp.rightMargin = dp(6);
                    chipRow.addView(chip, cp);
                }
            };
            refreshChips[0].run();
            form.addView(catScroll, marginBottom(dp(12)));
        }

        fieldLabel(form, "Thứ trong tuần");
        LinearLayout spinnerWrap = column();
        spinnerWrap.setBackground(roundedRect(palette.surfaceSubtle, palette.borderInput, dp(12), dp(1)));
        spinnerWrap.setPadding(dp(8), dp(2), dp(8), dp(2));
        Spinner day = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, DAYS) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(palette.textPrimary);
                    ((TextView) v).setTextSize(15);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                v.setBackgroundColor(palette.surface);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(palette.textPrimary);
                    ((TextView) v).setPadding(dp(16), dp(12), dp(16), dp(12));
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        day.setAdapter(adapter);
        if (existing != null && existing.dayOfWeek >= 1 && existing.dayOfWeek <= 7) {
            day.setSelection(existing.dayOfWeek - 1);
        } else if (defaultDayOfWeek >= 1 && defaultDayOfWeek <= 7) {
            day.setSelection(defaultDayOfWeek - 1);
        }
        spinnerWrap.addView(day, new LinearLayout.LayoutParams(-1, dp(42)));
        form.addView(spinnerWrap, marginBottom(dp(12)));

        TimeInputPair start = numericTimeField(form, "Giờ bắt đầu",
                existing == null ? "" : existing.startTime);
        TimeInputPair end = numericTimeField(form, "Giờ kết thúc",
                existing == null ? "" : existing.endTime);
        EditText room = field(form, "Phòng học", "Ví dụ: A204",
                existing == null ? "" : existing.room);
        EditText className = field(form, "Tên lớp", "Ví dụ: KTPM-01",
                existing == null ? "" : existing.className);

        AlertDialog dialog = editor(existing == null ? "Thêm lịch học" : "Sửa lịch học", form);
        Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setOnClickListener(v -> {
            if (value(subject).isEmpty()) {
                subject.setError("Nhập tên môn học.");
                return;
            }
            String startTime = parseTimePair(start, "Giờ bắt đầu");
            if (startTime == null) {
                return;
            }
            String endTime = parseTimePair(end, "Giờ kết thúc");
            if (endTime == null) {
                return;
            }
            if (endTime.compareTo(startTime) <= 0) {
                end.hourField.setError("Sau giờ bắt đầu");
                toast("Giờ kết thúc phải sau giờ bắt đầu.");
                return;
            }
            Schedule schedule = new Schedule(value(subject), day.getSelectedItemPosition() + 1,
                    startTime, endTime, value(room), value(className));
            schedule.categoryId = chosenCategoryId[0];
            if (existing != null) schedule.id = existing.id;
            save.setEnabled(false);
            AppDatabase.DATA_EXECUTOR.execute(() -> checkSchedule(schedule, dialog, save));
        });
    }

    private void checkSchedule(Schedule schedule, AlertDialog dialog, Button save) {
        StringBuilder conflicts = new StringBuilder();
        for (Schedule item : scheduleDao.getByDay(schedule.dayOfWeek)) {
            if (item.id != schedule.id && validTime(item.startTime) && validTime(item.endTime)
                    && schedule.startTime.compareTo(item.endTime) < 0
                    && schedule.endTime.compareTo(item.startTime) > 0) {
                conflicts.append("\n• ").append(item.subjectName).append(" (")
                        .append(item.startTime).append(" – ").append(item.endTime).append(")");
            }
        }
        if (conflicts.length() == 0) {
            saveSchedule(schedule, dialog);
            return;
        }
        runOnUiThread(() -> {
            if (isDestroyed() || !dialog.isShowing()) return;
            AlertDialog conflictDialog = new AlertDialog.Builder(this, dialogThemeRes())
                    .setTitle("Trùng giờ học")
                    .setMessage("Lịch bị trùng với các môn sau" + conflicts)
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Vẫn lưu", (d, w) -> {
                        dialog.dismiss();
                        AppDatabase.DATA_EXECUTOR.execute(() -> saveSchedule(schedule, dialog));
                    })
                    .setOnDismissListener(d -> save.setEnabled(true))
                    .show();
            styleDialogButtons(conflictDialog, palette.accentOnSoft);
        });
    }

    private void saveSchedule(Schedule schedule, AlertDialog dialog) {
        if (schedule.id == 0) {
            schedule.id = (int) scheduleDao.insert(schedule);
        } else {
            scheduleDao.update(schedule);
            ReminderScheduler.cancelReminder(getApplicationContext(), schedule.id);
        }
        ReminderScheduler.setReminder(getApplicationContext(), schedule);
        runOnUiThread(dialog::dismiss);
        loadSchedules();
    }

    private void toggleReminder(Reminder reminder) {
        AppDatabase.DATA_EXECUTOR.execute(() -> {
            boolean enable = !reminder.enabled;
            if (enable && reminder.remindTimeMillis <= System.currentTimeMillis()) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    toast("Hãy chọn giờ tương lai để bật nhắc hẹn.");
                    showReminderDialog(reminder, null, true, null);
                });
                return;
            }
            if (reminderDao.setEnabled(reminder.id, enable, reminder.remindTimeMillis) == 0) return;
            OneTimeReminderScheduler.cancel(getApplicationContext(), reminder.id);
            reminder.enabled = enable;
            if (enable) scheduleReminder(reminder);
            loadReminders();
        });
    }

    private void showReminderDialog(Reminder existing, Schedule source, boolean enableOnSave,
                                    Calendar defaultDate) {
        Calendar selected = Calendar.getInstance();
        if (existing != null && existing.remindTimeMillis > selected.getTimeInMillis()) {
            selected.setTimeInMillis(existing.remindTimeMillis);
        } else if (source == null) {
            if (defaultDate != null && !isSameDay(defaultDate, selected)) {
                selected.set(defaultDate.get(Calendar.YEAR), defaultDate.get(Calendar.MONTH),
                        defaultDate.get(Calendar.DAY_OF_MONTH), 8, 0, 0);
            } else {
                selected.add(Calendar.HOUR_OF_DAY, 1);
            }
        }
        selected.set(Calendar.SECOND, 0);
        selected.set(Calendar.MILLISECOND, 0);
        if (source != null && validTime(source.startTime)) {
            selected.set(Calendar.HOUR_OF_DAY, Integer.parseInt(source.startTime.substring(0, 2)));
            selected.set(Calendar.MINUTE, Integer.parseInt(source.startTime.substring(3)));
            int daysUntil = (source.dayOfWeek - selected.get(Calendar.DAY_OF_WEEK) + 7) % 7;
            selected.add(Calendar.DAY_OF_YEAR, daysUntil);
            if (selected.getTimeInMillis() <= System.currentTimeMillis()) selected.add(Calendar.DAY_OF_YEAR, 7);
        }

        LinearLayout form = form();
        String title = existing != null ? existing.title : source != null ? source.subjectName : "";
        String note = existing != null ? existing.description : source != null
                ? "Phòng học: " + display(source.room) + " · Lớp: " + display(source.className) : "";

        EditText name = field(form, "Nội dung nhắc hẹn", "Ví dụ: Nộp bài tập lớn", title);
        EditText description = field(form, "Ghi chú (không bắt buộc)", "Thêm ghi chú chi tiết...", note);

        fieldLabel(form, "Ngày nhắc");
        Button date = styledButton(
                format("dd/MM/yyyy", selected.getTimeInMillis()),
                palette.accentSoftBg, palette.accentOnSoft, palette.accentSoftBorder, palette.rippleDark, 12, true);
        date.setTextSize(14);
        date.setOnClickListener(v -> new DatePickerDialog(this, dialogThemeRes(), (picker, year, month, day) -> {
            selected.set(year, month, day);
            date.setText(format("dd/MM/yyyy", selected.getTimeInMillis()));
        }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show());
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(-1, dp(44));
        dateParams.bottomMargin = dp(12);
        form.addView(date, dateParams);

        TimeInputPair reminderTimeInput = numericTimeField(
                form, "Giờ nhắc", format("HH:mm", selected.getTimeInMillis()));

        AlertDialog dialog = editor(existing == null ? "Thêm nhắc hẹn một lần" : "Sửa nhắc hẹn", form);
        Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setOnClickListener(v -> {
            if (value(name).isEmpty()) {
                name.setError("Nhập nội dung nhắc hẹn.");
                return;
            }
            String parsedTime = parseTimePair(reminderTimeInput, "Giờ nhắc");
            if (parsedTime == null) {
                return;
            }
            selected.set(Calendar.HOUR_OF_DAY, Integer.parseInt(parsedTime.substring(0, 2)));
            selected.set(Calendar.MINUTE, Integer.parseInt(parsedTime.substring(3)));
            selected.set(Calendar.SECOND, 0);
            selected.set(Calendar.MILLISECOND, 0);
            long reminderTime = selected.getTimeInMillis();
            if (reminderTime <= System.currentTimeMillis()) {
                toast("Thời gian nhắc hẹn phải ở tương lai.");
                return;
            }
            Reminder reminder = new Reminder();
            reminder.title = value(name);
            reminder.description = value(description);
            reminder.remindTimeMillis = reminderTime;
            reminder.eventTimeMillis = reminderTime;
            reminder.enabled = existing == null || existing.enabled || enableOnSave;
            reminder.scheduleId = source == null ? null : source.id;
            if (existing != null) {
                reminder.id = existing.id;
                reminder.scheduleId = existing.scheduleId;
                if (existing.eventTimeMillis != existing.remindTimeMillis) {
                    reminder.eventTimeMillis = existing.eventTimeMillis;
                }
            }
            save.setEnabled(false);
            AppDatabase.DATA_EXECUTOR.execute(() -> {
                if (reminder.id == 0) {
                    reminder.id = (int) reminderDao.insert(reminder);
                } else {
                    reminderDao.update(reminder);
                    OneTimeReminderScheduler.cancel(getApplicationContext(), reminder.id);
                }
                if (reminder.enabled) scheduleReminder(reminder);
                runOnUiThread(dialog::dismiss);
                loadReminders();
            });
        });
    }

    private void scheduleReminder(Reminder reminder) {
        if (!OneTimeReminderScheduler.schedule(getApplicationContext(), reminder)) {
            runOnUiThread(() -> toast("Đã lưu. Hãy cấp quyền báo thức chính xác để được nhắc đúng giờ."));
        }
    }

    private void confirmDelete(String message, Runnable delete) {
        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle("Xác nhận xóa")
                .setMessage(message)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (d, which) -> AppDatabase.DATA_EXECUTOR.execute(delete))
                .show();
        styleDialogButtons(dialog, palette.dangerText);
    }

    private AlertDialog editor(String title, LinearLayout form) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this, dialogThemeRes())
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", null)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        styleDialogButtons(dialog, palette.accentOnSoft);
        return dialog;
    }

    private int dialogThemeRes() {
        return palette.isDark ? R.style.AppDialogThemeDark : R.style.AppDialogTheme;
    }

    private void styleDialogButtons(AlertDialog dialog, int positiveColor) {
        Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (pos != null) {
            pos.setTextColor(positiveColor);
            pos.setTypeface(Typeface.DEFAULT_BOLD);
            pos.setAllCaps(false);
        }
        Button neg = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (neg != null) {
            neg.setTextColor(palette.textMuted);
            neg.setAllCaps(false);
        }
    }

    // ==================== COMPUTATION & DATE HELPERS ====================

    private static int countUpcomingReminders(List<Reminder> reminders) {
        long now = System.currentTimeMillis();
        int count = 0;
        for (Reminder r : reminders) {
            if (!r.notified && r.enabled && r.remindTimeMillis > now) {
                count++;
            }
        }
        return count;
    }

    private static int countConflictPairs(List<Schedule> schedules) {
        int count = 0;
        int n = schedules.size();
        for (int i = 0; i < n; i++) {
            Schedule a = schedules.get(i);
            if (!validTime(a.startTime) || !validTime(a.endTime)) continue;
            for (int j = i + 1; j < n; j++) {
                Schedule b = schedules.get(j);
                if (a.dayOfWeek == b.dayOfWeek && validTime(b.startTime) && validTime(b.endTime)
                        && a.startTime.compareTo(b.endTime) < 0
                        && a.endTime.compareTo(b.startTime) > 0) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean hasScheduleOnDayOfWeek(int dayOfWeek) {
        for (Schedule s : cachedSchedules) {
            if (s.dayOfWeek == dayOfWeek) return true;
        }
        return false;
    }

    private boolean hasReminderOnDate(Calendar target) {
        Calendar c = Calendar.getInstance();
        for (Reminder r : cachedReminders) {
            c.setTimeInMillis(r.remindTimeMillis);
            if (isSameDay(c, target)) return true;
        }
        return false;
    }

    private static Calendar getWeekStart(Calendar date) {
        Calendar start = (Calendar) date.clone();
        normalizeToMidnight(start);
        int dow = start.get(Calendar.DAY_OF_WEEK);
        int diffToMonday = (dow == Calendar.SUNDAY) ? -6 : (Calendar.MONDAY - dow);
        start.add(Calendar.DAY_OF_YEAR, diffToMonday);
        return start;
    }

    private static void normalizeToMidnight(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    private static boolean isSameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private boolean needsExactAlarmPermission() {
        if (Build.VERSION.SDK_INT < 31) return false;
        AlarmManager alarms = getSystemService(AlarmManager.class);
        return alarms != null && !alarms.canScheduleExactAlarms();
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            Intent settings = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName()));
            startActivity(settings);
        }
    }

    // ==================== UI COMPONENT HELPERS ====================

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        return layout;
    }

    private LinearLayout form() {
        LinearLayout form = column();
        form.setPadding(dp(20), dp(12), dp(20), dp(8));
        return form;
    }

    private LinearLayout whiteCard() {
        LinearLayout card = column();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(roundedRect(palette.surface, palette.borderSubtle, dp(16), dp(1)));
        card.setElevation(dp(1));
        return card;
    }

    private void addGroupHeader(LinearLayout parent, String text) {
        LinearLayout groupRow = row();
        groupRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView pill = new TextView(this);
        pill.setText(text);
        pill.setTextSize(13);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setTextColor(palette.accentOnSoft);
        pill.setPadding(dp(12), dp(5), dp(12), dp(5));
        pill.setBackground(roundedRect(palette.accentSoftBg, Color.TRANSPARENT, dp(999), 0));
        groupRow.addView(pill);

        View line = new View(this);
        line.setBackgroundColor(palette.borderSubtle);
        LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(0, dp(1), 1f);
        lineParams.leftMargin = dp(10);
        groupRow.addView(line, lineParams);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = dp(6);
        rowParams.bottomMargin = dp(8);
        parent.addView(groupRow, rowParams);
    }

    private void addDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(palette.dividerLight);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(1));
        params.topMargin = dp(10);
        params.bottomMargin = dp(8);
        parent.addView(divider, params);
    }

    private TextView createPill(String text, int bgColor, int textColor, int strokeColor) {
        TextView pill = new TextView(this);
        pill.setText(text);
        pill.setTextSize(12);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setTextColor(textColor);
        pill.setPadding(dp(10), dp(4), dp(10), dp(4));
        pill.setBackground(roundedRect(bgColor, strokeColor, dp(999), strokeColor == Color.TRANSPARENT ? 0 : dp(1)));
        return pill;
    }

    private TextView createMetaChip(String text) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextSize(12);
        chip.setTextColor(palette.textSecondary);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setMaxWidth(dp(145));
        chip.setPadding(dp(8), dp(4), dp(8), dp(4));
        chip.setBackground(roundedRect(palette.surface, palette.borderSubtle, dp(8), dp(1)));
        return chip;
    }

    private Button outlineControlButton(String text) {
        Button btn = styledButton(text, palette.surface, palette.textPrimary,
                palette.borderInput, palette.rippleDark, 10, true);
        btn.setTextSize(15);
        btn.setPadding(0, 0, 0, 0);
        return btn;
    }

    private Button styledButton(String text, int bgColor, int textColor, int strokeColor,
                                int rippleColor, int radiusDp, boolean bold) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(textColor);
        button.setTextSize(14);
        button.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setStateListAnimator(null);
        button.setBackground(rippleRounded(bgColor, strokeColor, rippleColor, dp(radiusDp),
                strokeColor == Color.TRANSPARENT ? 0 : dp(1)));
        return button;
    }

    private Button cardActionButton(String text, int bgColor, int textColor, int strokeColor, int rippleColor) {
        Button btn = styledButton(text, bgColor, textColor, strokeColor, rippleColor, 10, true);
        btn.setTextSize(12);
        return btn;
    }

    private void fieldLabel(LinearLayout form, String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(13);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(6);
        form.addView(label, params);
    }

    private EditText field(LinearLayout form, String labelText, String hint, String initial) {
        fieldLabel(form, labelText);
        EditText field = createStyledEditText(hint, initial);
        form.addView(field, marginBottom(dp(12)));
        return field;
    }

    private static final class TimeInputPair {
        final EditText hourField;
        final EditText minuteField;

        TimeInputPair(EditText hourField, EditText minuteField) {
            this.hourField = hourField;
            this.minuteField = minuteField;
        }
    }

    private TimeInputPair numericTimeField(LinearLayout form, String labelText, String initialHHmm) {
        fieldLabel(form, labelText);
        LinearLayout inputRow = row();
        inputRow.setGravity(Gravity.CENTER_VERTICAL);

        String initH = "";
        String initM = "";
        if (validTime(initialHHmm)) {
            initH = initialHHmm.substring(0, 2);
            initM = initialHHmm.substring(3);
        }

        EditText hourField = createNumericSegmentInput("HH", initH);
        EditText minuteField = createNumericSegmentInput("MM", initM);

        // Auto-advance focus from HH -> MM once 2 digits are entered
        hourField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (s != null && s.length() == 2 && hourField.hasFocus()) {
                    minuteField.requestFocus();
                    minuteField.selectAll();
                }
            }
        });

        inputRow.addView(hourField, new LinearLayout.LayoutParams(dp(72), dp(44)));

        TextView colon = new TextView(this);
        colon.setText(":");
        colon.setTextSize(18);
        colon.setTypeface(Typeface.DEFAULT_BOLD);
        colon.setTextColor(palette.textSecondary);
        colon.setGravity(Gravity.CENTER);
        colon.setPadding(dp(10), 0, dp(10), 0);
        inputRow.addView(colon, new LinearLayout.LayoutParams(-2, -2));

        inputRow.addView(minuteField, new LinearLayout.LayoutParams(dp(72), dp(44)));

        TextView hint24 = new TextView(this);
        hint24.setText("24h (00–23 : 00–59)");
        hint24.setTextSize(11.5f);
        hint24.setTextColor(palette.textMuted);
        LinearLayout.LayoutParams hP = new LinearLayout.LayoutParams(0, -2, 1f);
        hP.leftMargin = dp(10);
        inputRow.addView(hint24, hP);

        form.addView(inputRow, marginBottom(dp(12)));
        return new TimeInputPair(hourField, minuteField);
    }

    private EditText createNumericSegmentInput(String hint, String initial) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setHintTextColor(palette.inputHint);
        field.setTextColor(palette.textPrimary);
        field.setTextSize(16);
        field.setTypeface(Typeface.DEFAULT_BOLD);
        field.setGravity(Gravity.CENTER);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        field.setText(initial);
        field.setPadding(dp(8), dp(8), dp(8), dp(8));
        field.setBackground(roundedRect(palette.surfaceSubtle, palette.borderInput, dp(12), dp(1)));
        return field;
    }

    private String parseTimePair(TimeInputPair pair, String fieldName) {
        String hStr = value(pair.hourField);
        String mStr = value(pair.minuteField);
        if (hStr.isEmpty() || mStr.isEmpty()) {
            if (hStr.isEmpty()) pair.hourField.setError("Nhập giờ");
            if (mStr.isEmpty()) pair.minuteField.setError("Nhập phút");
            toast("Vui lòng nhập đầy đủ giờ và phút cho " + fieldName + ".");
            return null;
        }
        try {
            int hour = Integer.parseInt(hStr);
            int minute = Integer.parseInt(mStr);
            if (hour < 0 || hour > 23) {
                pair.hourField.setError("00–23");
                toast(fieldName + ": giờ phải từ 00 đến 23.");
                return null;
            }
            if (minute < 0 || minute > 59) {
                pair.minuteField.setError("00–59");
                toast(fieldName + ": phút phải từ 00 đến 59.");
                return null;
            }
            return String.format(Locale.US, "%02d:%02d", hour, minute);
        } catch (NumberFormatException e) {
            pair.hourField.setError("Số");
            toast(fieldName + " không hợp lệ.");
            return null;
        }
    }

    private EditText createStyledEditText(String hint, String initial) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setHintTextColor(palette.inputHint);
        field.setTextColor(palette.textPrimary);
        field.setTextSize(15);
        field.setSingleLine(true);
        field.setText(initial);
        field.setPadding(dp(14), dp(11), dp(14), dp(11));
        field.setBackground(roundedRect(palette.surfaceSubtle, palette.borderInput, dp(12), dp(1)));
        return field;
    }

    private Drawable roundedRect(int fillColor, int strokeColor, int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
            d.setStroke(strokePx, strokeColor);
        }
        return d;
    }

    private Drawable rippleRounded(int fillColor, int strokeColor, int rippleColor, int radiusPx, int strokePx) {
        Drawable content = roundedRect(fillColor, strokeColor, radiusPx, strokePx);
        Drawable mask = roundedRect(Color.WHITE, Color.TRANSPARENT, radiusPx, 0);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private LinearLayout.LayoutParams marginBottom(int bottomPx) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = bottomPx;
        return params;
    }

    private float density() {
        return getResources().getDisplayMetrics().density;
    }

    private int dp(int value) {
        return Math.round(value * density());
    }

    private static String value(EditText field) {
        return field.getText().toString().trim();
    }

    private static boolean validTime(String time) {
        return time != null && time.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]");
    }

    private static String format(String pattern, long time) {
        return new SimpleDateFormat(pattern, VIETNAMESE).format(new Date(time));
    }

    private static String capitalizeFirst(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.substring(0, 1).toUpperCase(VIETNAMESE) + text.substring(1);
    }

    private static String display(String value) {
        return value == null || value.isEmpty() ? "Chưa có" : value;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
        }
    }
}
