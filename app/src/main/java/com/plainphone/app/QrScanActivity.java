package com.plainphone.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Looks for a QR code with the back camera (or in a chosen photo) and leaves its text in
 * {@link #pending} for the screen that asked. Used by the authenticator and the payment QR reader.
 * Nothing leaves the phone; the camera permission is the one Plain already asks for.
 */
@SuppressWarnings("deprecation")   // android.hardware.Camera: small, and needs no extra library
public class QrScanActivity extends Activity implements TextureView.SurfaceTextureListener {

    static final String EXTRA_HINT = "hint";
    private static final int PICK = 41;
    private static final int PERM = 42;

    /** The text of the last code read, or null. The asker takes it and clears it. */
    static volatile String pending;

    /** Who asked, so two open windows do not take each other's code. */
    static volatile String pendingTag;

    static String take(String tag) {
        String p = pending;
        if (p == null || !tag.equals(pendingTag)) return null;
        pending = null;
        pendingTag = null;
        return p;
    }

    static void start(Context c, String tag, String hint) {
        c.startActivity(new Intent(c, QrScanActivity.class).putExtra("tag", tag).putExtra(EXTRA_HINT, hint));
    }

    private TextureView preview;
    private Camera camera;
    private HandlerThread thread;
    private Handler worker;
    private final AtomicBoolean busy = new AtomicBoolean();
    private final AtomicBoolean done = new AtomicBoolean();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        TextView hint = label(getIntent().getStringExtra(EXTRA_HINT) != null
                ? getIntent().getStringExtra(EXTRA_HINT) : "Point the camera at a QR code");
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hp.topMargin = UiKit.dp(this, 36);
        root.addView(hint, hp);

        TextView photo = label("From a photo");
        photo.setOnClickListener(v -> pickPhoto());
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        pp.leftMargin = UiKit.dp(this, 20);
        pp.bottomMargin = UiKit.dp(this, 32);
        root.addView(photo, pp);

        TextView cancel = label("Cancel");
        cancel.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        cp.rightMargin = UiKit.dp(this, 20);
        cp.bottomMargin = UiKit.dp(this, 32);
        root.addView(cancel, cp);
        setContentView(root);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, PERM);
        }
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(15);
        t.setTypeface(Fonts.current(this));
        t.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 14), UiKit.dp(this, 10));
        t.setBackground(UiKit.rounded(this, 0xAA000000, 0x55FFFFFF, 1f, 10));
        return t;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != PERM) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            if (preview.isAvailable()) startCamera(preview.getSurfaceTexture());
        } else {
            Toast.makeText(this, "Camera not allowed. You can still pick a photo.", Toast.LENGTH_LONG).show();
        }
    }

    // --- camera ------------------------------------------------------------------

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { startCamera(s); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { stopCamera(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}

    private void startCamera(SurfaceTexture surface) {
        if (camera != null || surface == null
                || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            int id = backCamera();
            camera = Camera.open(id);
            Camera.Parameters p = camera.getParameters();
            Camera.Size best = null;
            for (Camera.Size s : p.getSupportedPreviewSizes()) {
                if (s.width > 1280 || s.height > 960) continue;
                if (best == null || s.width * s.height > best.width * best.height) best = s;
            }
            if (best != null) p.setPreviewSize(best.width, best.height);
            List<String> modes = p.getSupportedFocusModes();
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            }
            camera.setParameters(p);
            camera.setDisplayOrientation(displayRotation(id));
            camera.setPreviewTexture(surface);
            thread = new HandlerThread("qr-decode");
            thread.start();
            worker = new Handler(thread.getLooper());
            final int w = camera.getParameters().getPreviewSize().width;
            final int h = camera.getParameters().getPreviewSize().height;
            camera.setPreviewCallback((data, cam) -> {
                if (done.get() || !busy.compareAndSet(false, true)) return;
                worker.post(() -> {
                    String text = null;
                    try { text = QrCodec.decodeFrame(data, w, h); } finally { busy.set(false); }
                    if (text != null) finishWith(text);
                });
            });
            camera.startPreview();
        } catch (Exception e) {
            Toast.makeText(this, "Could not open the camera. You can still pick a photo.", Toast.LENGTH_LONG).show();
            stopCamera();
        }
    }

    private static int backCamera() {
        Camera.CameraInfo info = new Camera.CameraInfo();
        for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) return i;
        }
        return 0;
    }

    private int displayRotation(int id) {
        Camera.CameraInfo info = new Camera.CameraInfo();
        Camera.getCameraInfo(id, info);
        int deg = 0;
        switch (getWindowManager().getDefaultDisplay().getRotation()) {
            case Surface.ROTATION_90: deg = 90; break;
            case Surface.ROTATION_180: deg = 180; break;
            case Surface.ROTATION_270: deg = 270; break;
            default: break;
        }
        return (info.orientation - deg + 360) % 360;
    }

    private void stopCamera() {
        Camera c = camera;
        camera = null;
        if (c != null) {
            try { c.setPreviewCallback(null); c.stopPreview(); } catch (Exception ignored) { }
            c.release();
        }
        if (thread != null) { thread.quitSafely(); thread = null; }
    }

    @Override protected void onPause() { super.onPause(); stopCamera(); }

    @Override
    protected void onResume() {
        super.onResume();
        if (preview != null && preview.isAvailable()) startCamera(preview.getSurfaceTexture());
    }

    static final String GENERAL = "general";

    private void finishWith(String text) {
        if (!done.compareAndSet(false, true)) return;
        String tag = getIntent().getStringExtra("tag");
        if (tag == null || GENERAL.equals(tag)) {   // opened from search with no asker: act on what it reads
            new Handler(Looper.getMainLooper()).post(() -> {
                stopCamera();
                QrActions.handle(this, text, this::finish);
            });
            return;
        }
        pending = text;
        pendingTag = getIntent().getStringExtra("tag");
        new Handler(Looper.getMainLooper()).post(() -> {
            setResult(RESULT_OK);
            finish();
        });
    }

    // --- photo ---------------------------------------------------------------------

    private void pickPhoto() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE), PICK);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "No photo picker found", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            String text = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                byte[] bytes = readAll(in);
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                int sample = 1;
                while (Math.max(o.outWidth, o.outHeight) / sample > 2000) sample *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = sample;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                if (bmp != null) {
                    int[] px = new int[bmp.getWidth() * bmp.getHeight()];
                    bmp.getPixels(px, 0, bmp.getWidth(), 0, 0, bmp.getWidth(), bmp.getHeight());
                    text = QrCodec.decodePixels(px, bmp.getWidth(), bmp.getHeight());
                    bmp.recycle();
                }
            } catch (Exception ignored) { }
            final String found = text;
            runOnUiThread(() -> {
                if (found != null) finishWith(found);
                else Toast.makeText(this, "No QR code found in that photo", Toast.LENGTH_SHORT).show();
            });
        }).start();
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    @Override protected void onDestroy() { super.onDestroy(); stopCamera(); }
}
