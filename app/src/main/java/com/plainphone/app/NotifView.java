package com.plainphone.app;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Notification access: quiet apps and the digest, the history, bookkeeping patterns and flow
 * triggers. Off until the user turns Plain on in the system's notification-access list.
 * One view for the Minimal screen and the Stage window.
 */
final class NotifView extends FrameLayout {

    private final Activity host;
    private final LinearLayout body;
    private final LockGate gate;
    private NotifRules rules;
    private String query = "";
    private int shown = 40;

    NotifView(Activity host) {
        super(host);
        this.host = host;
        body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(body, new ViewGroup.LayoutParams(-1, -2));
        addView(scroll, new LayoutParams(-1, -1));
        gate = new LockGate(host, "Tap to unlock notifications", () -> host.startActivity(Lock.NOTIFS.pinGate(host)));
        gate.setVisibility(GONE);
        addView(gate, new LayoutParams(-1, -1));
        render();
    }

    void onShown() {
        boolean locked = Lock.NOTIFS.gateActive(host);
        gate.setVisibility(locked ? VISIBLE : GONE);
        if (locked) return;
        if (Lock.NOTIFS.isLocked(host)) Lock.NOTIFS.keepUnlocked(host);
        render();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) onShown();
    }

    private void save() { NotifRules.save(host, rules); }

    private void render() {
        rules = NotifRules.load(host);
        body.removeAllViews();
        boolean on = NotifListener.enabled(host);

        body.addView(FeatureUi.caption(host, "Access"));
        body.addView(FeatureUi.row(host, on ? "Plain can see notifications" : "Plain cannot see notifications",
                on ? "Tap to change it in Android's settings"
                        : "Turn it on to hold apps for a digest, keep a history and offer bookkeeping. Nothing leaves the phone.",
                on ? "On" : "Off", v -> host.startActivity(NotifListener.accessSettings())));

        body.addView(FeatureUi.caption(host, "Quiet apps"));
        body.addView(FeatureUi.text(host, "A quiet app's notifications are hidden and posted together in the digest. "
                + "Calls, alarms and ongoing notifications are never held.", 12.5f, Skin.cur().dim), pad());
        for (String pkg : new ArrayList<>(rules.held.keySet())) {
            List<String> allow = rules.held.get(pkg);
            body.addView(FeatureUi.row(host, FeatureUi.appLabel(host, pkg),
                    allow.isEmpty() ? "Everything is held" : "Let through: " + String.join(", ", allow), null,
                    v -> quietMenu(pkg)));
        }
        body.addView(FeatureUi.buttonBar(host, FeatureUi.button(host, "Hold an app", false, () ->
                FeatureUi.pickApp(host, "Hold which app?", pkg -> {
                    if (!rules.held.containsKey(pkg)) rules.held.put(pkg, new ArrayList<>());
                    save();
                    NotifDigest.schedule(host);
                    render();
                }))));
        StringBuilder times = new StringBuilder();
        for (int m : rules.digestTimes) times.append(times.length() > 0 ? ", " : "").append(String.format("%02d:%02d", m / 60, m % 60));
        body.addView(FeatureUi.row(host, "Digest times", "When held notifications are posted", times.length() == 0 ? "none" : times.toString(),
                v -> digestMenu()));

        body.addView(FeatureUi.caption(host, "History"));
        body.addView(FeatureUi.row(host, "Keep a history", "Sealed on this phone, searchable here", rules.historyOn ? "On" : "Off", v -> {
            rules.historyOn = !rules.historyOn;
            save();
            if (rules.historyOn) NotifDigest.schedule(host);
            render();
        }));
        if (rules.historyOn) {
            body.addView(FeatureUi.row(host, "Keep for", null, rules.retentionDays + " days", v ->
                    VaultUi.menu(host, "Keep history for", new String[]{"7 days", "30 days", "90 days"}, new VaultUi.Choice[]{
                            () -> setRetention(7), () -> setRetention(30), () -> setRetention(90)})));
            body.addView(FeatureUi.row(host, "Apps left out", rules.noHistory.isEmpty() ? "None" : rules.noHistory.size() + " apps", null,
                    v -> leftOutMenu()));
            body.addView(FeatureUi.buttonBar(host, FeatureUi.button(host, "Clear history", false, () ->
                    VaultUi.confirm(host, "Clear the history?", "Every kept notification is deleted from this phone.", "Clear", () -> {
                        NotifHistory.clear(host);
                        render();
                    }, "Cancel", null))));
            EditText search = FeatureUi.input(host, "Search history", null);
            search.setText(query);
            search.setOnEditorActionListener((v, a, e) -> { query = v.getText().toString(); shown = 40; render(); return true; });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.setMargins(FeatureUi.dp(host, 12), FeatureUi.dp(host, 4), FeatureUi.dp(host, 12), FeatureUi.dp(host, 4));
            body.addView(search, sp);
            List<NotifHistory.Entry> found = NotifHistory.search(NotifHistory.all(host), query);
            DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM HH:mm");
            for (int i = 0; i < Math.min(shown, found.size()); i++) {
                NotifHistory.Entry e = found.get(i);
                body.addView(FeatureUi.row(host, e.title.isEmpty() ? e.app : e.title,
                        e.app + "  ·  " + Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).format(f)
                                + (e.text.isEmpty() ? "" : "\n" + e.text), e.held ? "held" : null, null));
            }
            if (found.size() > shown) body.addView(FeatureUi.buttonBar(host,
                    FeatureUi.button(host, "Show more", false, () -> { shown += 40; render(); })));
            if (found.isEmpty()) body.addView(FeatureUi.text(host, "Nothing kept yet.", 14, Skin.cur().dim), pad());
        }

        body.addView(FeatureUi.caption(host, "Bookkeeping patterns"));
        body.addView(FeatureUi.text(host, "Teach Plain how a bank words its notifications. A match only adds a line to \"To confirm\" "
                + "in Money: nothing is recorded until you tap it.", 12.5f, Skin.cur().dim), pad());
        for (NotifRules.Pattern p : rules.patterns) {
            body.addView(FeatureUi.row(host, p.template, FeatureUi.appLabel(host, p.pkg) + "  ·  " + p.direction, null, v ->
                    VaultUi.confirm(host, "Remove this pattern?", p.template, "Remove", () -> {
                        rules.patterns.remove(p);
                        save();
                        render();
                    }, "Cancel", null)));
        }
        body.addView(FeatureUi.buttonBar(host, FeatureUi.button(host, "Add a pattern", false, this::addPattern)));

        body.addView(FeatureUi.caption(host, "Flow triggers"));
        body.addView(FeatureUi.text(host, "When a chosen app posts, Plain offers to run a flow. It only asks: the flow runs after you tap "
                + "the offer and confirm. Each trigger has a rate limit.", 12.5f, Skin.cur().dim), pad());
        for (NotifRules.Trigger t : rules.triggers) {
            AutoScript flow = AutoStore.find(host, t.flowId);
            body.addView(FeatureUi.row(host, (flow == null ? "(flow removed)" : flow.name),
                    FeatureUi.appLabel(host, t.pkg) + (t.sender.isEmpty() ? "" : "  ·  from " + t.sender) + "  ·  at most every " + t.minGapMinutes + " min",
                    null, v -> VaultUi.confirm(host, "Remove this trigger?", null, "Remove", () -> {
                        rules.triggers.remove(t);
                        save();
                        render();
                    }, "Cancel", null)));
        }
        body.addView(FeatureUi.buttonBar(host, FeatureUi.button(host, "Add a trigger", false, this::addTrigger)));
    }

    private LinearLayout.LayoutParams pad() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(FeatureUi.dp(host, 16), FeatureUi.dp(host, 2), FeatureUi.dp(host, 16), FeatureUi.dp(host, 6));
        return lp;
    }

    private void setRetention(int days) {
        rules.retentionDays = days;
        save();
        NotifHistory.prune(host, days);
        render();
    }

    private void quietMenu(String pkg) {
        VaultUi.menu(host, FeatureUi.appLabel(host, pkg), new String[]{"Let a sender through", "Stop holding"}, new VaultUi.Choice[]{
                () -> FeatureUi.form(host, "Let through", new String[]{"Part of the sender's name"}, null, "Add", v -> {
                    if (v[0].isEmpty()) return;
                    rules.held.get(pkg).add(v[0]);
                    save();
                    render();
                }),
                () -> { rules.held.remove(pkg); save(); render(); }});
    }

    private void digestMenu() {
        VaultUi.menu(host, "Digest times", new String[]{"Add a time", "Remove all"}, new VaultUi.Choice[]{
                () -> new android.app.TimePickerDialog(host, (view, h, m) -> {
                    int minute = h * 60 + m;
                    if (!rules.digestTimes.contains(minute)) rules.digestTimes.add(minute);
                    java.util.Collections.sort(rules.digestTimes);
                    save();
                    render();
                }, 8, 0, true).show(),
                () -> { rules.digestTimes.clear(); save(); render(); }});
    }

    private void leftOutMenu() {
        List<String> labels = new ArrayList<>();
        List<VaultUi.Choice> choices = new ArrayList<>();
        labels.add("Leave an app out");
        choices.add(() -> FeatureUi.pickApp(host, "Leave out of history", pkg -> {
            if (!rules.noHistory.contains(pkg)) rules.noHistory.add(pkg);
            save();
            render();
        }));
        for (String pkg : new ArrayList<>(rules.noHistory)) {
            labels.add("Include " + FeatureUi.appLabel(host, pkg) + " again");
            choices.add(() -> { rules.noHistory.remove(pkg); save(); render(); });
        }
        VaultUi.menu(host, "Apps left out", labels.toArray(new String[0]), choices.toArray(new VaultUi.Choice[0]));
    }

    private void addPattern() {
        FeatureUi.pickApp(host, "Which app sends it?", pkg ->
                FeatureUi.form(host, "Wording with {amount}", new String[]{"e.g.  paid {amount} to"}, null, "Add", v -> {
                    if (NotifParsers.compile(v[0]) == null) {
                        Toast.makeText(host, "Put {amount} once in the wording, with some words around it", Toast.LENGTH_LONG).show();
                        return;
                    }
                    VaultUi.menu(host, "What is it?", new String[]{"Spending", "A subscription charge"}, new VaultUi.Choice[]{
                            () -> finishPattern(pkg, v[0], "spend"), () -> finishPattern(pkg, v[0], "subscription")});
                }));
    }

    private void finishPattern(String pkg, String template, String direction) {
        NotifRules.Pattern p = new NotifRules.Pattern();
        p.pkg = pkg;
        p.template = template;
        p.direction = direction;
        rules.patterns.add(p);
        save();
        render();
    }

    private void addTrigger() {
        List<AutoScript> flows = AutoStore.all(host);
        if (flows.isEmpty()) {
            Toast.makeText(host, "Record a flow in Automation first", Toast.LENGTH_LONG).show();
            return;
        }
        FeatureUi.pickApp(host, "Which app sets it off?", pkg ->
                FeatureUi.form(host, "Only from (optional)", new String[]{"Part of the sender's name"}, null, "Next", v -> {
                    String[] names = new String[flows.size()];
                    VaultUi.Choice[] picks = new VaultUi.Choice[flows.size()];
                    for (int i = 0; i < names.length; i++) {
                        final AutoScript flow = flows.get(i);
                        names[i] = flow.name;
                        picks[i] = () -> {
                            NotifRules.Trigger t = new NotifRules.Trigger();
                            t.pkg = pkg;
                            t.sender = v[0];
                            t.flowId = flow.id;
                            rules.triggers.add(t);
                            save();
                            render();
                        };
                    }
                    VaultUi.menu(host, "Offer which flow?", names, picks);
                }));
    }
}
