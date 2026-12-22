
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
import java.util.concurrent.ConcurrentHashMap;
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

    private View readerTopBar;
    private View readerBottomBar;

    private boolean controlsVisible = true;

    private PdfRenderer pdfRenderer;
    private PdfRenderer.Page currentPage;
    private ParcelFileDescriptor fileDescriptor;

    private String currentAssetName = "";

    private int pageIndex = 0;

    private boolean fitWidthMode = false;

    private SharedPreferences prefs;

    private final Map<String, Bitmap> thumbnailCache =
            new ConcurrentHashMap<>();

    private int dp(float value) {
        return (int) (value *
                getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences(
                "BD_Pitou_Prefs",
                MODE_PRIVATE
        );

        // Ouverture par défaut en pleine page.
        fitWidthMode = false;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0F1115"));

        // ==========================================
        // BIBLIOTHÈQUE
        // ==========================================

        libraryLayout = new LinearLayout(this);
        libraryLayout.setOrientation(LinearLayout.VERTICAL);
        libraryLayout.setBackgroundColor(
                Color.parseColor("#0F1115")
        );

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        header.setPadding(
                dp(28), dp(40), dp(28), dp(25)
        );

        header.setBackgroundColor(
                Color.parseColor("#181B22")
        );

        TextView appTitle = new TextView(this);
        appTitle.setText("Garage Isidore");
        appTitle.setTextColor(Color.WHITE);
        appTitle.setTextSize(27);
        appTitle.setTypeface(null, Typeface.BOLD);

        TextView subtitle = new TextView(this);
        subtitle.setText(
                "L'intégrale (14 tomes) • Joyeux Noël Pitou"
        );
        subtitle.setTextColor(
                Color.parseColor("#60A5FA")
        );
        subtitle.setTextSize(14);
        subtitle.setTypeface(null, Typeface.BOLD);
        subtitle.setPadding(0, dp(9), 0, 0);

        header.addView(appTitle);
        header.addView(subtitle);

        libraryLayout.addView(header);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(14));

        listView.setPadding(
                dp(18), dp(20), dp(18), dp(30)
        );

        listView.setClipToPadding(false);

        libraryLayout.addView(
                listView,
                new LinearLayout.LayoutParams(-1, -1)
        );

        // ==========================================
        // LISEUSE
        // ==========================================

        readerLayout = new FrameLayout(this);
        readerLayout.setVisibility(View.GONE);
        readerLayout.setBackgroundColor(Color.BLACK);

        imageView = new ZoomImageView(this);
        imageView.setFitWidthMode(false);

        imageView.setOnSwipeListener(
                new ZoomImageView.OnSwipeListener() {

                    @Override
                    public void onSwipeLeft() {
                        showPage(pageIndex + 1);
                    }

                    @Override
                    public void onSwipeRight() {
                        showPage(pageIndex - 1);
                    }
                }
        );

        imageView.setOnSingleTapListener(
                this::toggleReaderControls
        );

        readerLayout.addView(
                imageView,
                new FrameLayout.LayoutParams(-1, -1)
        );

        // ==========================================
        // BARRE SUPÉRIEURE
        // ==========================================

        LinearLayout topBar = new LinearLayout(this);

        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        topBar.setPadding(
                dp(10), dp(16), dp(12), dp(12)
        );

        topBar.setBackgroundColor(
                Color.parseColor("#E610131A")
        );

        Button btnClose = new Button(this);
        btnClose.setText("✕  Retour");
        btnClose.setTextColor(Color.WHITE);
        btnClose.setTextSize(13);
        btnClose.setBackgroundColor(Color.TRANSPARENT);

        btnClose.setOnClickListener(v -> closePdf());

        bookTitleHeader = new TextView(this);
        bookTitleHeader.setTextColor(
                Color.parseColor("#E5E7EB")
        );

        bookTitleHeader.setTextSize(13);
        bookTitleHeader.setTypeface(null, Typeface.BOLD);

        bookTitleHeader.setPadding(
                dp(8), 0, dp(8), 0
        );

        bookTitleHeader.setSingleLine(true);

        bookTitleHeader.setLayoutParams(
                new LinearLayout.LayoutParams(
                        0, -2, 1f
                )
        );

        btnFitMode = new Button(this);
        btnFitMode.setTextColor(
                Color.parseColor("#60A5FA")
        );

        btnFitMode.setTextSize(12);
        btnFitMode.setTypeface(null, Typeface.BOLD);

        GradientDrawable modeBg = new GradientDrawable();

        modeBg.setColor(
                Color.parseColor("#263042")
        );

        modeBg.setCornerRadius(dp(20));

        btnFitMode.setBackground(modeBg);

        btnFitMode.setPadding(
                dp(12), dp(4), dp(12), dp(4)
        );

        updateFitButtonLabel();

        btnFitMode.setOnClickListener(v -> {

            fitWidthMode = !fitWidthMode;

            prefs.edit()
                    .putBoolean("fit_width_mode", fitWidthMode)
                    .apply();

            updateFitButtonLabel();

            imageView.setFitWidthMode(fitWidthMode);
            imageView.resetZoom();
        });

        topBar.addView(btnClose);
        topBar.addView(bookTitleHeader);
        topBar.addView(btnFitMode);

        readerTopBar = topBar;

        readerLayout.addView(
                topBar,
                new FrameLayout.LayoutParams(
                        -1,
                        -2,
                        Gravity.TOP
                )
        );

        // ==========================================
        // BARRE INFÉRIEURE
        // ==========================================

        LinearLayout bottomBar = new LinearLayout(this);

        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);

        bottomBar.setPadding(
                dp(14), dp(5), dp(14), dp(5)
        );

        GradientDrawable pillBg = new GradientDrawable();

        pillBg.setColor(
                Color.parseColor("#E6181B22")
        );

        pillBg.setCornerRadius(dp(50));

        bottomBar.setBackground(pillBg);

        Button btnPrev = new Button(this);
        btnPrev.setText("◀");
        btnPrev.setTextColor(Color.WHITE);
        btnPrev.setTextSize(16);
        btnPrev.setBackgroundColor(Color.TRANSPARENT);

        btnPrev.setOnClickListener(
                v -> showPage(pageIndex - 1)
        );

        pageInfo = new TextView(this);
        pageInfo.setTextColor(Color.WHITE);
        pageInfo.setTextSize(14);
        pageInfo.setTypeface(null, Typeface.BOLD);

        pageInfo.setPadding(
                dp(20), 0, dp(20), 0
        );

        Button btnNext = new Button(this);
        btnNext.setText("▶");
        btnNext.setTextColor(Color.WHITE);
        btnNext.setTextSize(16);
        btnNext.setBackgroundColor(Color.TRANSPARENT);

        btnNext.setOnClickListener(
                v -> showPage(pageIndex + 1)
        );

        bottomBar.addView(btnPrev);
        bottomBar.addView(pageInfo);
        bottomBar.addView(btnNext);

        readerBottomBar = bottomBar;

        FrameLayout.LayoutParams bottomParams =
                new FrameLayout.LayoutParams(
                        -2,
                        -2,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
                );

        bottomParams.bottomMargin = dp(24);

        readerLayout.addView(
                bottomBar,
                bottomParams
        );

        // ==========================================
        // AFFICHAGE
        // ==========================================

        root.addView(libraryLayout);
        root.addView(readerLayout);

        setContentView(root);

        // ==========================================
        // CHARGEMENT DES PDF
        // ==========================================

        List<String> pdfFiles = new ArrayList<>();

        try {

            String[] assets = getAssets().list("");

            if (assets != null) {

                for (String file : assets) {

                    if (file.toLowerCase().endsWith(".pdf")) {
                        pdfFiles.add(file);
                    }
                }

                Collections.sort(pdfFiles);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        adapter = new ComicAdapter(pdfFiles);

        listView.setAdapter(adapter);

        listView.setOnItemClickListener(
                (parent, view, position, id) ->
                        openPdf(pdfFiles.get(position))
        );

        // ==========================================
        // BOUTON RETOUR ANDROID
        // ==========================================

        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        if (readerLayout.getVisibility()
                                == View.VISIBLE) {

                            closePdf();

                        } else {

                            finish();
                        }
                    }
                }
        );
    }

    // ==========================================
    // COMMANDES DU LECTEUR
    // ==========================================

    private void updateFitButtonLabel() {

        if (btnFitMode == null) return;

        btnFitMode.setText(
                fitWidthMode ? "↔ Largeur" : "⤢ Page"
        );
    }

    private void toggleReaderControls() {

        controlsVisible = !controlsVisible;

        int visibility = controlsVisible
                ? View.VISIBLE
                : View.GONE;

        readerTopBar.setVisibility(visibility);
        readerBottomBar.setVisibility(visibility);
    }

    @Override
    public void onConfigurationChanged(
            Configuration newConfig
    ) {

        super.onConfigurationChanged(newConfig);

        if (readerLayout != null
                && readerLayout.getVisibility() == View.VISIBLE
                && pdfRenderer != null) {

            imageView.post(() -> imageView.resetZoom());
        }
    }

    // ==========================================
    // TITRES DES BD
    // ==========================================

    private String[] parseComicTitle(String fileName) {

        String base = fileName
                .replaceAll("(?i)\\.pdf$", "")
                .replace("_", " ")
                .trim();

        Matcher m = Pattern.compile(
                "(?i)(Tome\\s*\\d+)\\s*[-–:]?\\s*(.*)"
        ).matcher(base);

        if (m.find()) {

            String tomePart = m.group(1).trim();

            tomePart = tomePart.substring(0, 1)
                    .toUpperCase()
                    + tomePart.substring(1).toLowerCase();

            String titlePart = m.group(2).trim();

            return new String[]{
                    "Garage Isidore • " + tomePart,
                    titlePart
            };
        }

        return new String[]{
                "Garage Isidore",
                base
        };
    }

    // ==========================================
    // ADAPTATEUR DE LA BIBLIOTHÈQUE
    // ==========================================

    private class ComicAdapter extends BaseAdapter {

        private final List<String> files;

        ComicAdapter(List<String> files) {
            this.files = files;
        }

        @Override
        public int getCount() {
            return files.size();
        }

        @Override
        public Object getItem(int i) {
            return files.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(
                int position,
                View convertView,
                ViewGroup parent
        ) {

            String fileName = files.get(position);

            String[] parsed = parseComicTitle(fileName);

            LinearLayout card = new LinearLayout(
                    MainActivity.this
            );

            card.setOrientation(
                    LinearLayout.HORIZONTAL
            );

            card.setGravity(Gravity.CENTER_VERTICAL);

            card.setPadding(
                    dp(14), dp(14), dp(16), dp(14)
            );

            GradientDrawable bg = new GradientDrawable();

            bg.setColor(
                    Color.parseColor("#202633")
            );

            bg.setCornerRadius(dp(20));

            card.setBackground(bg);
            card.setElevation(dp(3));

            // Couverture

            ImageView cover = new ImageView(
                    MainActivity.this
            );

            LinearLayout.LayoutParams coverParams =
                    new LinearLayout.LayoutParams(
                            dp(105),
                            dp(145)
                    );

            cover.setLayoutParams(coverParams);

            cover.setScaleType(
                    ImageView.ScaleType.CENTER_CROP
            );

            GradientDrawable coverBg =
                    new GradientDrawable();

            coverBg.setColor(
                    Color.parseColor("#30394A")
            );

            coverBg.setCornerRadius(dp(12));

            cover.setBackground(coverBg);
            cover.setClipToOutline(true);

            loadCoverThumbnail(fileName, cover);

            // Informations

            LinearLayout info = new LinearLayout(
                    MainActivity.this
            );

            info.setOrientation(
                    LinearLayout.VERTICAL
            );

            info.setPadding(
                    dp(20), 0, dp(8), 0
            );

            info.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0, -2, 1f
                    )
            );

            TextView line1 = new TextView(
                    MainActivity.this
            );

            line1.setText(parsed[0]);
            line1.setTextColor(Color.WHITE);
            line1.setTextSize(15);
            line1.setTypeface(null, Typeface.BOLD);

            info.addView(line1);

            if (!parsed[1].isEmpty()) {

                TextView line2 = new TextView(
                        MainActivity.this
                );

                line2.setText(parsed[1]);

                line2.setTextColor(
                        Color.parseColor("#93C5FD")
                );

                line2.setTextSize(14);

                line2.setPadding(
                        0, dp(7), 0, 0
                );

                info.addView(line2);
            }

            // Progression

            int savedPage = prefs.getInt(
                    "page_" + fileName,
                    0
            );

            int totalPages = prefs.getInt(
                    "total_" + fileName,
                    0
            );

            if (totalPages > 0) {

                TextView progress = new TextView(
                        MainActivity.this
                );

                if (savedPage >= totalPages - 1) {

                    progress.setText("✓ Terminé");

                    progress.setTextColor(
                            Color.parseColor("#34D399")
                    );

                } else if (savedPage > 0) {

                    progress.setText(
                            "En cours : page "
                                    + (savedPage + 1)
                                    + " / "
                                    + totalPages
                    );

                    progress.setTextColor(
                            Color.parseColor("#9CA3AF")
                    );

                } else {

                    progress.setText("Non commencé");

                    progress.setTextColor(
                            Color.parseColor("#9CA3AF")
                    );
                }

                progress.setTextSize(11);

                progress.setPadding(
                        0, dp(12), 0, 0
                );

                info.addView(progress);
            }

            card.addView(cover);
            card.addView(info);

            return card;
        }
    }

    // ==========================================
    // MINIATURES DES COUVERTURES
    // ==========================================

    private void loadCoverThumbnail(
            String assetName,
            ImageView target
    ) {

        Bitmap cached = thumbnailCache.get(assetName);

        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }

        new Thread(() -> {

            try {

                File temp = new File(
                        getCacheDir(),
                        "thumb_" + assetName.hashCode() + ".pdf"
                );

                if (!temp.exists()) {

                    try (
                            InputStream is =
                                    getAssets().open(assetName);

                            FileOutputStream fos =
                                    new FileOutputStream(temp)
                    ) {

                        byte[] buf = new byte[8192];

                        int r;

                        while ((r = is.read(buf)) != -1) {
                            fos.write(buf, 0, r);
                        }
                    }
                }

                Bitmap bmp;

                try (
                        ParcelFileDescriptor pfd =
                                ParcelFileDescriptor.open(
                                        temp,
                                        ParcelFileDescriptor.MODE_READ_ONLY
                                );

                        PdfRenderer renderer =
                                new PdfRenderer(pfd)
                ) {

                    PdfRenderer.Page page =
                            renderer.openPage(0);

                    bmp = Bitmap.createBitmap(
                            240,
                            330,
                            Bitmap.Config.ARGB_8888
                    );

                    bmp.eraseColor(Color.WHITE);

                    page.render(
                            bmp,
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    );

                    page.close();
                }

                thumbnailCache.put(assetName, bmp);

                runOnUiThread(() ->
                        target.setImageBitmap(bmp)
                );

            } catch (Exception e) {

                e.printStackTrace();
            }

        }).start();
    }

    // ==========================================
    // OUVERTURE D'UNE BD
    // ==========================================

    private void openPdf(String assetName) {

        try {

            closePdf();

            currentAssetName = assetName;

            // Toujours commencer en pleine page.

            fitWidthMode = false;

            prefs.edit()
                    .putBoolean("fit_width_mode", false)
                    .apply();

            imageView.setFitWidthMode(false);

            updateFitButtonLabel();

            controlsVisible = true;

            readerTopBar.setVisibility(View.VISIBLE);
            readerBottomBar.setVisibility(View.VISIBLE);

            String[] parsed = parseComicTitle(assetName);

            bookTitleHeader.setText(
                    parsed[1].isEmpty()
                            ? parsed[0]
                            : parsed[0] + " - " + parsed[1]
            );

            File tempFile = new File(
                    getCacheDir(),
                    "current_comic.pdf"
            );

            try (
                    InputStream is =
                            getAssets().open(assetName);

                    FileOutputStream fos =
                            new FileOutputStream(tempFile)
            ) {

                byte[] buffer = new byte[8192];

                int read;

                while ((read = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, read);
                }
            }

            fileDescriptor = ParcelFileDescriptor.open(
                    tempFile,
                    ParcelFileDescriptor.MODE_READ_ONLY
            );

            pdfRenderer = new PdfRenderer(fileDescriptor);

            int total = pdfRenderer.getPageCount();

            prefs.edit()
                    .putInt("total_" + assetName, total)
                    .apply();

            int savedPage = prefs.getInt(
                    "page_" + assetName,
                    0
            );

            if (savedPage < 0 || savedPage >= total) {
                savedPage = 0;
            }

            libraryLayout.setVisibility(View.GONE);
            readerLayout.setVisibility(View.VISIBLE);

            showPage(savedPage);

        } catch (Exception e) {

            e.printStackTrace();

            closePdf();
        }
    }

    // ==========================================
    // AFFICHAGE D'UNE PAGE PDF
    // ==========================================

    private void showPage(int index) {

        if (pdfRenderer == null
                || index < 0
                || index >= pdfRenderer.getPageCount()) {

            return;
        }

        try {

            if (currentPage != null) {
                currentPage.close();
                currentPage = null;
            }

            pageIndex = index;

            currentPage = pdfRenderer.openPage(pageIndex);

            int screenW = getResources()
                    .getDisplayMetrics().widthPixels;

            int screenH = getResources()
                    .getDisplayMetrics().heightPixels;

            int baseSize = Math.max(screenW, screenH);

            int width = Math.min(
                    baseSize * 2,
                    2600
            );

            int height = (int) (
                    (float) width
                            / currentPage.getWidth()
                            * currentPage.getHeight()
            );

            Bitmap bitmap = Bitmap.createBitmap(
                    width,
                    height,
                    Bitmap.Config.ARGB_8888
            );

            bitmap.eraseColor(Color.WHITE);

            currentPage.render(
                    bitmap,
                    null,
                    null,
                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
            );

            imageView.setImageBitmap(bitmap);

            imageView.resetZoom();

            int total = pdfRenderer.getPageCount();

            pageInfo.setText(
                    (pageIndex + 1) + " / " + total
            );

            if (!currentAssetName.isEmpty()) {

                prefs.edit()
                        .putInt(
                                "page_" + currentAssetName,
                                pageIndex
                        )
                        .putInt(
                                "total_" + currentAssetName,
                                total
                        )
                        .apply();
            }

        } catch (Exception e) {

            e.printStackTrace();
        }
    }

    // ==========================================
    // FERMETURE DU PDF
    // ==========================================

    private void closePdf() {

        try {

            if (currentPage != null) {
                currentPage.close();
                currentPage = null;
            }

            if (pdfRenderer != null) {
                pdfRenderer.close();
                pdfRenderer = null;
            }

            if (fileDescriptor != null) {
                fileDescriptor.close();
                fileDescriptor = null;
            }

        } catch (Exception e) {

            e.printStackTrace();
        }

        if (imageView != null) {
            imageView.setImageDrawable(null);
        }

        if (readerLayout != null) {
            readerLayout.setVisibility(View.GONE);
        }

        if (libraryLayout != null) {
            libraryLayout.setVisibility(View.VISIBLE);
        }

        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }

        currentAssetName = "";
    }

    @Override
    protected void onDestroy() {

        closePdf();

        super.onDestroy();
    }

    // ==========================================
    // LECTEUR PDF AVEC ZOOM AMÉLIORÉ
    // ==========================================

    public static class ZoomImageView
            extends androidx.appcompat.widget.AppCompatImageView {

        public interface OnSwipeListener {

            void onSwipeLeft();

            void onSwipeRight();
        }

        public interface OnSingleTapListener {

            void onSingleTap();
        }

        private final Matrix matrix = new Matrix();

        private float baseScale = 1f;

        private float currentZoom = 1f;

        private boolean fitWidthMode = false;

        private final ScaleGestureDetector scaleDetector;

        private final GestureDetector gestureDetector;

        private final PointF lastTouch = new PointF();

        private int activePointerId =
                MotionEvent.INVALID_POINTER_ID;

        private boolean wasScaling = false;

        private OnSwipeListener swipeListener;

        private OnSingleTapListener singleTapListener;

        public void setOnSwipeListener(
                OnSwipeListener listener
        ) {

            this.swipeListener = listener;
        }

        public void setOnSingleTapListener(
                OnSingleTapListener listener
        ) {

            this.singleTapListener = listener;
        }

        public void setFitWidthMode(boolean fitWidth) {

            this.fitWidthMode = fitWidth;
        }

        public ZoomImageView(Context context) {

            super(context);

            setScaleType(ScaleType.MATRIX);

            setLayerType(View.LAYER_TYPE_HARDWARE, null);

            // ======================================
            // PINCEMENT À DEUX DOIGTS
            // ======================================

            scaleDetector = new ScaleGestureDetector(
                    context,

                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {

                        @Override
                        public boolean onScaleBegin(
                                ScaleGestureDetector detector
                        ) {

                            wasScaling = true;

                            return true;
                        }

                        @Override
                        public boolean onScale(
                                ScaleGestureDetector detector
                        ) {

                            float factor =
                                    detector.getScaleFactor();

                            if (Float.isNaN(factor)
                                    || Float.isInfinite(factor)) {

                                return false;
                            }

                            float nextZoom =
                                    currentZoom * factor;

                            // Zoom minimum.

                            if (nextZoom < 1f) {

                                factor = 1f / currentZoom;

                                nextZoom = 1f;
                            }

                            // Zoom maximum.

                            if (nextZoom > 5f) {

                                factor = 5f / currentZoom;

                                nextZoom = 5f;
                            }

                            currentZoom = nextZoom;

                            matrix.postScale(
                                    factor,
                                    factor,
                                    detector.getFocusX(),
                                    detector.getFocusY()
                            );

                            constrainTranslation();

                            setImageMatrix(matrix);

                            return true;
                        }
                    }
            );

            // ======================================
            // GESTES ET DOUBLE-TAP
            // ======================================

            gestureDetector = new GestureDetector(
                    context,

                    new GestureDetector.SimpleOnGestureListener() {

                        @Override
                        public boolean onDown(MotionEvent e) {

                            return true;
                        }

                        // Toucher simple :
                        // masquer ou afficher les commandes.

                        @Override
                        public boolean onSingleTapConfirmed(
                                MotionEvent e
                        ) {

                            if (singleTapListener != null) {

                                singleTapListener.onSingleTap();
                            }

                            return true;
                        }

                        // Double-tap :
                        // zoomer ou revenir à la page entière.

                        @Override
                        public boolean onDoubleTap(MotionEvent e) {

                            if (currentZoom > 1.05f) {

                                resetZoom();

                            } else {

                                float targetZoom = 2.2f;

                                float factor =
                                        targetZoom / currentZoom;

                                currentZoom = targetZoom;

                                matrix.postScale(
                                        factor,
                                        factor,
                                        e.getX(),
                                        e.getY()
                                );

                                constrainTranslation();

                                setImageMatrix(matrix);
                            }

                            return true;
                        }

                        // Navigation entre les pages.

                        @Override
                        public boolean onFling(
                                MotionEvent e1,
                                MotionEvent e2,
                                float velocityX,
                                float velocityY
                        ) {

                            if (wasScaling
                                    || currentZoom > 1.05f
                                    || swipeListener == null
                                    || e1 == null
                                    || e2 == null) {

                                return false;
                            }

                            float diffX =
                                    e2.getX() - e1.getX();

                            float diffY =
                                    e2.getY() - e1.getY();

                            if (Math.abs(diffX)
                                    > Math.abs(diffY)
                                    && Math.abs(diffX) > 100
                                    && Math.abs(velocityX) > 100) {

                                if (diffX < 0) {

                                    swipeListener.onSwipeLeft();

                                } else {

                                    swipeListener.onSwipeRight();
                                }

                                return true;
                            }

                            return false;
                        }
                    }
            );
        }

        // ==========================================
        // RECALCUL DE L'AFFICHAGE
        // ==========================================

        @Override
        protected void onLayout(
                boolean changed,
                int left,
                int top,
                int right,
                int bottom
        ) {

            super.onLayout(
                    changed,
                    left,
                    top,
                    right,
                    bottom
            );

            if (changed) {
                resetZoom();
            }
        }

        // ==========================================
        // REMISE À ZÉRO DU ZOOM
        // ==========================================

        public void resetZoom() {

            if (getDrawable() == null
                    || getWidth() == 0
                    || getHeight() == 0) {

                return;
            }

            matrix.reset();

            float dw = getDrawable().getIntrinsicWidth();

            float dh = getDrawable().getIntrinsicHeight();

            float vw = getWidth();

            float vh = getHeight();

            if (dw <= 0 || dh <= 0) {
                return;
            }

            if (fitWidthMode) {

                // Mode pleine largeur.

                baseScale = vw / dw;

                matrix.postScale(
                        baseScale,
                        baseScale
                );

                float scaledH = dh * baseScale;

                float dy = scaledH < vh
                        ? (vh - scaledH) / 2f
                        : 0f;

                matrix.postTranslate(0f, dy);

            } else {

                // Mode pleine page.

                baseScale = Math.min(
                        vw / dw,
                        vh / dh
                );

                float dx = (
                        vw - dw * baseScale
                ) / 2f;

                float dy = (
                        vh - dh * baseScale
                ) / 2f;

                matrix.postScale(
                        baseScale,
                        baseScale
                );

                matrix.postTranslate(dx, dy);
            }

            currentZoom = 1f;

            setImageMatrix(matrix);

            invalidate();
        }

        // ==========================================
        // LIMITES DE DÉPLACEMENT
        // ==========================================

        private void constrainTranslation() {

            if (getDrawable() == null) {
                return;
            }

            RectF rect = new RectF(
                    0,
                    0,
                    getDrawable().getIntrinsicWidth(),
                    getDrawable().getIntrinsicHeight()
            );

            matrix.mapRect(rect);

            float vw = getWidth();

            float vh = getHeight();

            float deltaX = 0f;

            float deltaY = 0f;

            // Limites horizontales.

            if (rect.width() <= vw) {

                deltaX = (vw - rect.width()) / 2f
                        - rect.left;

            } else if (rect.left > 0) {

                deltaX = -rect.left;

            } else if (rect.right < vw) {

                deltaX = vw - rect.right;
            }

            // Limites verticales.

            if (rect.height() <= vh) {

                deltaY = (vh - rect.height()) / 2f
                        - rect.top;

            } else if (rect.top > 0) {

                deltaY = -rect.top;

            } else if (rect.bottom < vh) {

                deltaY = vh - rect.bottom;
            }

            matrix.postTranslate(
                    deltaX,
                    deltaY
            );
        }

        // ==========================================
        // GESTION DES TOUCHERS
        // ==========================================

        @Override
        public boolean onTouchEvent(MotionEvent event) {

            scaleDetector.onTouchEvent(event);

            gestureDetector.onTouchEvent(event);

            switch (event.getActionMasked()) {

                case MotionEvent.ACTION_DOWN:

                    activePointerId =
                            event.getPointerId(0);

                    lastTouch.set(
                            event.getX(0),
                            event.getY(0)
                    );

                    wasScaling = false;

                    break;

                case MotionEvent.ACTION_POINTER_DOWN:

                    wasScaling = true;

                    break;

                case MotionEvent.ACTION_MOVE:

                    // Déplacement avec un seul doigt.
                    // Autorisé uniquement si l'image
                    // dépasse réellement l'écran.

                    if (!scaleDetector.isInProgress()
                            && event.getPointerCount() == 1) {

                        int pointerIndex =
                                event.findPointerIndex(
                                        activePointerId
                                );

                        if (pointerIndex >= 0) {

                            float x =
                                    event.getX(pointerIndex);

                            float y =
                                    event.getY(pointerIndex);

                            if (canDrag()) {

                                float dx = x - lastTouch.x;

                                float dy = y - lastTouch.y;

                                matrix.postTranslate(dx, dy);

                                constrainTranslation();

                                setImageMatrix(matrix);
                            }

                            lastTouch.set(x, y);
                        }
                    }

                    break;

                case MotionEvent.ACTION_POINTER_UP: {

                    // Important :
                    // recalcul de la position de référence
                    // quand un doigt quitte l'écran.

                    int liftedIndex =
                            event.getActionIndex();

                    int remainingIndex =
                            liftedIndex == 0 ? 1 : 0;

                    if (remainingIndex
                            < event.getPointerCount()) {

                        activePointerId =
                                event.getPointerId(
                                        remainingIndex
                                );

                        lastTouch.set(
                                event.getX(remainingIndex),
                                event.getY(remainingIndex)
                        );
                    }

                    break;
                }

                case MotionEvent.ACTION_UP:

                    activePointerId =
                            MotionEvent.INVALID_POINTER_ID;

                    break;

                case MotionEvent.ACTION_CANCEL:

                    activePointerId =
                            MotionEvent.INVALID_POINTER_ID;

                    wasScaling = false;

                    break;
            }

            return true;
        }

        // ==========================================
        // L'IMAGE PEUT-ELLE ÊTRE DÉPLACÉE ?
        // ==========================================

        private boolean canDrag() {

            if (getDrawable() == null) {
                return false;
            }

            RectF rect = new RectF(
                    0,
                    0,
                    getDrawable().getIntrinsicWidth(),
                    getDrawable().getIntrinsicHeight()
            );

            matrix.mapRect(rect);

            return rect.width() > getWidth() + 1f
                    || rect.height() > getHeight() + 1f;
        }
    }
}
