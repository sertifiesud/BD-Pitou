package com.cadeau.bd;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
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
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private ListView listView;
    private LinearLayout readerLayout;
    private ImageView imageView;
    private TextView pageInfo;
    private PdfRenderer pdfRenderer;
    private PdfRenderer.Page currentPage;
    private ParcelFileDescriptor fileDescriptor;
    private int pageIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        listView = new ListView(this);
        listView.setBackgroundColor(Color.WHITE);

        readerLayout = new LinearLayout(this);
        readerLayout.setOrientation(LinearLayout.VERTICAL);
        readerLayout.setVisibility(View.GONE);
        readerLayout.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));

        imageView = new ImageView(this);
        imageView.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(16, 16, 16, 16);

        Button btnPrev = new Button(this);
        btnPrev.setText("◀ Précédent");
        pageInfo = new TextView(this);
        pageInfo.setTextColor(Color.WHITE);
        pageInfo.setPadding(32, 0, 32, 0);
        Button btnNext = new Button(this);
        btnNext.setText("Suivant ▶");

        controls.addView(btnPrev);
        controls.addView(pageInfo);
        controls.addView(btnNext);
        readerLayout.addView(imageView);
        readerLayout.addView(controls);

        root.addView(listView);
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

        List<String> displayNames = new ArrayList<>();
        for (String f : pdfFiles) {
            displayNames.add("📖  " + f.replace(".pdf", "").replace("_", " "));
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, displayNames);
        listView.setAdapter(adapter);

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

    private void openPdf(String assetName) {
        try {
            closePdf();
            File tempFile = new File(getCacheDir(), "current_comic.pdf");
            try (InputStream is = getAssets().open(assetName);
                 FileOutputStream fos = new FileOutputStream(tempFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = is.read(buffer)) != -1) fos.write(buffer, 0, read);
            }
            fileDescriptor = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY);
            pdfRenderer = new PdfRenderer(fileDescriptor);
            listView.setVisibility(View.GONE);
            readerLayout.setVisibility(View.VISIBLE);
            showPage(0);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void showPage(int index) {
        if (pdfRenderer == null || index < 0 || index >= pdfRenderer.getPageCount()) return;
        if (currentPage != null) currentPage.close();
        pageIndex = index;
        currentPage = pdfRenderer.openPage(pageIndex);
        int width = getResources().getDisplayMetrics().widthPixels;
        int height = (int) ((float) width / currentPage.getWidth() * currentPage.getHeight());
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        currentPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        imageView.setImageBitmap(bitmap);
        pageInfo.setText((pageIndex + 1) + " / " + pdfRenderer.getPageCount());
    }

    private void closePdf() {
        try {
            if (currentPage != null) { currentPage.close(); currentPage = null; }
            if (pdfRenderer != null) { pdfRenderer.close(); pdfRenderer = null; }
            if (fileDescriptor != null) { fileDescriptor.close(); fileDescriptor = null; }
        } catch (Exception e) { e.printStackTrace(); }
        readerLayout.setVisibility(View.GONE);
        listView.setVisibility(View.VISIBLE);
    }
}
