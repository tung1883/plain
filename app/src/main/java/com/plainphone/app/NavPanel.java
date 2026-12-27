package com.plainphone.app;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Nav home section: "Map", "Compass" and "Areas" as tabs under one HomeMode.NAV, same tab-strip
 * pattern as Chess's Board/Puzzles/Library. Radio (the third original nav-plugin piece) isn't
 * built yet.
 */
final class NavPanel {

    private final FrameLayout root;
    private final FrameLayout tabContainer;
    private final TextView[] tabButtons;
    private final MapPanel mapPanel;
    private final CompassPanel compassPanel;
    private final AreasPanel areasPanel;
    private int activeTab;
    private boolean sectionActive;

    NavPanel(Activity activity) {
        root = new FrameLayout(activity);
        root.setBackgroundColor(Skin.cur().bg);

        LinearLayout root2 = new LinearLayout(activity);
        root2.setOrientation(LinearLayout.VERTICAL);

        LinearLayout tabs = new LinearLayout(activity);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(UiKit.dp(activity, 18), UiKit.dp(activity, 14), UiKit.dp(activity, 18), 0);
        String[] labels = {"Map", "Compass", "Areas"};
        tabButtons = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView tab = new TextView(activity);
            tab.setText(labels[i]);
            tab.setTextSize(13);
            tab.setTypeface(Fonts.current(activity));
            tab.setIncludeFontPadding(false);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, UiKit.dp(activity, 12), 0, UiKit.dp(activity, 12));
            tab.setOnClickListener(v -> selectTab(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = UiKit.dp(activity, 8);
            tabs.addView(tab, lp);
            tabButtons[i] = tab;
        }
        root2.addView(tabs);

        tabContainer = new FrameLayout(activity);
        tabContainer.setPadding(UiKit.dp(activity, 18), UiKit.dp(activity, 14), UiKit.dp(activity, 18), 0);
        mapPanel = new MapPanel(activity);
        compassPanel = new CompassPanel(activity);
        areasPanel = new AreasPanel(activity, mapPanel::reloadAreas);
        tabContainer.addView(mapPanel.view(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tabContainer.addView(compassPanel.view(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tabContainer.addView(areasPanel.view(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root2.addView(tabContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(root2, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (Skin.cur().stage) stageChrome(activity, tabs);

        activeTab = 0;
        restyleTabs();
        compassPanel.view().setVisibility(View.GONE);
        areasPanel.view().setVisibility(View.GONE);
    }

    private LinearLayout rail;
    private TextView backToMap;
    private LinearLayout sheet;
    private FrameLayout sheetBody;
    private TextView[] sheetTabs;
    private boolean areasInSheet;

    /** A round white button over the map, with a drawn icon. */
    private FrameLayout mapButton(Activity a, String icon, String label, Runnable click) {
        FrameLayout b = StageViews.iconButton(a, icon, Tone.pale(0xFF1B2030), 18, label, click);
        b.setBackground(StageUi.glass(a, Tone.pale(0xF2FFFFFF), Tone.pale(0x24283250), 20));
        b.setElevation(UiKit.dp(a, 3));
        return b;
    }

    /** Stage: the map fills the window; layers, locate, compass and offline areas are round buttons over it. */
    private void stageChrome(Activity a, LinearLayout tabs) {
        tabs.setVisibility(View.GONE);
        tabContainer.setPadding(0, 0, 0, 0);
        rail = new LinearLayout(a);
        rail.setOrientation(LinearLayout.VERTICAL);
        java.util.List<View> buttons = new java.util.ArrayList<>();
        buttons.add(mapButton(a, StageIcon.LAYERS, "Layers", () -> openSheet(0)));
        View locate = mapPanel.locateView();
        if (locate != null && locate.getParent() instanceof ViewGroup) {
            ((ViewGroup) locate.getParent()).removeView(locate);
            locate.setBackground(StageUi.glass(a, Tone.pale(0xF2FFFFFF), Tone.pale(0x24283250), 20));
            locate.setElevation(UiKit.dp(a, 3));
            buttons.add(locate);
        }
        buttons.add(mapButton(a, StageIcon.COMPASS, "Compass", () -> selectTab(1)));
        buttons.add(mapButton(a, StageIcon.DOWNLOAD, "Offline areas", () -> openSheet(1)));
        for (View b : buttons) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(UiKit.dp(a, 40), UiKit.dp(a, 40));
            p.topMargin = UiKit.dp(a, 8);
            rail.addView(b, p);
        }
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP);
        rp.topMargin = UiKit.dp(a, 58);
        rp.rightMargin = UiKit.dp(a, 10);
        root.addView(rail, rp);

        backToMap = StageViews.text(a, "←  Map", 13, Tone.pale(0xFF1B2030), 700);
        backToMap.setPadding(UiKit.dp(a, 14), UiKit.dp(a, 9), UiKit.dp(a, 14), UiKit.dp(a, 9));
        backToMap.setBackground(StageUi.glass(a, Tone.pale(0xF2FFFFFF), Tone.pale(0x24283250), 18));
        backToMap.setOnClickListener(v -> selectTab(0));
        backToMap.setVisibility(View.GONE);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.TOP);
        bp.topMargin = UiKit.dp(a, 10);
        bp.leftMargin = UiKit.dp(a, 10);
        root.addView(backToMap, bp);

        // The bottom sheet: Layers | Offline areas.
        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(StageUi.glass(a, Tone.pale(0xFFF8F9FD), Tone.pale(0x24283250), 20));
        sheet.setElevation(UiKit.dp(a, 8));
        sheet.setVisibility(View.GONE);
        sheet.setClickable(true);
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(UiKit.dp(a, 10), UiKit.dp(a, 10), UiKit.dp(a, 6), UiKit.dp(a, 4));
        sheetTabs = new TextView[2];
        String[] names = {"Layers", "Offline areas"};
        for (int i = 0; i < 2; i++) {
            final int at = i;
            sheetTabs[i] = StageViews.text(a, names[i], 13, Tone.pale(0xFF1B2030), 700);
            sheetTabs[i].setGravity(Gravity.CENTER);
            sheetTabs[i].setPadding(UiKit.dp(a, 14), UiKit.dp(a, 8), UiKit.dp(a, 14), UiKit.dp(a, 8));
            sheetTabs[i].setOnClickListener(v -> openSheet(at));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.rightMargin = UiKit.dp(a, 6);
            head.addView(sheetTabs[i], tp);
        }
        View grow = new View(a);
        head.addView(grow, new LinearLayout.LayoutParams(0, 1, 1f));
        head.addView(StageViews.iconButton(a, StageIcon.CLOSE, Tone.pale(0xFF1B2030), 15, "Close", this::closeSheet),
                new LinearLayout.LayoutParams(UiKit.dp(a, 38), UiKit.dp(a, 38)));
        sheet.addView(head);
        sheetBody = new FrameLayout(a);
        sheet.addView(sheetBody, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                UiKit.dp(a, 330), Gravity.BOTTOM);
        sp.setMargins(UiKit.dp(a, 8), 0, UiKit.dp(a, 8), UiKit.dp(a, 8));
        root.addView(sheet, sp);
    }

    private void openSheet(int tab) {
        Activity a = (Activity) root.getContext();
        sheet.setVisibility(View.VISIBLE);
        for (int i = 0; i < 2; i++) {
            boolean on = i == tab;
            sheetTabs[i].setTextColor(on ? 0xFFFFFFFF : Tone.pale(0xFF1B2030));
            sheetTabs[i].setBackground(on ? StageUi.glass(a, StageUi.VIOLET, StageUi.VIOLET, 15) : null);
        }
        sheetBody.removeAllViews();
        if (areasInSheet) putAreasBack();
        if (tab == 0) {
            LinearLayout list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(UiKit.dp(a, 14), UiKit.dp(a, 6), UiKit.dp(a, 14), UiKit.dp(a, 6));
            boolean dark = mapPanel.isDark();
            View plain = layerRow(a, "Map", "Offline vector map, drawn on this phone", !dark);
            plain.setOnClickListener(v -> { mapPanel.setDark(false); openSheet(0); });
            View night = layerRow(a, "Dark", "The same map in dark colours", dark);
            night.setOnClickListener(v -> { mapPanel.setDark(true); openSheet(0); });
            list.addView(plain);
            list.addView(night);
            list.addView(layerRow(a, "Satellite", "Needs a connection, so it is not in the offline map", false));
            sheetBody.addView(list);
        } else {
            View v = areasPanel.view();
            if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
            v.setVisibility(View.VISIBLE);
            sheetBody.addView(v, new FrameLayout.LayoutParams(-1, -1));
            areasInSheet = true;
            areasPanel.refresh();
        }
    }

    private View layerRow(Activity a, String name, String detail, boolean on) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiKit.dp(a, 10), 0, UiKit.dp(a, 10));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(StageViews.text(a, name, 15, on ? Tone.pale(0xFF1B2030) : Tone.pale(0xFF8A94A6), 700));
        words.addView(StageViews.text(a, detail, 11.5f, Tone.pale(0xFF6A7488), 500));
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (on) row.addView(StageViews.icon(a, StageIcon.CHECK, StageUi.VIOLET, 2.4f, 20), new LinearLayout.LayoutParams(UiKit.dp(a, 20), UiKit.dp(a, 20)));
        return row;
    }

    private void putAreasBack() {
        View v = areasPanel.view();
        if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
        tabContainer.addView(v, new FrameLayout.LayoutParams(-1, -1));
        v.setVisibility(View.GONE);
        areasInSheet = false;
    }

    private void closeSheet() {
        if (areasInSheet) putAreasBack();
        sheetBody.removeAllViews();
        sheet.setVisibility(View.GONE);
    }

    /** Stage: the offline areas sheet, or the compass page. */
    void openOffline() { if (sheet != null) openSheet(1); }

    void openCompass() { selectTab(1); }

    View view() { return root; }

    /** Switch to the map and show one place on it. */
    void showPlace(Place place) {
        selectTab(0);
        mapPanel.focusPlace(place.lat, place.lon);
    }

    MapPanel mapPanel() { return mapPanel; }

    private void selectTab(int index) {
        if (index == activeTab) return;
        activeTab = index;
        mapPanel.view().setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        compassPanel.view().setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        areasPanel.view().setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (index == 2) areasPanel.refresh();
        if (rail != null) {
            rail.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
            backToMap.setVisibility(index == 0 ? View.GONE : View.VISIBLE);
        }
        compassPanel.setActive(sectionActive && index == 1);
        restyleTabs();
    }

    private void restyleTabs() {
        for (int i = 0; i < tabButtons.length; i++) {
            boolean on = i == activeTab;
            tabButtons[i].setBackground(on
                    ? UiKit.rounded(tabButtons[i].getContext(), Tone.pale(Color.WHITE), 0, 0f, UiKit.R_SM)
                    : UiKit.rounded(tabButtons[i].getContext(), Tone.pale(Color.BLACK), Tone.pale(0xFF2C2C2C), 2f, UiKit.R_SM));
            tabButtons[i].setTextColor(on ? Tone.pale(Color.BLACK) : Tone.pale(Color.WHITE));
        }
    }

    /** Whether the whole Nav section (either tab) is the thing currently on screen — drives
     *  whether the compass tab, if selected, is allowed to sample its sensor. */
    void setActive(boolean active) {
        sectionActive = active;
        compassPanel.setActive(active && activeTab == 1);
    }

    void onStart() { mapPanel.onStart(); }
    void onResume() { mapPanel.onResume(); }
    void onPause() { mapPanel.onPause(); }
    void onStop() { mapPanel.onStop(); }
    void onLowMemory() { mapPanel.onLowMemory(); }
    void onDestroy() { mapPanel.onDestroy(); }

    void onPermissionResult(int requestCode, boolean granted) {
        if (requestCode == MapPanel.REQUEST_LOCATION) mapPanel.onPermissionResult(granted);
    }
}
