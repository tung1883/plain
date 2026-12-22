package com.plainphone.app;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text of a screenshot (from ML Kit's text recognition) and decides whether it shows a
 * finished money transfer or payment, and if so how much, to whom and for what. It uses general
 * words only (success, amount, recipient, message, in Vietnamese and English) and no bank's
 * particular layout: banks differ, so treat a result as a suggestion for "To confirm", never as a
 * fact. A screenshot that mentions failure is ignored.
 */
final class ReceiptParser {

    private ReceiptParser() {}

    static final class Receipt {
        final long amount;
        final String receiver;
        final String note;
        Receipt(long amount, String receiver, String note) { this.amount = amount; this.receiver = receiver; this.note = note; }
    }

    private static final String[] SUCCESS = {"thanh cong", "successful", "successfully", "da chuyen", "transfer complete",
            "payment complete", "da thanh toan", "giao dich hoan tat", "completed"};
    private static final String[] FAILED = {"that bai", "failed", "khong thanh cong", "declined", "bi tu choi", "da huy", "cancelled", "canceled", "unsuccessful"};
    private static final String[] AMOUNT_LABELS = {"so tien", "amount", "tong tien", "gia tri giao dich", "total", "so tien giao dich"};
    private static final String[] RECEIVER_LABELS = {"nguoi nhan", "nguoi thu huong", "ten nguoi nhan", "den", "recipient", "beneficiary", "to", "ten tai khoan nhan", "chuyen den"};
    private static final String[] NOTE_LABELS = {"noi dung", "loi nhan", "message", "content", "description", "note", "noi dung chuyen khoan"};

    private static final Pattern NUMBER = Pattern.compile("(\\d{1,3}(?:[.,]\\d{3})+|\\d{4,})");
    private static final Pattern WITH_CURRENCY = Pattern.compile("(\\d{1,3}(?:[.,]\\d{3})+|\\d{4,})\\s*(?:vnd|vn\u0111|\u0111|\u20ab|d\\b)", Pattern.CASE_INSENSITIVE);

    /** Lower case without accents, for matching words. */
    static String fold(String s) {
        return Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT).replace('\u0111', 'd'), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static boolean any(String folded, String[] words) {
        for (String w : words) if (folded.contains(w)) return true;
        return false;
    }

    /** The receipt in {@code text}, or null if it does not show a finished transfer with an amount. */
    static Receipt parse(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String all = fold(text);
        if (any(all, FAILED)) return null;
        if (!any(all, SUCCESS)) return null;
        String[] lines = text.split("\\r?\\n");
        String[] folded = new String[lines.length];
        for (int i = 0; i < lines.length; i++) folded[i] = fold(lines[i]);

        long amount = amountNearLabel(lines, folded);
        if (amount <= 0) {
            Matcher m = WITH_CURRENCY.matcher(text);
            if (m.find()) amount = MoneyAmount.parse(m.group(1));
        }
        if (amount < 1000) return null;   // a transfer of under a thousand dong is a misread

        return new Receipt(amount, valueAfterLabel(lines, folded, RECEIVER_LABELS, true), valueAfterLabel(lines, folded, NOTE_LABELS, false));
    }

    private static long amountNearLabel(String[] lines, String[] folded) {
        for (int i = 0; i < lines.length; i++) {
            if (!startsWithLabel(folded[i], AMOUNT_LABELS)) continue;
            for (int j = i; j <= Math.min(i + 1, lines.length - 1); j++) {
                Matcher m = NUMBER.matcher(lines[j]);
                while (m.find()) {
                    long v = MoneyAmount.parse(m.group(1));
                    if (v >= 1000) return v;
                }
            }
        }
        return -1;
    }

    private static boolean startsWithLabel(String folded, String[] labels) {
        String f = folded.trim();
        for (String l : labels) if (f.equals(l) || f.startsWith(l + ":") || f.startsWith(l + " ")) return true;
        return false;
    }

    /** The text after a label on the same line ("Recipient: Nguyen A"), else the next line; "" if none. */
    private static String valueAfterLabel(String[] lines, String[] folded, String[] labels, boolean allowShortLabels) {
        for (int i = 0; i < lines.length; i++) {
            String f = folded[i].trim();
            for (String l : labels) {
                if (!allowShortLabels && l.length() < 3) continue;
                if (l.length() <= 3 && !(f.equals(l) || f.startsWith(l + ":"))) continue;   // "to", "den": only as a label of its own
                if (f.equals(l) || f.startsWith(l + ":") || (l.length() > 3 && f.startsWith(l + " "))) {
                    String rest = lines[i].trim();
                    int colon = rest.indexOf(':');
                    String v = colon >= 0 ? rest.substring(colon + 1).trim() : rest.length() > l.length() ? rest.substring(Math.min(rest.length(), l.length())).trim() : "";
                    if (v.isEmpty() && i + 1 < lines.length) v = lines[i + 1].trim();
                    if (!v.isEmpty() && v.length() <= 80) return v;
                }
            }
        }
        return "";
    }

    /** One line for the "To confirm" list. */
    static String describe(Receipt r) {
        StringBuilder sb = new StringBuilder("Screenshot");
        if (!r.receiver.isEmpty()) sb.append(": ").append(r.receiver);
        if (!r.note.isEmpty()) sb.append(" - ").append(r.note);
        String s = sb.toString();
        return s.length() > 80 ? s.substring(0, 80) : s;
    }
}
