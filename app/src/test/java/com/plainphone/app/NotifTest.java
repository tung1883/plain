package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class NotifTest {

    private static final ZoneId Z = ZoneId.of("Asia/Ho_Chi_Minh");

    private static NotifRules held(String pkg, String... allow) {
        NotifRules r = new NotifRules();
        r.held.put(pkg, new ArrayList<>(Arrays.asList(allow)));
        return r;
    }

    @Test
    public void heldAppsAreHeldExceptAllowedSenders() {
        NotifRules r = held("chat.app", "Mum");
        assertEquals(NotifRules.Action.HOLD, r.decide("chat.app", "Bob", "msg", false, false, false, false));
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "Mum Nguyen", "msg", false, false, false, false));
        assertEquals(NotifRules.Action.PASS, r.decide("other.app", "Bob", "msg", false, false, false, false));
    }

    @Test
    public void callsAlarmsAndOngoingAreNeverHeld() {
        NotifRules r = held("chat.app");
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "x", "call", false, false, false, false));
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "x", "alarm", false, false, false, false));
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "x", null, true, false, false, false));
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "x", null, false, true, false, false));
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "x", null, false, false, true, false));
        assertEquals(NotifRules.Action.PASS, r.decide("chat.app", "x", null, false, false, false, true));
        assertEquals(NotifRules.Action.HOLD, r.decide("chat.app", "x", null, false, false, false, false));
    }

    @Test
    public void historyIsOffByDefaultAndPerAppExclusion() {
        NotifRules r = new NotifRules();
        assertFalse(r.keepsHistoryFor("a"));
        r.historyOn = true;
        assertTrue(r.keepsHistoryFor("a"));
        r.noHistory.add("a");
        assertFalse(r.keepsHistoryFor("a"));
        assertTrue(r.keepsHistoryFor("b"));
    }

    @Test
    public void digestComesOnceAfterEachTime() {
        List<Integer> times = Arrays.asList(8 * 60, 18 * 60);
        long d = LocalDate.of(2026, 3, 10).atStartOfDay(Z).toInstant().toEpochMilli();
        long h = 3_600_000L;
        assertFalse(NotifDigest.due(times, d + 7 * h, 0, Z));
        assertTrue(NotifDigest.due(times, d + 8 * h + 60_000, d - h, Z));
        assertFalse(NotifDigest.due(times, d + 9 * h, d + 8 * h + 60_000, Z));          // already posted for 08:00
        assertTrue(NotifDigest.due(times, d + 18 * h + 1, d + 8 * h + 60_000, Z));       // 18:00 is next
        assertTrue(NotifDigest.due(times, d + 23 * h, d + 8 * h + 60_000, Z));           // late (phone was off): once
        assertFalse(NotifDigest.due(times, d + 23 * h, d + 19 * h, Z));
        assertFalse(NotifDigest.due(new ArrayList<>(), d + 23 * h, 0, Z));
    }

    @Test
    public void digestSummary() {
        List<NotifHistory.Entry> l = new ArrayList<>();
        for (String a : new String[]{"Zalo", "Zalo", "Facebook"}) {
            NotifHistory.Entry e = new NotifHistory.Entry();
            e.app = a;
            l.add(e);
        }
        assertEquals("Zalo 2, Facebook 1", NotifDigest.summary(l));
    }

    @Test
    public void historyRoundTripsSearchesAndExpires() throws Exception {
        NotifHistory.Entry a = new NotifHistory.Entry();
        a.app = "Zalo";
        a.title = "Nguyễn Văn A";
        a.text = "Hẹn gặp lúc 5 giờ";
        a.time = 2000;
        NotifHistory.Entry b = new NotifHistory.Entry();
        b.app = "Mail";
        b.title = "Invoice";
        b.text = "Your invoice is ready";
        b.time = 3000;
        b.held = true;
        List<NotifHistory.Entry> back = NotifHistory.fromJson(NotifHistory.toJson(Arrays.asList(a, b)));
        assertEquals(2, back.size());
        assertEquals("Hẹn gặp lúc 5 giờ", back.get(0).text);
        assertTrue(back.get(1).held);
        assertEquals("Mail", NotifHistory.search(back, "invoice").get(0).app);
        assertEquals("Zalo", NotifHistory.search(back, "nguyen gap").get(0).app);   // accents do not matter
        assertEquals(2, NotifHistory.search(back, "").size());
        assertEquals("Mail", NotifHistory.search(back, "").get(0).app);              // newest first
        List<String> old = NotifHistory.expired(Arrays.asList("2026-01-01", "2026-02-20", "2026-03-09", "junk"),
                LocalDate.of(2026, 3, 10), 30);
        assertEquals(Arrays.asList("2026-01-01"), old);
    }

    @Test
    public void rulesRoundTrip() throws Exception {
        NotifRules r = held("chat.app", "Mum");
        r.historyOn = true;
        r.retentionDays = 7;
        r.noHistory.add("x");
        NotifRules.Pattern p = new NotifRules.Pattern();
        p.pkg = "bank";
        p.template = "paid {amount} to";
        r.patterns.add(p);
        NotifRules.Trigger t = new NotifRules.Trigger();
        t.pkg = "chat.app";
        t.flowId = "f";
        r.triggers.add(t);
        NotifRules b = NotifRules.fromJson(r.toJson());
        assertEquals(Arrays.asList("Mum"), b.held.get("chat.app"));
        assertEquals(7, b.retentionDays);
        assertTrue(b.historyOn);
        assertEquals("paid {amount} to", b.patterns.get(0).template);
        assertEquals("f", b.triggers.get(0).flowId);
    }

    @Test
    public void triggersAreRateLimitedAndNameOneApp() {
        NotifRules r = new NotifRules();
        NotifRules.Trigger t = new NotifRules.Trigger();
        t.pkg = "chat.app";
        t.sender = "boss";
        t.flowId = "f";
        t.minGapMinutes = 10;
        r.triggers.add(t);
        long now = 1_000_000_000L;
        assertEquals(1, r.fire("chat.app", "The Boss", now).size());
        assertEquals(0, r.fire("chat.app", "The Boss", now + 5 * 60_000).size());      // too soon
        assertEquals(1, r.fire("chat.app", "The Boss", now + 11 * 60_000).size());
        assertEquals(0, r.fire("chat.app", "Someone else", now + 60 * 60_000).size()); // wrong sender
        assertEquals(0, r.fire("other.app", "boss", now + 60 * 60_000).size());        // wrong app
    }

    // The wording below is made up for the test; real bank wording must come from the owner's own samples.
    @Test
    public void patternMatchesAndNeedsOneAmount() {
        assertNotNull(NotifParsers.compile("paid {amount} to"));
        assertNull(NotifParsers.compile("paid to"));
        assertNull(NotifParsers.compile("{amount} then {amount}"));
        assertNull(NotifParsers.compile("{amount}"));
        NotifRules.Pattern p = new NotifRules.Pattern();
        p.pkg = "bank";
        p.template = "paid {amount} to";
        List<NotifRules.Pattern> ps = Arrays.asList(p);
        NotifParsers.Pending m = NotifParsers.match(ps, "bank", "Card", "You PAID 45.000 to Cafe X");
        assertNotNull(m);
        assertEquals(45_000, m.amount);
        assertNull(NotifParsers.match(ps, "other", "Card", "You paid 45.000 to Cafe X"));
        assertNull(NotifParsers.match(ps, "bank", "Card", "Salary received 45.000"));
        p.template = "balance {amount}d";
        assertEquals(1_200_000, NotifParsers.match(ps, "bank", "x", "Your balance 1,200,000d now").amount);
    }
}
