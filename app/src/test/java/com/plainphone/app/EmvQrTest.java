package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmvQrTest {

    private static String tlv(String tag, String v) { return tag + String.format("%02d", v.length()) + v; }

    private static String code(String merchantAccount, String currency, String amount, String name, String city, String extra) {
        StringBuilder sb = new StringBuilder(tlv("00", "01")).append(tlv("01", amount.isEmpty() ? "11" : "12"));
        sb.append(merchantAccount).append(tlv("52", "5812")).append(tlv("53", currency));
        if (!amount.isEmpty()) sb.append(tlv("54", amount));
        sb.append(tlv("58", "XX")).append(tlv("59", name)).append(tlv("60", city));
        if (extra != null) sb.append(tlv("62", extra));
        sb.append("6304");
        return sb + VietQr.crcHex(sb.toString());
    }

    @Test
    public void readsAnotherSchemesMerchantCode() {
        String acct = tlv("29", tlv("00", "A000000677010111") + tlv("01", "0066812345678"));
        String raw = code(acct, "764", "125.50", "COFFEE SHOP", "BANGKOK", tlv("08", "order 7"));
        EmvQr.Info i = EmvQr.parse(raw);
        assertNotNull(i);
        assertEquals("PromptPay", i.scheme);
        assertEquals("COFFEE SHOP", i.merchant);
        assertEquals("BANGKOK", i.city);
        assertEquals("125.50", i.amountText);
        assertEquals("THB", i.currency);
        assertEquals("order 7", i.reference);
        assertEquals(QrRouter.Kind.PAYMENT, QrRouter.classify(raw));
        assertTrue(EmvQr.describe(i).contains("125.50 THB"));
    }

    @Test
    public void unknownSchemeShowsItsIdAndAnOpenAmountSaysSo() {
        String raw = code(tlv("26", tlv("00", "vn.example.pay") + tlv("01", "M123")), "704", "", "SHOP", "HANOI", null);
        EmvQr.Info i = EmvQr.parse(raw);
        assertEquals("", i.scheme);
        assertEquals("vn.example.pay", i.guid);
        assertEquals("VND", i.currency);
        String d = EmvQr.describe(i);
        assertTrue(d.contains("you enter it in the app"));
        assertTrue(d.contains("Scheme id: vn.example.pay"));
    }

    @Test
    public void vietQrStillGoesToItsOwnScreen() {
        assertEquals(QrRouter.Kind.VIETQR, QrRouter.classify(VietQr.encode("970422", "0123456789", false, 1000, "", "A")));
    }

    @Test
    public void badChecksumOrNotEmvIsRejected() {
        String raw = code(tlv("26", tlv("00", "x.y") + tlv("01", "1")), "704", "1000", "S", "C", null);
        assertNull(EmvQr.parse(raw.replace("1000", "1001")));
        assertNull(EmvQr.parse("hello"));
        assertNull(EmvQr.parse(null));
        assertEquals(QrRouter.Kind.TEXT, QrRouter.classify(raw.replace("1000", "1001")));
    }

    @Test
    public void upiLink() {
        EmvQr.Info i = EmvQr.parseUpi("upi://pay?pa=shop@okbank&pn=My%20Shop&am=10.00&cu=INR&tn=thanks");
        assertNotNull(i);
        assertEquals("shop@okbank", i.payee);
        assertEquals("My Shop", i.merchant);
        assertEquals("10.00", i.amountText);
        assertEquals("thanks", i.reference);
        assertEquals(QrRouter.Kind.PAYMENT, QrRouter.classify("upi://pay?pa=a@b"));
        assertNull(EmvQr.parseUpi("upi://pay?pn=x"));
        assertNull(EmvQr.parseUpi("https://example.com"));
    }
}
