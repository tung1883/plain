package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class QrRouterTest {

    @Test
    public void classifiesWhatIsScanned() {
        assertEquals(QrRouter.Kind.AUTH, QrRouter.classify("otpauth://totp/GitHub:me?secret=JBSWY3DPEHPK3PXP"));
        assertEquals(QrRouter.Kind.AUTH_EXPORT, QrRouter.classify("otpauth-migration://offline?data=abc"));
        assertEquals(QrRouter.Kind.VIETQR, QrRouter.classify(VietQr.encode("970422", "0123456789", false, 50000, "lunch", "A")));
        assertEquals(QrRouter.Kind.WIFI, QrRouter.classify("WIFI:T:WPA;S:Home;P:secret;;"));
        assertEquals(QrRouter.Kind.URL, QrRouter.classify("https://example.com/a?b=1"));
        assertEquals(QrRouter.Kind.URL, QrRouter.classify("HTTP://EXAMPLE.COM"));
        assertEquals(QrRouter.Kind.PHONE, QrRouter.classify("tel:+84912345678"));
        assertEquals(QrRouter.Kind.SMS, QrRouter.classify("SMSTO:0912:hello"));
        assertEquals(QrRouter.Kind.EMAIL, QrRouter.classify("mailto:a@b.com"));
        assertEquals(QrRouter.Kind.GEO, QrRouter.classify("geo:21.03,105.85"));
        assertEquals(QrRouter.Kind.CONTACT, QrRouter.classify("BEGIN:VCARD\nFN:A\nEND:VCARD"));
        assertEquals(QrRouter.Kind.TEXT, QrRouter.classify("just some words"));
        assertEquals(QrRouter.Kind.TEXT, QrRouter.classify("https://example.com has a space"));
        assertEquals(QrRouter.Kind.TEXT, QrRouter.classify(null));
    }

    @Test
    public void aBrokenPaymentCodeIsNotTakenForOne() {
        String good = VietQr.encode("970422", "0123456789", false, 50000, "x", "A");
        assertEquals(QrRouter.Kind.TEXT, QrRouter.classify(good.replace("50000", "50001")));
    }

    @Test
    public void wifiFieldsWithEscapes() {
        QrRouter.Wifi w = QrRouter.parseWifi("WIFI:T:WPA;S:My\\;Net;P:pa\\:ss\\\\w;H:true;;");
        assertNotNull(w);
        assertEquals("My;Net", w.ssid);
        assertEquals("pa:ss\\w", w.password);
        assertEquals("WPA", w.security);
        assertTrue(w.hidden);
        assertNull(QrRouter.parseWifi("WIFI:T:WPA;;"));
        assertNull(QrRouter.parseWifi("hello"));
        assertFalse(QrRouter.parseWifi("WIFI:S:open;;").hidden);
    }

    @Test
    public void contactCard() {
        QrRouter.Contact c = QrRouter.parseContact("BEGIN:VCARD\nVERSION:3.0\nN:Nguyen;Van A;;;\nTEL;TYPE=CELL:+84 912 345 678\nEMAIL:a@b.com\nORG:Acme;Sales\nEND:VCARD");
        assertEquals("Van A Nguyen", c.name);
        assertEquals("+84 912 345 678", c.phone);
        assertEquals("a@b.com", c.email);
        assertEquals("Acme Sales", c.org);
        assertEquals("Best Name", QrRouter.parseContact("FN:Best Name\nN:X;Y").name);
    }

    @Test
    public void hostAndNumber() {
        assertEquals("evil-bank.example.com", QrRouter.hostOf("https://evil-bank.example.com/login?x=1"));
        assertEquals("+84912345678", QrRouter.numberOf("tel:+84912345678"));
        assertEquals("0912", QrRouter.numberOf("sms:0912?body=hi"));
        assertEquals("0912", QrRouter.numberOf("SMSTO:0912:hello".replace("SMSTO:0912:hello", "smsto:0912;x")));
    }
}
