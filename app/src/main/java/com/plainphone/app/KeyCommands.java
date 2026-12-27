package com.plainphone.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Commands typed from the keyboard: a word starting with {@code ;} at the start of a word.
 * The keyboard shows suggestions above the keys; nothing runs without a tap. This class only
 * decides what to offer; {@link KeyCommandRunner} does it.
 *
 * <pre>
 * ;otp github        insert the current code        ;qr 50k lunch   insert a payment QR picture
 * ;sub netflix 260k 15   add a subscription         ;spend 35k coffee   record spending
 * ;addr              insert a saved snippet         ;snip addr 12 Hue St   save a snippet
 * ;unsnip addr       forget a snippet               ;&lt;flow&gt;   run a flow (it still asks)
 * </pre>
 */
final class KeyCommands {

    private KeyCommands() {}

    static final String[] BUILT_IN = {"otp", "qr", "sub", "spend", "snip", "unsnip"};

    enum Kind { OTP_CODE, QR_IMAGE, ADD_SUB, SPEND, SNIPPET, SAVE_SNIPPET, DELETE_SNIPPET, FLOW, UNLOCK, NOTE, COMPLETE }

    static final class Suggestion {
        final Kind kind;
        final String label;
        final String hint;
        final String text;       // account id / snippet text / flow id / command to complete
        final String arg;        // note, flow args, snippet name
        final long amount;

        Suggestion(Kind kind, String label, String hint, String text, String arg, long amount) {
            this.kind = kind;
            this.label = label;
            this.hint = hint;
            this.text = text;
            this.arg = arg;
            this.amount = amount;
        }
    }

    /** What the commands can draw on; the keyboard backs it with the real stores, tests with lists. */
    interface Source {
        /** {id, title} of each authenticator account. */
        List<String[]> accounts();
        boolean codesLocked();
        boolean moneyLocked();
        boolean accountSet();
        Map<String, String> snippets();
        /** {id, command, name} of each flow that has a command. */
        List<String[]> flows();
    }

    /** The command being typed: from the {@code ;} to the cursor. */
    static final class Active {
        final String typed;   // ";otp git"
        final String word;    // "otp"
        final String args;    // "git"
        final boolean spaced; // a space follows the word, so it is complete

        Active(String typed, String word, String args, boolean spaced) {
            this.typed = typed;
            this.word = word;
            this.args = args;
            this.spaced = spaced;
        }
    }

    /** The command at the end of {@code before} (the text before the cursor), or null. */
    static Active active(String before) {
        if (before == null) return null;
        int nl = before.lastIndexOf('\n');
        String line = nl >= 0 ? before.substring(nl + 1) : before;
        int at = line.lastIndexOf(';');
        if (at < 0) return null;
        if (at > 0 && !Character.isWhitespace(line.charAt(at - 1))) return null;
        String typed = line.substring(at);
        if (typed.length() > 120) return null;
        String body = typed.substring(1);
        int sp = indexOfSpace(body);
        String word = sp < 0 ? body : body.substring(0, sp);
        String args = sp < 0 ? "" : body.substring(sp + 1);
        if (word.isEmpty() && sp >= 0) return null;   // "; " is just punctuation
        return new Active(typed, word, args.trim(), sp >= 0);
    }

    private static int indexOfSpace(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isWhitespace(s.charAt(i))) return i;
        return -1;
    }

    /**
     * A word as compared: lower case, no accents, and the doubled and modifier keys Vietnamese Telex
     * turns into one letter (dd = đ, aa = â, ee = ê, oo = ô, aw = ă, ow = ơ, uw = ư) folded away
     * on both sides, so ";addr" still matches after Telex has made it ";ađr".
     */
    static String key(String s) {
        String d = Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return d.replace("dd", "d").replace("aa", "a").replace("ee", "e").replace("oo", "o")
                .replaceAll("(?<=[aou])w", "");
    }

    /** What to offer for {@code active}; empty when it is not a command. */
    static List<Suggestion> suggest(Active a, Source src) {
        List<Suggestion> out = new ArrayList<>();
        if (a == null) return out;
        String w = key(a.word);

        // A built-in, once its word is complete (typed in full, or followed by a space).
        for (String b : BUILT_IN) {
            if (key(b).equals(w) && (a.spaced || a.args.isEmpty())) {
                builtIn(b, a, src, out);
                if (a.spaced || !out.isEmpty()) return out;
            }
        }
        // A snippet or a flow, exact.
        for (Map.Entry<String, String> s : src.snippets().entrySet()) {
            if (key(s.getKey()).equals(w) && !w.isEmpty()) {
                out.add(new Suggestion(Kind.SNIPPET, s.getKey(), preview(s.getValue()), s.getValue(), "", 0));
            }
        }
        for (String[] f : src.flows()) {
            if (key(f[1]).equals(w) && !w.isEmpty()) {
                out.add(new Suggestion(Kind.FLOW, "Run " + f[2], a.args.isEmpty() ? "Flow" : a.args, f[0], a.args, 0));
            }
        }
        if (!out.isEmpty() || a.spaced) return out;

        // Still typing the word: everything it could become.
        for (String b : BUILT_IN) {
            if (key(b).startsWith(w)) out.add(new Suggestion(Kind.COMPLETE, ";" + b, describe(b), ";" + b + " ", "", 0));
        }
        for (Map.Entry<String, String> s : src.snippets().entrySet()) {
            if (key(s.getKey()).startsWith(w)) {
                out.add(new Suggestion(Kind.SNIPPET, s.getKey(), preview(s.getValue()), s.getValue(), "", 0));
            }
        }
        for (String[] f : src.flows()) {
            if (key(f[1]).startsWith(w)) out.add(new Suggestion(Kind.FLOW, "Run " + f[2], "Flow", f[0], "", 0));
        }
        return out;
    }

    private static void builtIn(String cmd, Active a, Source src, List<Suggestion> out) {
        switch (cmd) {
            case "otp": {
                if (src.codesLocked()) {
                    out.add(new Suggestion(Kind.UNLOCK, "Unlock the codes", "Needs your PIN", "codes", "", 0));
                    return;
                }
                String q = key(a.args);
                for (String[] acct : src.accounts()) {
                    if (q.isEmpty() || key(acct[1]).contains(q)) {
                        out.add(new Suggestion(Kind.OTP_CODE, acct[1], "Insert the code", acct[0], "", 0));
                    }
                }
                if (out.isEmpty()) out.add(new Suggestion(Kind.NOTE, "No account matches", "Add accounts in Authenticator", "", "", 0));
                return;
            }
            case "qr": {
                if (src.moneyLocked()) {
                    out.add(new Suggestion(Kind.UNLOCK, "Unlock Money", "Needs your PIN", "money", "", 0));
                    return;
                }
                if (!src.accountSet()) {
                    out.add(new Suggestion(Kind.NOTE, "Set up my account first", "Money > Pay", "", "", 0));
                    return;
                }
                long amount = 0;
                String note = "";
                if (!a.args.isEmpty()) {
                    MoneyAmount.Parsed p = MoneyAmount.split(a.args);
                    if (p == null) {
                        out.add(new Suggestion(Kind.NOTE, "Type an amount, like 50k", ";qr 50k lunch", "", "", 0));
                        return;
                    }
                    amount = p.amount;
                    note = p.rest;
                }
                out.add(new Suggestion(Kind.QR_IMAGE, amount > 0 ? "QR " + MoneyAmount.format(amount) : "QR, any amount",
                        note.isEmpty() ? "Insert a picture" : note, "", note, amount));
                return;
            }
            case "spend": {
                if (src.moneyLocked()) {
                    out.add(new Suggestion(Kind.UNLOCK, "Unlock Money", "Needs your PIN", "money", "", 0));
                    return;
                }
                MoneyAmount.Parsed p = a.args.isEmpty() ? null : MoneyAmount.split(a.args);
                if (p == null) {
                    out.add(new Suggestion(Kind.NOTE, "Type an amount and what for", ";spend 35k coffee", "", "", 0));
                } else {
                    out.add(new Suggestion(Kind.SPEND, "Spent " + MoneyAmount.format(p.amount),
                            p.rest.isEmpty() ? "Record it" : p.rest, "", p.rest, p.amount));
                }
                return;
            }
            case "sub": {
                if (src.moneyLocked()) {
                    out.add(new Suggestion(Kind.UNLOCK, "Unlock Money", "Needs your PIN", "money", "", 0));
                    return;
                }
                Subscriptions.Sub s = Subscriptions.parseCommand(a.args);
                if (s == null) {
                    out.add(new Suggestion(Kind.NOTE, "Type a name, a price and a day", ";sub netflix 260k 15", "", "", 0));
                } else {
                    out.add(new Suggestion(Kind.ADD_SUB, "Add " + s.name + " " + MoneyAmount.format(s.price),
                            "Renews on the " + s.day + "th", a.args, "", 0));
                }
                return;
            }
            case "snip": {
                int sp = indexOfSpace(a.args);
                if (sp < 0 || a.args.substring(sp).trim().isEmpty()) {
                    out.add(new Suggestion(Kind.NOTE, "Type a name, then the text", ";snip addr 12 Hue Street", "", "", 0));
                    return;
                }
                String name = a.args.substring(0, sp);
                String text = a.args.substring(sp).trim();
                if (!name.matches("[A-Za-z0-9_-]{1,20}") || isBuiltIn(name)) {
                    out.add(new Suggestion(Kind.NOTE, "Use a short name: letters and numbers", "", "", "", 0));
                    return;
                }
                out.add(new Suggestion(Kind.SAVE_SNIPPET, "Save ;" + name, preview(text), text, name, 0));
                return;
            }
            case "unsnip": {
                String q = key(a.args);
                for (String name : src.snippets().keySet()) {
                    if (q.isEmpty() || key(name).startsWith(q)) {
                        out.add(new Suggestion(Kind.DELETE_SNIPPET, "Forget ;" + name, "", "", name, 0));
                    }
                }
                if (out.isEmpty()) out.add(new Suggestion(Kind.NOTE, "No such snippet", "", "", "", 0));
                return;
            }
            default:
        }
    }

    static boolean isBuiltIn(String name) {
        String k = key(name);
        for (String b : BUILT_IN) if (key(b).equals(k)) return true;
        return false;
    }

    private static String describe(String b) {
        switch (b) {
            case "otp": return "Insert a login code";
            case "qr": return "Insert a payment QR";
            case "sub": return "Add a subscription";
            case "spend": return "Record spending";
            case "snip": return "Save a snippet";
            default: return "Forget a snippet";
        }
    }

    private static String preview(String s) {
        String flat = s.replaceAll("\\s+", " ").trim();
        return flat.length() > 40 ? flat.substring(0, 40) + "..." : flat;
    }
}
