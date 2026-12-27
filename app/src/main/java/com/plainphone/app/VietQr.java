package com.plainphone.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * VietQR / NAPAS 247 payment codes: an EMVCo merchant-presented string of tag-length-value fields.
 *
 * <pre>
 * 00 version "01"            01 "11" fixed / "12" amount inside
 * 38 NAPAS account info:     00 GUID "A000000727"
 *                            01 beneficiary: 00 bank BIN, 01 account (or card) number
 *                            02 service "QRIBFTTA" (to account) / "QRIBFTTC" (to card)
 * 52 category "0000"   53 currency "704"   54 amount (digits, no separators)
 * 58 country "VN"      59 name   60 city   62 extra: 08 note
 * 63 CRC16 (CCITT-FALSE) of everything before it, plus "6304"
 * </pre>
 *
 * Written from the public description of the format; check a generated code with the bank app
 * before relying on it. Plain only reads and draws the code: it never moves money.
 */
final class VietQr {

    private VietQr() {}

    static final String GUID = "A000000727";

    /** What a code says. Fields not in the code are empty / zero. */
    static final class Payment {
        String bin = "";
        String account = "";
        boolean toCard;
        long amount;          // đồng, 0 when the code leaves it open
        String note = "";
        String name = "";
    }

    // --- CRC ------------------------------------------------------------------------

    static int crc16(String s) {
        int crc = 0xFFFF;
        for (byte b : s.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) & 0xFFFF : (crc << 1) & 0xFFFF;
        }
        return crc;
    }

    static String crcHex(String s) {
        return String.format(java.util.Locale.ROOT, "%04X", crc16(s));
    }

    // --- TLV ----------------------------------------------------------------------------

    /** Splits one level of TLV; null if the text is not well formed. Keeps the order. */
    static Map<String, String> tlv(String s) {
        Map<String, String> out = new LinkedHashMap<>();
        int i = 0;
        while (i < s.length()) {
            if (i + 4 > s.length()) return null;
            String tag = s.substring(i, i + 2);
            int len;
            try { len = Integer.parseInt(s.substring(i + 2, i + 4)); } catch (NumberFormatException e) { return null; }
            if (len < 0 || i + 4 + len > s.length()) return null;
            out.put(tag, s.substring(i + 4, i + 4 + len));
            i += 4 + len;
        }
        return out;
    }

    private static String field(String tag, String value) {
        // Length counts characters of the UTF-8 form; names and notes are ASCII (no accents) by design.
        return tag + String.format(java.util.Locale.ROOT, "%02d", value.length()) + value;
    }

    // --- decode ------------------------------------------------------------------------------

    /** True when the text is an EMV QR string with a correct checksum. */
    static boolean checksumOk(String text) {
        if (text == null || text.length() < 8) return false;
        int at = text.length() - 8;
        if (!text.startsWith("6304", at)) return false;
        return crcHex(text.substring(0, at + 4)).equalsIgnoreCase(text.substring(at + 4));
    }

    /** Reads a VietQR; null if it is not one, or the checksum fails. */
    static Payment decode(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!checksumOk(t)) return null;
        Map<String, String> top = tlv(t);
        if (top == null || !"704".equals(top.get("53") == null ? "704" : top.get("53"))) return null;
        Map<String, String> napas = top.get("38") == null ? null : tlv(top.get("38"));
        if (napas == null || !GUID.equalsIgnoreCase(napas.get("00"))) return null;
        Map<String, String> who = napas.get("01") == null ? null : tlv(napas.get("01"));
        if (who == null || who.get("00") == null || who.get("01") == null) return null;
        Payment p = new Payment();
        p.bin = who.get("00");
        p.account = who.get("01");
        p.toCard = "QRIBFTTC".equalsIgnoreCase(napas.get("02"));
        if (top.get("54") != null) {
            try { p.amount = Math.round(Double.parseDouble(top.get("54"))); } catch (NumberFormatException e) { return null; }
        }
        if (top.get("59") != null) p.name = top.get("59");
        if (top.get("62") != null) {
            Map<String, String> extra = tlv(top.get("62"));
            if (extra != null && extra.get("08") != null) p.note = extra.get("08");
        }
        return p;
    }

    // --- encode --------------------------------------------------------------------------------

    /** A VietQR string. {@code amount} 0 leaves the amount for the payer to type. */
    static String encode(String bin, String account, boolean toCard, long amount, String note, String name) {
        String who = field("00", bin) + field("01", account);
        String napas = field("00", GUID) + field("01", who) + field("02", toCard ? "QRIBFTTC" : "QRIBFTTA");
        StringBuilder sb = new StringBuilder();
        sb.append(field("00", "01"));
        sb.append(field("01", amount > 0 ? "12" : "11"));
        sb.append(field("38", napas));
        sb.append(field("52", "0000"));
        sb.append(field("53", "704"));
        if (amount > 0) sb.append(field("54", Long.toString(amount)));
        sb.append(field("58", "VN"));
        String n = ascii(name, 25);
        if (!n.isEmpty()) sb.append(field("59", n));
        String memo = ascii(note, 25);
        if (!memo.isEmpty()) sb.append(field("62", field("08", memo)));
        sb.append("6304");
        return sb + crcHex(sb.toString());
    }

    /** Bank apps read plain ASCII safely: drop Vietnamese accents and anything unusual, cap the length. */
    static String ascii(String s, int max) {
        if (s == null) return "";
        String d = java.text.Normalizer.normalize(s.replace('đ', 'd').replace('Đ', 'D'), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replaceAll("[^\\x20-\\x7E]", "").trim();
        return d.length() > max ? d.substring(0, max).trim() : d;
    }

    /** A list of banks, as read from {@code assets/money/banks.json}: [{"bin":"970422","name":"MB","short":"MB"}]. */
    static final class Bank {
        final String bin, name, shortName;
        Bank(String bin, String name, String shortName) { this.bin = bin; this.name = name; this.shortName = shortName; }
        @Override public String toString() { return shortName + " - " + name; }
    }

    static List<Bank> parseBanks(String json) {
        List<Bank> out = new ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                out.add(new Bank(o.getString("bin"), o.getString("name"), o.optString("short", o.getString("name"))));
            }
        } catch (org.json.JSONException ignored) { }
        return out;
    }

    static Bank findBank(List<Bank> banks, String bin) {
        for (Bank b : banks) if (b.bin.equals(bin)) return b;
        return null;
    }
}
