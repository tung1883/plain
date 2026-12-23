package com.plainphone.app;

import android.app.Activity;
import android.content.Context;
import android.view.View;

/** The map, compass and areas as a Stage window. */
final class StageMapContent implements PanelContent {

    private NavPanel nav;
    private boolean live;

    @Override
    public View onCreate(Context ctx) {
        nav = new NavPanel((Activity) ctx);
        return nav.view();
    }

    @Override public String title() { return "Map"; }

    @Override
    public View[] titleButtons(Context c) {
        if (!Skin.cur().stage) return null;
        android.widget.FrameLayout gear = StageViews.iconButton(c, StageIcon.GEAR, 0xFF9FB0CF, 15, "Map settings", () -> {});
        gear.setOnClickListener(v -> StageMenu.show(gear, new String[]{"Offline areas", "Compass"}, i -> {
            if (nav == null) return;
            if (i == 0) nav.openOffline(); else nav.openCompass();
        }));
        return new View[]{gear};
    }

    @Override public String kind() { return "map"; }

    @Override
    public void onShow() {
        if (live || nav == null) return;
        live = true;
        nav.onStart();
        nav.onResume();
        nav.setActive(true);
    }

    @Override
    public void onHide() {
        if (!live || nav == null) return;
        live = false;
        nav.setActive(false);
        nav.onPause();
        nav.onStop();
    }

    @Override public void onLeave() { onHide(); }

    @Override
    public void onClose() {
        onHide();
        if (nav != null) nav.onDestroy();
        nav = null;
    }

    void showPlace(Place place) {
        if (nav != null) nav.showPlace(place);
    }

    void onPermissionResult(int request, boolean granted) {
        if (nav != null) nav.onPermissionResult(request, granted);
    }

    void onLowMemory() {
        if (nav != null) nav.onLowMemory();
    }
}
