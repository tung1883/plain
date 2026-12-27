package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class MoneyTest {

    @Test
    public void crcMatchesTheStandardCheckValue() {
        assertEquals(0x29B1, VietQr.crc16("123456789"));
    }

    @Test
    public void vietQrRoundTrips() {
        String qr = VietQr.encode("970422", "0123456789", false, 50_000, "Tra tien an trua", "NGUYEN VAN A");
        assertTrue(VietQr.checksumOk(qr));
        VietQr.Payment p = VietQr.decode(qr);
        assertNotNull(p);
        assertEquals("970422", p.bin);
        assertEquals("0123456789", p.account);
        assertEquals(50_000, p.amount);
        assertEquals("Tra tien an trua", p.note);
        assertEquals("NGUYEN VAN A", p.name);
        assertFalse(p.toCard);
    }

    @Test
    public void vietQrWithoutAmountIsStatic() {
        String qr = VietQr.encode("970436", "9876543210", false, 0, "", "");
        assertTrue(qr.contains("010211"));
        assertFalse(qr.contains("5406"));
        assertEquals(0, VietQr.decode(qr).amount);
    }

    @Test
    public void vietQrToCard() {
        assertTrue(VietQr.decode(VietQr.encode("970422", "9704220000000000", true, 1000, "", "")).toCard);
    }

    @Test
    public void vietQrRejectsDamageAndOtherCodes() {
        String qr = VietQr.encode("970422", "0123456789", false, 50_000, "x", "A");
        String bad = qr.replace("50000", "50001");
        assertFalse(VietQr.checksumOk(bad));
        assertNull(VietQr.decode(bad));
        assertNull(VietQr.decode("https://example.com"));
        assertNull(VietQr.decode(null));
        // right checksum, but not a NAPAS account
        String other = "000201010211" + "5303704" + "5802VN" + "6304";
        assertNull(VietQr.decode(other + VietQr.crcHex(other)));
    }

    @Test
    public void asciiDropsAccentsAndCapsLength() {
        assertEquals("Nguyen Van Dung", VietQr.ascii("Nguyễn Văn Dũng", 25));
        assertEquals("Do Dinh", VietQr.ascii("Đỗ Đình", 25));
        assertEquals(5, VietQr.ascii("abcdefghij", 5).length());
    }

    @Test
    public void banksParse() {
        List<VietQr.Bank> banks = VietQr.parseBanks("[{\"bin\":\"970422\",\"name\":\"Military Bank\",\"short\":\"MB\"}]");
        assertEquals("MB", VietQr.findBank(banks, "970422").shortName);
        assertNull(VietQr.findBank(banks, "1"));
    }

    @Test
    public void amountsAsTyped() {
        assertEquals(35_000, MoneyAmount.parse("35k"));
        assertEquals(35_000, MoneyAmount.parse("35K"));
        assertEquals(1_200_000, MoneyAmount.parse("1.2tr"));
        assertEquals(1_500_000, MoneyAmount.parse("1,5tr"));
        assertEquals(1_200_000, MoneyAmount.parse("1tr2"));
        assertEquals(35_500, MoneyAmount.parse("35k5"));
        assertEquals(45_000, MoneyAmount.parse("45.000"));
        assertEquals(45_000, MoneyAmount.parse("45,000đ"));
        assertEquals(1_234_567, MoneyAmount.parse("1.234.567"));
        assertEquals(2_000_000, MoneyAmount.parse("2triệu"));
        assertEquals(250_000, MoneyAmount.parse("250000"));
        assertEquals(-1, MoneyAmount.parse("coffee"));
        assertEquals(-1, MoneyAmount.parse("0"));
        assertEquals(-1, MoneyAmount.parse(""));
        assertEquals(-1, MoneyAmount.parse(null));
    }

    @Test
    public void formatsWithDots() {
        assertEquals("35.000đ", MoneyAmount.format(35_000));
        assertEquals("1.234.567đ", MoneyAmount.format(1_234_567));
        assertEquals("500đ", MoneyAmount.format(500));
    }

    @Test
    public void splitsAmountFromWords() {
        MoneyAmount.Parsed p = MoneyAmount.split("35k coffee with An");
        assertEquals(35_000, p.amount);
        assertEquals("coffee with An", p.rest);
        p = MoneyAmount.split("coffee 35k");
        assertEquals(35_000, p.amount);
        assertEquals("coffee", p.rest);
        p = MoneyAmount.split("rent 2 triệu");
        assertEquals(2_000_000, p.amount);
        assertEquals("rent", p.rest);
        assertNull(MoneyAmount.split("just words"));
    }

    // --- ledger ----------------------------------------------------------------------

    @Test
    public void monthTotalsAndBars() {
        ZoneId z = ZoneId.of("Asia/Ho_Chi_Minh");
        List<Ledger.Entry> all = new ArrayList<>();
        all.add(entry(LocalDate.of(2026, 2, 1), 100_000, "Food & drink", z));
        all.add(entry(LocalDate.of(2026, 2, 1), 50_000, "Transport", z));
        all.add(entry(LocalDate.of(2026, 2, 28), 20_000, "Food & drink", z));
        all.add(entry(LocalDate.of(2026, 3, 1), 999, "Other", z));
        Ledger.Month m = Ledger.month(all, YearMonth.of(2026, 2), z);
        assertEquals(170_000, m.total);
        assertEquals(28, m.perDay.length);
        assertEquals(150_000, m.perDay[0]);
        assertEquals(20_000, m.perDay[27]);
        assertEquals(120_000, (long) m.perCategory.get("Food & drink"));
        assertEquals(3, m.entries.size());
    }

    private static Ledger.Entry entry(LocalDate d, long amount, String cat, ZoneId z) {
        Ledger.Entry e = new Ledger.Entry();
        e.amount = amount;
        e.category = cat;
        e.time = d.atTime(12, 0).atZone(z).toInstant().toEpochMilli();
        return e;
    }

    @Test
    public void ledgerJsonRoundTripsAndCsvIsSafe() throws Exception {
        List<Ledger.Entry> all = new ArrayList<>();
        Ledger.Entry e = entry(LocalDate.of(2026, 5, 5), 35_000, "Food & drink", ZoneId.of("UTC"));
        e.note = "=cmd, \"quoted\"";
        all.add(e);
        List<Ledger.Entry> back = Ledger.fromJson(Ledger.toJson(all));
        assertEquals(35_000, back.get(0).amount);
        assertEquals(e.note, back.get(0).note);
        String csv = Ledger.csv(all, ZoneId.of("UTC"));
        assertTrue(csv.contains("\"'=cmd, \"\"quoted\"\"\""));
        assertTrue(csv.startsWith("time,amount_vnd,category,note,source"));
    }

    @Test
    public void categoryGuess() {
        assertEquals("Food & drink", Ledger.guessCategory("cà phê với An"));
        assertEquals("Food & drink", Ledger.guessCategory("coffee"));
        assertEquals("Transport", Ledger.guessCategory("Grab về nhà"));
        assertEquals("Subscriptions", Ledger.guessCategory("netflix"));
        assertEquals("Other", Ledger.guessCategory("zzz"));
    }

    // --- subscriptions -------------------------------------------------------------------

    private static Subscriptions.Sub sub(String name, long price, Subscriptions.Period p, int day) {
        Subscriptions.Sub s = new Subscriptions.Sub();
        s.name = name;
        s.price = price;
        s.period = p;
        s.day = day;
        return s;
    }

    @Test
    public void monthlyRenewalHandlesShortMonths() {
        Subscriptions.Sub s = sub("n", 1, Subscriptions.Period.MONTHLY, 31);
        assertEquals(LocalDate.of(2026, 2, 28), Subscriptions.next(s, LocalDate.of(2026, 2, 10)));
        assertEquals(LocalDate.of(2028, 2, 29), Subscriptions.next(s, LocalDate.of(2028, 2, 10)));
        assertEquals(LocalDate.of(2026, 3, 31), Subscriptions.next(s, LocalDate.of(2026, 2, 28).plusDays(1)));
        assertEquals(LocalDate.of(2026, 4, 30), Subscriptions.next(s, LocalDate.of(2026, 4, 1)));
        // renewal today still counts as upcoming
        assertEquals(LocalDate.of(2026, 1, 15), Subscriptions.next(sub("n", 1, Subscriptions.Period.MONTHLY, 15), LocalDate.of(2026, 1, 15)));
        // passed this month: next month, across the year end
        assertEquals(LocalDate.of(2027, 1, 5), Subscriptions.next(sub("n", 1, Subscriptions.Period.MONTHLY, 5), LocalDate.of(2026, 12, 20)));
    }

    @Test
    public void yearlyAndWeeklyRenewal() {
        Subscriptions.Sub y = sub("y", 1, Subscriptions.Period.YEARLY, 29);
        y.month = 2;
        assertEquals(LocalDate.of(2027, 2, 28), Subscriptions.next(y, LocalDate.of(2026, 3, 1)));
        assertEquals(LocalDate.of(2028, 2, 29), Subscriptions.next(y, LocalDate.of(2027, 3, 1)));
        Subscriptions.Sub w = sub("w", 1, Subscriptions.Period.WEEKLY, 1);   // Monday
        assertEquals(LocalDate.of(2026, 12, 21), Subscriptions.next(w, LocalDate.of(2026, 12, 19)));   // Saturday
        assertEquals(LocalDate.of(2026, 12, 21), Subscriptions.next(w, LocalDate.of(2026, 12, 21)));
    }

    @Test
    public void monthlyTotalSpreadsYearly() {
        List<Subscriptions.Sub> l = new ArrayList<>();
        l.add(sub("a", 260_000, Subscriptions.Period.MONTHLY, 1));
        l.add(sub("b", 1_200_000, Subscriptions.Period.YEARLY, 1));
        assertEquals(360_000, Subscriptions.monthlyTotal(l));
    }

    @Test
    public void upcomingAndReminders() {
        LocalDate today = LocalDate.of(2026, 3, 10);
        List<Subscriptions.Sub> l = new ArrayList<>();
        l.add(sub("late", 1, Subscriptions.Period.MONTHLY, 25));
        l.add(sub("soon", 1, Subscriptions.Period.MONTHLY, 12));
        l.add(sub("today", 1, Subscriptions.Period.MONTHLY, 10));
        List<Subscriptions.Sub> up = Subscriptions.upcoming(l, today, 7);
        assertEquals(2, up.size());
        assertEquals("today", up.get(0).name);
        assertEquals(2, Subscriptions.dueReminders(l, today).size());
        l.get(1).lastRemindedFor = "2026-03-12";
        assertEquals(1, Subscriptions.dueReminders(l, today).size());
    }

    @Test
    public void subCommand() {
        Subscriptions.Sub s = Subscriptions.parseCommand("netflix 260k 15");
        assertEquals("netflix", s.name);
        assertEquals(260_000, s.price);
        assertEquals(15, s.day);
        assertEquals("Apple Music", Subscriptions.parseCommand("Apple Music 59k 3").name);
        assertNull(Subscriptions.parseCommand("netflix 260k"));
        assertNull(Subscriptions.parseCommand("netflix 260k 40"));
        assertNull(Subscriptions.parseCommand("netflix abc 5"));
    }

    @Test
    public void subJsonRoundTrips() throws Exception {
        Subscriptions.Sub s = sub("n", 5, Subscriptions.Period.YEARLY, 3);
        s.month = 7;
        Subscriptions.Sub b = Subscriptions.fromJson(Subscriptions.toJson(java.util.Collections.singletonList(s))).get(0);
        assertEquals(Subscriptions.Period.YEARLY, b.period);
        assertEquals(7, b.month);
        assertEquals(s.id, b.id);
    }
}
