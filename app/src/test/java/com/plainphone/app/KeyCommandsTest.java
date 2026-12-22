package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class KeyCommandsTest {

    private static final class Fake implements KeyCommands.Source {
        boolean codesLocked, moneyLocked, accountSet = true;
        final List<String[]> accounts = new ArrayList<>();
        final Map<String, String> snippets = new LinkedHashMap<>();
        final List<String[]> flows = new ArrayList<>();
        public List<String[]> accounts() { return accounts; }
        public boolean codesLocked() { return codesLocked; }
        public boolean moneyLocked() { return moneyLocked; }
        public boolean accountSet() { return accountSet; }
        public Map<String, String> snippets() { return snippets; }
        public List<String[]> flows() { return flows; }
    }

    private static Fake fake() {
        Fake f = new Fake();
        f.accounts.add(new String[]{"1", "GitHub: me@x.com"});
        f.accounts.add(new String[]{"2", "Google: me@x.com"});
        f.snippets.put("addr", "12 Hue Street, Hanoi");
        f.flows.add(new String[]{"f1", "gpt", "Ask ChatGPT"});
        return f;
    }

    private static List<KeyCommands.Suggestion> typed(String before, Fake f) {
        return KeyCommands.suggest(KeyCommands.active(before), f);
    }

    @Test
    public void onlyAWordStartingWithASemicolonIsACommand() {
        assertNull(KeyCommands.active("hello"));
        assertNull(KeyCommands.active("a;b"));          // not at the start of a word
        assertNull(KeyCommands.active("done; "));
        assertNull(KeyCommands.active("; "));
        assertNotNull(KeyCommands.active(";"));
        assertEquals(";otp git", KeyCommands.active("see you ;otp git").typed);
        assertEquals("otp", KeyCommands.active("x ;otp git").word);
        assertEquals("git", KeyCommands.active("x ;otp git").args);
        assertNull(KeyCommands.active("line one ;otp\nplain second line"));   // only the current line
        assertEquals(";qr 50k lunch", KeyCommands.active("pay ;qr 50k lunch").typed);
    }

    @Test
    public void barSemicolonListsEverything() {
        List<KeyCommands.Suggestion> s = typed(";", fake());
        assertEquals(KeyCommands.BUILT_IN.length + 2, s.size());
    }

    @Test
    public void otpOffersMatchingAccounts() {
        List<KeyCommands.Suggestion> s = typed(";otp git", fake());
        assertEquals(1, s.size());
        assertEquals(KeyCommands.Kind.OTP_CODE, s.get(0).kind);
        assertEquals("1", s.get(0).text);
        assertEquals(2, typed(";otp ", fake()).size());
        assertEquals(KeyCommands.Kind.NOTE, typed(";otp zzz", fake()).get(0).kind);
    }

    @Test
    public void lockedCodesOfferOnlyAnUnlock() {
        Fake f = fake();
        f.codesLocked = true;
        List<KeyCommands.Suggestion> s = typed(";otp git", f);
        assertEquals(1, s.size());
        assertEquals(KeyCommands.Kind.UNLOCK, s.get(0).kind);
        assertEquals("codes", s.get(0).text);
    }

    @Test
    public void qrNeedsAnAmountAndAnAccount() {
        List<KeyCommands.Suggestion> s = typed(";qr 50k lunch", fake());
        assertEquals(KeyCommands.Kind.QR_IMAGE, s.get(0).kind);
        assertEquals(50_000, s.get(0).amount);
        assertEquals("lunch", s.get(0).arg);
        assertEquals(KeyCommands.Kind.QR_IMAGE, typed(";qr", fake()).get(0).kind);   // any amount
        assertEquals(KeyCommands.Kind.NOTE, typed(";qr lunch", fake()).get(0).kind);
        Fake none = fake();
        none.accountSet = false;
        assertEquals(KeyCommands.Kind.NOTE, typed(";qr 50k", none).get(0).kind);
        Fake locked = fake();
        locked.moneyLocked = true;
        assertEquals(KeyCommands.Kind.UNLOCK, typed(";qr 50k", locked).get(0).kind);
    }

    @Test
    public void subAndSpend() {
        KeyCommands.Suggestion s = typed(";sub netflix 260k 15", fake()).get(0);
        assertEquals(KeyCommands.Kind.ADD_SUB, s.kind);
        assertEquals("netflix 260k 15", s.text);
        assertEquals(KeyCommands.Kind.NOTE, typed(";sub netflix", fake()).get(0).kind);
        KeyCommands.Suggestion sp = typed(";spend 35k coffee", fake()).get(0);
        assertEquals(KeyCommands.Kind.SPEND, sp.kind);
        assertEquals(35_000, sp.amount);
        assertEquals("coffee", sp.arg);
    }

    @Test
    public void snippetsFlowsAndTheirManagement() {
        KeyCommands.Suggestion s = typed(";addr", fake()).get(0);
        assertEquals(KeyCommands.Kind.SNIPPET, s.kind);
        assertEquals("12 Hue Street, Hanoi", s.text);
        assertEquals(KeyCommands.Kind.FLOW, typed(";gpt reply yes", fake()).get(0).kind);
        assertEquals("reply yes", typed(";gpt reply yes", fake()).get(0).arg);
        KeyCommands.Suggestion save = typed(";snip bank 0123 456", fake()).get(0);
        assertEquals(KeyCommands.Kind.SAVE_SNIPPET, save.kind);
        assertEquals("bank", save.arg);
        assertEquals("0123 456", save.text);
        assertEquals(KeyCommands.Kind.NOTE, typed(";snip otp hello", fake()).get(0).kind);   // a built-in name
        assertEquals(KeyCommands.Kind.DELETE_SNIPPET, typed(";unsnip ad", fake()).get(0).kind);
    }

    @Test
    public void prefixesCompleteTheWord() {
        List<KeyCommands.Suggestion> s = typed(";sp", fake());
        assertEquals(1, s.size());
        assertEquals(KeyCommands.Kind.COMPLETE, s.get(0).kind);
        assertEquals(";spend ", s.get(0).text);
        assertTrue(typed(";zzz", fake()).isEmpty());
    }

    @Test
    public void telexDoesNotBreakCommandWords() {
        // Telex turns "dd" into "đ", so ";addr" arrives as ";ađr"; "aa"/"oo"/"ee" and "w" modifiers likewise
        assertEquals(KeyCommands.key("addr"), KeyCommands.key("ađr"));
        assertEquals(KeyCommands.Kind.SNIPPET, typed(";ađr", fake()).get(0).kind);
        assertEquals(KeyCommands.key("otp"), KeyCommands.key("ôtp") .replace("ô", "o"));
        assertEquals(KeyCommands.key("goo"), KeyCommands.key("gô"));
        assertEquals(KeyCommands.key("muw"), KeyCommands.key("mư"));
        assertFalse(KeyCommands.key("qr").isEmpty());
    }

    @Test
    public void builtInNamesAreReserved() {
        assertTrue(KeyCommands.isBuiltIn("OTP"));
        assertTrue(KeyCommands.isBuiltIn("qr"));
        assertFalse(KeyCommands.isBuiltIn("addr"));
    }
}
