package com.cadeau.bd;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private LinearLayout libraryLayout;
    private FrameLayout readerLayout;
    private ZoomImageView imageView;
    private TextView pageInfo;
    private TextView bookTitleHeader;
    private PdfRenderer pdfRenderer;
    private PdfRenderer.Page currentPage;
    private ParcelFileDescriptor fileDescriptor;
    private int pageIndex = 0;
    private final Map<String, Bitmap> thumbnailCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0F1115"));

        // --- ÉCRAN 1 : BIBLIOTHÈQUE ---
        libraryLayout = new LinearLayout(this);
        libraryLayout.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(48, 64, 48, 36);
        header.setBackgroundColor(Color.parseColor("#181B22"));

        TextView appTitle = new TextView(this);
        appTitle.setText("Garage Isidore");
        appTitle.setTextColor(Color.WHITE);
        appTitle.setTextSize(26);
        appTitle.setTypeface(null, Typeface.BOLD);

        TextView subtitle = new TextView(this);
        subtitle.setText("L'intégrale (15 tomes) • Cadeau personnalisé");
        subtitle.setTextColor(Color.parseColor("#9CA3AF"));
        subtitle.setTextSize(14);
        subtitle.setPadding(0, 8, 0, 0);

        header.addView(appTitle);
        header.addView(subtitle);
        libraryLayout.addView(header);

        ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(24);
        listView.setPadding(36, 32, 36, 48);
        listView.setClipToPadding(false);
        libraryLayout.addView(listView, new LinearLayout.LayoutParams(-1, -1));

        // --- ÉCRAN 2 : LISEUSE ZOOMABLE ---
        readerLayout = new FrameLayout(this);
        readerLayout.setVisibility(View.GONE);
        readerLayout.setBackgroundColor(Color.BLACK);

        imageView = new ZoomImageView(this);
        readerLayout.addView(imageView, new FrameLayout.LayoutParams(-1, -1));

        // Barre du haut (Titre + Fermer)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(32, 36, 32, 24);
        topBar.setBackgroundColor(Color.parseColor("#B3000000"));

        Button btnClose = new Button(this);
        btnClose.setText("✕  Bibliothèque");
        btnClose.setTextColor(Color.WHITE);
        btnClose.setBackgroundColor(Color.TRANSPARENT);
        btnClose.setOnClickListener(v -> closePdf());

        bookTitleHeader = new TextView(this);
        bookTitleHeader.setTextColor(Color.parseColor("#E5E7EB"));
        bookTitleHeader.setTextSize(15);
        bookTitleHeader.setTypeface(null, Typeface.BOLD);
        bookTitleHeader.setPadding(24, 0, 0, 0);

        topBar.addView(btnClose);
        topBar.addView(bookTitleHeader);
        readerLayout.addView(topBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // Barre du bas (Navigation pages)
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(24, 20, 24, 28);
        bottomBar.setBackgroundColor(Color.parseColor("#B3000000"));

        Button btnPrev = new Button(this);
        btnPrev.setText("◀  Précédent");
        btnPrev.setTextColor(Color.WHITE);
        btnPrev.setBackgroundColor(Color.TRANSPARENT);

        pageInfo = new TextView(this);
        pageInfo.setTextColor(Color.WHITE);
        pageInfo.setTextSize(15);
        pageInfo.setTypeface(null, Typeface.BOLD);
        pageInfo.setPadding(40, 0, 40, 0);

        Button btnNext = new Button(this);
        btnNext.setText("Suivant  ▶");
        btnNext.setTextColor(Color.WHITE);
        btnNext.setBackgroundColor(Color.TRANSPARENT);

        bottomBar.addView(btnPrev);
        bottomBar.addView(pageInfo);
        bottomBar.addView(btnNext);
        readerLayout.addView(bottomBar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        root.addView(libraryLayout);
        root.addView(readerLayout);
        setContentView(root);

        List<String> pdfFiles = new ArrayList<>();
        try {
            String[] assets = getAssets().list("");
            if (assets != null) {
                for (String file : assets) {
                    if (file.toLowerCase().endsWith(".pdf")) pdfFiles.add(file);
                }
                Collections.sort(pdfFiles);
            }
        } catch (Exception e) { e.printStackTrace(); }

        listView.setAdapter(new ComicAdapter(pdfFiles));
        listView.setOnItemClickListener((parent, view, position, id) -> openPdf(pdfFiles.get(position)));
        btnPrev.setOnClickListener(v -> showPage(pageIndex - 1));
        btnNext.setOnClickListener(v -> showPage(pageIndex + 1));

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (readerLayout.getVisibility() == View.VISIBLE) {
                    closePdf();
                } else {
                    finish();
                }
            }
        });
    }

    private class ComicAdapter extends BaseAdapter {
        private final List<String> files;
        ComicAdapter(List<String> files) { this.files = files; }
        @Override public int getCount() { return files.size(); }
        @Override public Object getItem(int i) { return files.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            String fileName = files.get(position);
            String cleanName = fileName.replace(".pdf", "").replace("_", " ");

            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(24, 24, 28, 24);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#1C2029"));
            bg.setCornerRadius(28f);
            card.setBackground(bg);

            ImageView cover = new ImageView(MainActivity.this);
            cover.setLayoutParams(new LinearLayout.LayoutParams(150, 205));
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setBackgroundColor(Color.parseColor("#2A2F3D"));
            loadCoverThumbnail(fileName, cover);

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(32, 0, 16, 0);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

            TextView title = new TextView(MainActivity.this);
            title.setText(cleanName);
            title.setTextColor(Color.WHITE);
            title.setTextSize(17);
            title.setTypeface(null, Typeface.BOLD);

            TextView badge = new TextView(MainActivity.this);
            badge.setText("Toucher pour lire  →");
            badge.setTextColor(Color.parseColor("#60A5FA"));
            badge.setTextSize(13);
            badge.setPadding(0, 12, 0, 0);

            info.addView(title);
            info.addView(badge);
            card.addView(cover);
            card.addView(info);
            return card;
        }
    }

    private void loadCoverThumbnail(String assetName, ImageView target) {
        if (thumbnailCache.containsKey(assetName)) {
            target.setImageBitmap(thumbnailCache.get(assetName));
            return;
        }
        new Thread(() -> {
            try {
                File temp = new File(getCacheDir(), "thumb_" + assetName.hashCode() + ".pdf");
                if (!temp.exists()) {
                    try (InputStream is = getAssets().open(assetName);
                         FileOutputStream fos = new FileOutputStream(temp)) {
                        byte[] buf = new byte[8192];
                        int r;
                        while ((r = is.read(buf)) != -1) fos.write(buf, 0, r);
                    }
                }
                ParcelFileDescriptor pfd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY);
                PdfRenderer renderer = new PdfRenderer(pfd);
                PdfRenderer.Page page = renderer.openPage(0);
                Bitmap bmp = Bitmap.createBitmap(180, 245, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
page.close();
renderer.close();
pfd.close();
thumbnailCache.put(assetName, bmp);
runOnUiThread(() -> target.setImageBitmap(bmp));
} catch (Exception e) { e.printStackTrace(); }
}).start();
}
private void openPdf(String assetName) {
try {
closePdf();
bookTitleHeader.setText(assetName.replace(".pdf", "").replace("_", " "));
File tempFile = new File(getCacheDir(), "current_comic.pdf");
try (InputStream is = getAssets().open(assetName);
FileOutputStream fos = new FileOutputStream(tempFile)) {
byte[] buffer = new byte[8192];
int read;
while ((read = is.read(buffer)) != -1) fos.write(buffer, 0, read);
}
fileDescriptor = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY);
pdfRenderer = new PdfRenderer(fileDescriptor);
libraryLayout.setVisibility(View.GONE);
readerLayout.setVisibility(View.VISIBLE);
showPage(0);
} catch (Exception e) { e.printStackTrace(); }
}
private void showPage(int index) {
if (pdfRenderer == null || index < 0 || index >= pdfRenderer.getPageCount()) return;
if (currentPage != null) currentPage.close();
pageIndex = index;
currentPage = pdfRenderer.openPage(pageIndex);
// Rendu HD (x2) pour garder une image nette lors du zoom
int width = getResources().getDisplayMetrics().widthPixels * 2;
int height = (int) ((float) width / currentPage.getWidth() * currentPage.getHeight());
Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
bitmap.eraseColor(Color.WHITE);
currentPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
imageView.setImageBitmap(bitmap);
imageView.resetZoom();
pageInfo.setText((pageIndex + 1) + " / " + pdfRenderer.getPageCount());
}
private void closePdf() {
try {
if (currentPage != null) { currentPage.close(); currentPage = null; }
if (pdfRenderer != null) { pdfRenderer.close(); pdfRenderer = null; }
if (fileDescriptor != null) { fileDescriptor.close(); fileDescriptor = null; }
} catch (Exception e) { e.printStackTrace(); }
readerLayout.setVisibility(View.GONE);
libraryLayout.setVisibility(View.VISIBLE);
}
// Vue personnalisée gérant le Pinch-to-Zoom, le déplacement et le Double-Tap
public static class ZoomImageView extends androidx.appcompat.widget.AppCompatImageView {
private final Matrix matrix = new Matrix();
private float currentScale = 1f;
private final ScaleGestureDetector scaleDetector;
private final GestureDetector gestureDetector;
private final PointF lastTouch = new PointF();
private boolean isDragging = false;
public ZoomImageView(Context context) {
super(context);
setScaleType(ScaleType.MATRIX);
scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
@Override
public boolean onScale(ScaleGestureDetector detector) {
float factor = detector.getScaleFactor();
float nextScale = currentScale * factor;
if (nextScale >= 1f && nextScale <= 5f) {
currentScale = nextScale;
matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
setImageMatrix(matrix);
}
return true;
}
});
gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
@Override
public boolean onDoubleTap(MotionEvent e) {
resetZoom();
return true;
}
});
}
@Override
protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
super.onLayout(changed, left, top, right, bottom);
if (changed) resetZoom();
}
public void resetZoom() {
if (getDrawable() == null || getWidth() == 0 || getHeight() == 0) return;
matrix.reset();
float dw = getDrawable().getIntrinsicWidth();
float dh = getDrawable().getIntrinsicHeight();
float vw = getWidth();
float vh = getHeight();
float scale = Math.min(vw / dw, vh / dh);
float dx = (vw - dw * scale) / 2f;
float dy = (vh - dh * scale) / 2f;
matrix.postScale(scale, scale);
matrix.postTranslate(dx, dy);
setImageMatrix(matrix);
currentScale = 1f;
}
@Override
public boolean onTouchEvent(MotionEvent event) {
scaleDetector.onTouchEvent(event);
gestureDetector.onTouchEvent(event);
switch (event.getActionMasked()) {
case MotionEvent.ACTION_DOWN:
lastTouch.set(event.getX(), event.getY());
isDragging = true;
break;
case MotionEvent.ACTION_MOVE:
if (isDragging && !scaleDetector.isInProgress() && currentScale > 1.05f) {
matrix.postTranslate(event.getX() - lastTouch.x, event.getY() - lastTouch.y);
setImageMatrix(matrix);
lastTouch.set(event.getX(), event.getY());
}
break;
case MotionEvent.ACTION_UP:
case MotionEvent.ACTION_CANCEL:
isDragging = false;
break;
}
return true;
}
}
}
