package com.plainphone.app;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.EncodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/** Reads and draws QR codes with ZXing core (pure Java), so it can be tested without a device. */
final class QrCodec {

    private QrCodec() {}

    private static Map<DecodeHintType, Object> hints() {
        Map<DecodeHintType, Object> h = new EnumMap<>(DecodeHintType.class);
        h.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        h.put(DecodeHintType.POSSIBLE_FORMATS, java.util.Collections.singletonList(BarcodeFormat.QR_CODE));
        return h;
    }

    private static String decode(LuminanceSource source) {
        try {
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)), hints()).getText();
        } catch (NotFoundException e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** ARGB pixels (a decoded photo). Returns the text, or null if there is no readable code. */
    static String decodePixels(int[] argb, int width, int height) {
        return decode(new RGBLuminanceSource(width, height, argb));
    }

    /** An NV21 / YUV420 camera frame: the first width*height bytes are brightness. */
    static String decodeFrame(byte[] yuv, int width, int height) {
        return decode(new PlanarYUVLuminanceSource(yuv, width, height, 0, 0, width, height, false));
    }

    /** The modules of a QR code for {@code text}: true is dark. Includes a 2-module quiet zone. */
    static boolean[][] encode(String text, ErrorCorrectionLevel level) {
        try {
            Map<EncodeHintType, Object> h = new EnumMap<>(EncodeHintType.class);
            h.put(EncodeHintType.ERROR_CORRECTION, level);
            h.put(EncodeHintType.MARGIN, 2);
            h.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, h);
            boolean[][] out = new boolean[m.getHeight()][m.getWidth()];
            for (int y = 0; y < m.getHeight(); y++) for (int x = 0; x < m.getWidth(); x++) out[y][x] = m.get(x, y);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    static boolean[][] encode(String text) {
        return encode(text, ErrorCorrectionLevel.M);
    }

    /** ARGB pixels of the code, each module {@code scale} pixels wide. */
    static int[] toPixels(boolean[][] modules, int scale, int dark, int light) {
        int n = modules.length * scale;
        int[] px = new int[n * n];
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) px[y * n + x] = modules[y / scale][x / scale] ? dark : light;
        return px;
    }
}
