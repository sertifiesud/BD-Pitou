package com.cadeau.bd;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {
    private LinearLayout libraryLayout;
    private FrameLayout readerLayout;
    private ZoomImageView imageView;
    private TextView pageInfo;
    private TextView bookTitleHeader;
    private Button btnFitMode;
    private ListView listView;
    private ComicAdapter adapter;

    private PdfRenderer pdfRenderer;
    private PdfRenderer.Page currentPage;
    private ParcelFileDescriptor fileDescriptor;
    private String currentAssetName = "";
    private int pageIndex = 0;
    private boolean fitWidthMode = false;

    private SharedPreferences prefs;
    private final Map<String, Bitmap> thumbnailCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("BD_Pitou_Prefs", MODE_PRIVATE);
        fitWidthMode = prefs.getBoolean("fit_width_mode", false);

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
        subtitle.setText("L'intégrale (15 tomes) • Joyeux Noël Pitou");
        subtitle.setTextColor(Color.parseColor("#60A5FA"));
        subtitle.setTextSize(15);
        subtitle.setTypeface(null, Typeface.BOLD);
        subtitle.setPadding(0, 10, 0, 0);

        header.addView(appTitle);
        header.addView(subtitle);
        libraryLayout.addView(header);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(24);
        listView.setPadding(36, 32, 36, 48);
        listView.setClipToPadding(false);
        libraryLayout.addView(listView, new LinearLayout.LayoutParams(-1, -1));

        // --- ÉCRAN 2 : LISEUSE ---
        readerLayout = new FrameLayout(this);
        readerLayout.setVisibility(View.GONE);
        readerLayout.setBackgroundColor(Color.BLACK);

        imageView = new ZoomImageView(this);
        imageView.setFitWidthMode(fitWidthMode);
        imageView.setOnSwipeListener(new ZoomImageView.OnSwipeListener() {
            @Override public void onSwipeLeft() { showPage(pageIndex + 1); }
            @Override public void onSwipeRight() { showPage(pageIndex - 1); }
        });
        readerLayout.addView(imageView, new FrameLayout.LayoutParams(-1, -1));

        // Barre du haut
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(20, 28, 24, 20);
        topBar.setBackgroundColor(Color.parseColor("#B3000000"));

        Button btnClose = new Button(this);
        btnClose.setText("✕  Retour");
        btnClose.setTextColor(Color.WHITE);
        btnClose.setBackgroundColor(Color.TRANSPARENT);
        btnClose.setOnClickListener(v -> closePdf());

        bookTitleHeader = new TextView(this);
        bookTitleHeader.setTextColor(Color.parseColor("#E5E7EB"));
        bookTitleHeader.setTextSize(14);
        bookTitleHeader.setTypeface(null, Typeface.BOLD);
        bookTitleHeader.setPadding(16, 0, 16, 0);
        bookTitleHeader.setSingleLine(true);
        bookTitleHeader.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));

        btnFitMode = new Button(this);
        btnFitMode.setTextColor(Color.parseColor("#60A5FA"));
        btnFitMode.setTextSize(13);
        btnFitMode.setTypeface(null, Typeface.BOLD);
        GradientDrawable modeBg = new GradientDrawable();
        modeBg.setColor(Color.parseColor("#263042"));
        modeBg.setCornerRadius(20f);
        btnFitMode.setBackground(modeBg);
        btnFitMode.setPadding(24, 8, 24, 8);
        updateFitButtonLabel();

        btnFitMode.setOnClickListener(v -> {
            fitWidthMode = !fitWidthMode;
            prefs.edit().putBoolean("fit_width_mode", fitWidthMode).apply();
            updateFitButtonLabel();
            imageView.setFitWidthMode(fitWidthMode);
            imageView.resetZoom();
        });

        topBar.addView(btnClose);
        topBar.addView(bookTitleHeader);
        topBar.addView(btnFitMode);
        readerLayout.addView(topBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // Barre du bas (Boutons Précédent / Compteur / Suivant)
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(20, 8, 20, 8);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.parseColor("#CC181B22"));
        pillBg.setCornerRadius(50f);
        bottomBar.setBackground(pillBg);

        Button btnPrev = new Button(this);
        btnPrev.setText("◀");
        btnPrev.setTextColor(Color.WHITE);
        btnPrev.setTextSize(16);
        btnPrev.setBackgroundColor(Color.TRANSPARENT);
        btnPrev.setOnClickListener(v -> showPage(pageIndex - 1));

        pageInfo = new TextView(this);
        pageInfo.setTextColor(Color.WHITE);
        pageInfo.setTextSize(14);
        pageInfo.setTypeface(null, Typeface.BOLD);
        pageInfo.setPadding(24, 0, 24, 0);

        Button btnNext = new Button(this);
        btnNext.setText("▶");
        btnNext.setTextColor(Color.WHITE);
        btnNext.setTextSize(16);
        btnNext.setBackgroundColor(Color.TRANSPARENT);
        btnNext.setOnClickListener(v -> showPage(pageIndex + 1));

        bottomBar.addView(btnPrev);
        bottomBar.addView(pageInfo);
        bottomBar.addView(btnNext);

        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottomParams.bottomMargin = 28;
        readerLayout.addView(bottomBar, bottomParams);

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

        adapter = new ComicAdapter(pdfFiles);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> openPdf(pdfFiles.get(position)));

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

    private void updateFitButtonLabel() {
        btnFitMode.setText(fitWidthMode ? "↔ Largeur" : "⤢ Page");
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (readerLayout.getVisibility() == View.VISIBLE && pdfRenderer != null) {
            imageView.post(() -> imageView.resetZoom());
        }
    }

    private String[] parseComicTitle(String fileName) {
        String base = fileName.replaceAll("(?i)\\.pdf$", "").replace("_", " ").trim();
        Matcher m = Pattern.compile("(?i)(Tome\\s*\\d+)\\s*[-–:]?\\s*(.*)").matcher(base);
        if (m.find()) {
            String tomePart = m.group(1).trim();
            tomePart = tomePart.substring(0, 1).toUpperCase() + tomePart.substring(1).toLowerCase();
            String titlePart = m.group(2).trim();
            return new String[]{"Garage Isidore • " + tomePart, titlePart};
        }
        return new String[]{"Garage Isidore", base};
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
String[] parsed = parseComicTitle(fileName);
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
TextView line1 = new TextView(MainActivity.this);
line1.setText(parsed[0]);
line1.setTextColor(Color.WHITE);
line1.setTextSize(17);
line1.setTypeface(null, Typeface.BOLD);
info.addView(line1);
if (!parsed[1].isEmpty()) {
TextView line2 = new TextView(MainActivity.this);
line2.setText(parsed[1]);
line2.setTextColor(Color.parseColor("#93C5FD"));
line2.setTextSize(15);
line2.setPadding(0, 8, 0, 0);
info.addView(line2);
}
int savedPage = prefs.getInt("page_" + fileName, 0);
int totalPages = prefs.getInt("total_" + fileName, 0);
if (savedPage > 0 && totalPages > 0) {
TextView progress = new TextView(MainActivity.this);
if (savedPage >= totalPages - 1) {
progress.setText("✓ Terminé");
progress.setTextColor(Color.parseColor("#34D399"));
} else {
progress.setText("En cours : page " + (savedPage + 1) + " / " + totalPages);
progress.setTextColor(Color.parseColor("#9CA3AF"));
}
progress.setTextSize(12);
progress.setPadding(0, 12, 0, 0);
info.addView(progress);
}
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
currentAssetName = assetName;
String[] parsed = parseComicTitle(assetName);
bookTitleHeader.setText(parsed[1].isEmpty() ? parsed[0] : parsed[0] + " - " + parsed[1]);
File tempFile = new File(getCacheDir(), "current_comic.pdf");
try (InputStream is = getAssets().open(assetName);
FileOutputStream fos = new FileOutputStream(tempFile)) {
byte[] buffer = new byte[8192];
int read;
while ((read = is.read(buffer)) != -1) fos.write(buffer, 0, read);
}
fileDescriptor = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY);
pdfRenderer = new PdfRenderer(fileDescriptor);
int total = pdfRenderer.getPageCount();
prefs.edit().putInt("total_" + assetName, total).apply();
int savedPage = prefs.getInt("page_" + assetName, 0);
if (savedPage < 0 || savedPage >= total) savedPage = 0;
libraryLayout.setVisibility(View.GONE);
readerLayout.setVisibility(View.VISIBLE);
showPage(savedPage);
} catch (Exception e) { e.printStackTrace(); }
}
private void showPage(int index) {
if (pdfRenderer == null || index < 0 || index >= pdfRenderer.getPageCount()) return;
if (currentPage != null) currentPage.close();
pageIndex = index;
currentPage = pdfRenderer.openPage(pageIndex);
int screenW = getResources().getDisplayMetrics().widthPixels;
int screenH = getResources().getDisplayMetrics().heightPixels;
int baseSize = Math.max(screenW, screenH);
int width = Math.min(baseSize * 2, 2600);
int height = (int) ((float) width / currentPage.getWidth() * currentPage.getHeight());
Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
bitmap.eraseColor(Color.WHITE);
currentPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
imageView.setImageBitmap(bitmap);
imageView.resetZoom();
int total = pdfRenderer.getPageCount();
pageInfo.setText((pageIndex + 1) + " / " + total);
if (!currentAssetName.isEmpty()) {
prefs.edit().putInt("page_" + currentAssetName, pageIndex).putInt("total_" + currentAssetName, total).apply();
}
}
private void closePdf() {
try {
if (currentPage != null) { currentPage.close(); currentPage = null; }
if (pdfRenderer != null) { pdfRenderer.close(); pdfRenderer = null; }
if (fileDescriptor != null) { fileDescriptor.close(); fileDescriptor = null; }
} catch (Exception e) { e.printStackTrace(); }
readerLayout.setVisibility(View.GONE);
libraryLayout.setVisibility(View.VISIBLE);
if (adapter != null) adapter.notifyDataSetChanged();
}
public static class ZoomImageView extends androidx.appcompat.widget.AppCompatImageView {
public interface OnSwipeListener {
void onSwipeLeft();
void onSwipeRight();
}
private final Matrix matrix = new Matrix();
private float baseScale = 1f;
private float currentZoom = 1f;
private boolean fitWidthMode = false;
private final ScaleGestureDetector scaleDetector;
private final GestureDetector gestureDetector;
private final PointF lastTouch = new PointF();
private int activePointerId = MotionEvent.INVALID_POINTER_ID;
private boolean wasScaling = false;
private OnSwipeListener swipeListener;
public void setOnSwipeListener(OnSwipeListener listener) {
this.swipeListener = listener;
}
public void setFitWidthMode(boolean fitWidth) {
this.fitWidthMode = fitWidth;
}
public ZoomImageView(Context context) {
super(context);
setScaleType(ScaleType.MATRIX);
scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
@Override
public boolean onScaleBegin(ScaleGestureDetector detector) {
wasScaling = true;
return true;
}
@Override
public boolean onScale(ScaleGestureDetector detector) {
float factor = detector.getScaleFactor();
float nextZoom = currentZoom * factor;
if (nextZoom < 1f) {
factor = 1f / currentZoom;
nextZoom = 1f;
} else if (nextZoom > 5f) {
factor = 5f / currentZoom;
nextZoom = 5f;
}
currentZoom = nextZoom;
matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
constrainTranslation();
setImageMatrix(matrix);
return true;
}
});
gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
@Override
public boolean onDoubleTap(MotionEvent e) {
resetZoom();
return true;
}
@Override
public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
if (!wasScaling && currentZoom <= 1.05f && swipeListener != null && e1 != null && e2 != null) {
float diffX = e2.getX() - e1.getX();
float diffY = e2.getY() - e1.getY();
if (Math.abs(diffX) > Math.abs(diffY) && Math.abs(diffX) > 100 && Math.abs(velocityX) > 100) {
if (diffX < 0) swipeListener.onSwipeLeft();
else swipeListener.onSwipeRight();
return true;
}
}
return false;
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
if (fitWidthMode) {
baseScale = vw / dw;
matrix.postScale(baseScale, baseScale);
float scaledH = dh * baseScale;
float dy = scaledH < vh ? (vh - scaledH) / 2f : 0f;
matrix.postTranslate(0f, dy);
} else {
baseScale = Math.min(vw / dw, vh / dh);
float dx = (vw - dw * baseScale) / 2f;
float dy = (vh - dh * baseScale) / 2f;
matrix.postScale(baseScale, baseScale);
matrix.postTranslate(dx, dy);
}
setImageMatrix(matrix);
currentZoom = 1f;
}
private void constrainTranslation() {
if (getDrawable() == null) return;
RectF rect = new RectF(0, 0, getDrawable().getIntrinsicWidth(), getDrawable().getIntrinsicHeight());
matrix.mapRect(rect);
float vw = getWidth();
float vh = getHeight();
float deltaX = 0f, deltaY = 0f;
if (rect.width() <= vw) {
deltaX = (vw - rect.width()) / 2f - rect.left;
} else if (rect.left > 0) {
deltaX = -rect.left;
} else if (rect.right < vw) {
deltaX = vw - rect.right;
}
if (rect.height() <= vh) {
deltaY = (vh - rect.height()) / 2f - rect.top;
} else if (rect.top > 0) {
deltaY = -rect.top;
} else if (rect.bottom < vh) {
deltaY = vh - rect.bottom;
}
matrix.postTranslate(deltaX, deltaY);
}
@Override
public boolean onTouchEvent(MotionEvent event) {
scaleDetector.onTouchEvent(event);
gestureDetector.onTouchEvent(event);
switch (event.getActionMasked()) {
case MotionEvent.ACTION_DOWN:
activePointerId = event.getPointerId(0);
lastTouch.set(event.getX(), event.getY());
wasScaling = false;
break;
case MotionEvent.ACTION_POINTER_DOWN:
wasScaling = true;
break;
case MotionEvent.ACTION_MOVE:
if (!scaleDetector.isInProgress() && event.getPointerCount() == 1) {
int pointerIndex = event.findPointerIndex(activePointerId);
if (pointerIndex >= 0) {
float x = event.getX(pointerIndex);
float y = event.getY(pointerIndex);
matrix.postTranslate(x - lastTouch.x, y - lastTouch.y);
constrainTranslation();
setImageMatrix(matrix);
lastTouch.set(x, y);
}
}
break;
case MotionEvent.ACTION_POINTER_UP:
int pointerIndex = event.getActionIndex();
int pointerId = event.getPointerId(pointerIndex);
if (pointerId == activePointerId) {
int newPointerIndex = pointerIndex == 0 ? 1 : 0;
lastTouch.set(event.getX(newPointerIndex), event.getY(newPointerIndex));
activePointerId = event.getPointerId(newPointerIndex);
}
break;
case MotionEvent.ACTION_UP:
case MotionEvent.ACTION_CANCEL:
activePointerId = MotionEvent.INVALID_POINTER_ID;
break;
}
return true;
}
}
}
