package com.plainphone.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * One viewer for images, video, audio, PDF and plain text: it opens from search and from other
 * apps. It only reads; it never edits, and it will not show files from Plain's own private
 * storage. Word and Excel files are not drawn: "Open with" hands them to another app.
 */
public class ViewerActivity extends Activity {

    private PdfRenderer pdf;
    private ParcelFileDescriptor pdfFd;
    private VideoView video;
    private Uri uri;
    private String mime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        uri = in.getData();
        if (uri == null && in.getParcelableExtra(Intent.EXTRA_STREAM) instanceof Uri) uri = in.getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri == null) { finish(); return; }
        if ("file".equals(uri.getScheme())) {
            try {
                String path = new java.io.File(uri.getPath()).getCanonicalPath();
                if (ViewerKind.privatePath(path, getApplicationInfo().dataDir)) { finish(); return; }
            } catch (java.io.IOException e) { finish(); return; }
        } else if (!"content".equals(uri.getScheme())) { finish(); return; }

        String name = displayName();
        mime = in.getType() != null ? in.getType() : getContentResolver().getType(uri);
        ViewerKind kind = ViewerKind.of(mime, name);
        View content;
        try {
            switch (kind) {
                case IMAGE: content = image(); break;
                case VIDEO: content = media(false, name); break;
                case AUDIO: content = media(true, name); break;
                case PDF: content = pdfView(); break;
                case TEXT: content = text(); break;
                default:
                    Toast.makeText(this, "Plain cannot show this kind of file. Use Open with.", Toast.LENGTH_LONG).show();
                    openWith();
                    finish();
                    return;
            }
        } catch (Exception | OutOfMemoryError e) {
            Toast.makeText(this, "Could not open this file", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        TextView with = FeatureUi.button(this, "Open with", false, this::openWith);
        UiKit.screen(this, name, content, with);
    }

    private String displayName() {
        if ("content".equals(uri.getScheme())) {
            try (android.database.Cursor c = getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                    null, null, null)) {
                if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
            } catch (RuntimeException ignored) { }
        }
        String last = uri.getLastPathSegment();
        return last == null ? "File" : last.substring(last.lastIndexOf('/') + 1);
    }

    private void openWith() {
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime == null ? "*/*" : mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(view, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(this, "No app can open this file", Toast.LENGTH_SHORT).show();
        }
    }

    // --- image -----------------------------------------------------------------------------------

    private View image() throws Exception {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int target = Math.max(dm.widthPixels, dm.heightPixels) * 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / sample > target) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap bmp;
        try (InputStream in = getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(in, null, o); }
        if (bmp == null) throw new java.io.IOException("not an image");
        ZoomImageView v = new ZoomImageView(this);
        v.setBackgroundColor(Color.BLACK);
        v.setImageBitmap(bmp);
        return v;
    }

    // --- video / audio -----------------------------------------------------------------------------

    private View media(boolean audio, String name) {
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(Color.BLACK);
        video = new VideoView(this);
        video.setVideoURI(uri);
        MediaController mc = new MediaController(this);
        mc.setAnchorView(box);
        video.setMediaController(mc);
        video.setOnPreparedListener(p -> { video.start(); mc.show(0); });
        video.setOnErrorListener((p, w, e) -> {
            Toast.makeText(this, "Could not play this file", Toast.LENGTH_LONG).show();
            return true;
        });
        box.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        if (audio) {
            TextView t = FeatureUi.text(this, name, 18, Color.WHITE);
            t.setGravity(Gravity.CENTER);
            box.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        }
        return box;
    }

    // --- PDF ----------------------------------------------------------------------------------------------

    private View pdfView() throws Exception {
        pdfFd = getContentResolver().openFileDescriptor(uri, "r");
        if (pdfFd == null) throw new java.io.IOException("cannot open");
        pdf = new PdfRenderer(pdfFd);
        final int width = getResources().getDisplayMetrics().widthPixels;
        ListView list = new ListView(this);
        list.setBackgroundColor(0xFF202020);
        list.setDivider(new android.graphics.drawable.ColorDrawable(0xFF202020));
        list.setDividerHeight(UiKit.dp(this, 6));
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return pdf.getPageCount(); }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                ImageView v = old instanceof ImageView ? (ImageView) old : new ImageView(ViewerActivity.this);
                v.setAdjustViewBounds(true);
                v.setBackgroundColor(Color.WHITE);
                try (PdfRenderer.Page page = pdf.openPage(i)) {
                    int h = Math.max(1, Math.round(width * (page.getHeight() / (float) page.getWidth())));
                    Bitmap bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    v.setImageBitmap(bmp);
                } catch (RuntimeException e) {
                    v.setImageDrawable(null);
                }
                v.setLayoutParams(new ListView.LayoutParams(-1, -2));
                return v;
            }
        });
        return list;
    }

    // --- text --------------------------------------------------------------------------------------------------

    private View text() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean cut = false;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 1_000_000) { cut = true; break; }
            }
        }
        TextView t = FeatureUi.text(this, out.toString("UTF-8") + (cut ? "\n\n[Only the first megabyte is shown]" : ""), 14, Skin.cur().ink);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 14), UiKit.dp(this, 20));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        return s;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (video != null && video.isPlaying()) video.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (pdf != null) pdf.close(); if (pdfFd != null) pdfFd.close(); } catch (Exception ignored) { }
    }
}
