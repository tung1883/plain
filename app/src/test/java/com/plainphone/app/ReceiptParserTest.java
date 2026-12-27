package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The screenshot texts here are made up to exercise the rules; real banks word theirs differently, so add real samples before trusting a bank. */
public class ReceiptParserTest {

    @Test
    public void vietnameseTransferWithLabels() {
        String text = "Chuy\u1ec3n kho\u1ea3n th\u00e0nh c\u00f4ng\nS\u1ed1 ti\u1ec1n\n1.250.000 VND\nNg\u01b0\u1eddi nh\u1eadn: NGUYEN VAN A\nN\u1ed9i dung: tra tien com\nM\u00e3 giao d\u1ecbch 123456789012";
        ReceiptParser.Receipt r = ReceiptParser.parse(text);
        assertNotNull(r);
        assertEquals(1_250_000, r.amount);
        assertEquals("NGUYEN VAN A", r.receiver);
        assertEquals("tra tien com", r.note);
    }

    @Test
    public void englishPaymentWithAmountOnTheLabelLine() {
        ReceiptParser.Receipt r = ReceiptParser.parse("Payment successful\nAmount: 45,000 VND\nTo: Coffee House\nMessage: latte");
        assertNotNull(r);
        assertEquals(45_000, r.amount);
        assertEquals("Coffee House", r.receiver);
        assertEquals("latte", r.note);
    }

    @Test
    public void amountWithoutALabelNeedsACurrency() {
        assertEquals(200_000, ReceiptParser.parse("Giao d\u1ecbch th\u00e0nh c\u00f4ng\n200.000\u0111\nluc 10:20").amount);
        assertNull(ReceiptParser.parse("Giao d\u1ecbch th\u00e0nh c\u00f4ng\n1234567890\nluc 10:20"));   // a long number alone is an account, not money
    }

    @Test
    public void failuresAndOtherScreensAreIgnored() {
        assertNull(ReceiptParser.parse("Chuy\u1ec3n kho\u1ea3n th\u1ea5t b\u1ea1i\nS\u1ed1 ti\u1ec1n: 500.000 VND"));
        assertNull(ReceiptParser.parse("Transfer failed. Amount: 500,000 VND"));
        assertNull(ReceiptParser.parse("Your balance is 5.000.000 VND"));          // no success words
        assertNull(ReceiptParser.parse("Transfer successful"));                    // no amount
        assertNull(ReceiptParser.parse("Transfer successful\nAmount: 500 VND"));   // too small to be real
        assertNull(ReceiptParser.parse(""));
        assertNull(ReceiptParser.parse(null));
    }

    @Test
    public void describeIsShort() {
        ReceiptParser.Receipt r = new ReceiptParser.Receipt(1000, "A", "B");
        assertEquals("Screenshot: A - B", ReceiptParser.describe(r));
        assertTrue(ReceiptParser.describe(new ReceiptParser.Receipt(1000, "x", new String(new char[200]).replace('\0', 'y'))).length() <= 80);
        assertEquals("Screenshot", ReceiptParser.describe(new ReceiptParser.Receipt(1000, "", "")));
    }

    @Test
    public void screenshotFolders() {
        assertTrue(ScreenshotScanner.isScreenshotPath("/storage/emulated/0/DCIM/Screenshots/Screenshot_1.jpg"));
        assertTrue(ScreenshotScanner.isScreenshotPath("/storage/emulated/0/Pictures/Screenshot/a.png"));
        assertFalse(ScreenshotScanner.isScreenshotPath("/storage/emulated/0/DCIM/Camera/a.jpg"));
        assertFalse(ScreenshotScanner.isScreenshotPath(null));
    }
}
