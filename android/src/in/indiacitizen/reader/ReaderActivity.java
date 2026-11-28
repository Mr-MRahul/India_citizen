package in.indiacitizen.reader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class ReaderActivity extends Activity {
    // WebView serves this origin from app assets, so relative links work offline.
    private static final String HOST = "reader.indiacitizen.invalid";
    private static final String HOME = "https://" + HOST + "/index.html";
    private static final String TRACKER_PATH = "/progress.html";
    private static final int PICK_ARCHIVE = 10;
    private static final int PICK_PDF = 11;
    private static final int GREEN = Color.rgb(23, 75, 59);
    private WebView web;
    private LinearLayout container;
    private PdfRenderer renderer;
    private Bitmap bitmap;
    private ImageView image;
    private ScrollView vertical;
    private HorizontalScrollView horizontal;
    private Button previous;
    private Button pageLabel;
    private Button next;
    private String currentDocument;
    private int page;
    private boolean zoomed;
    private boolean importing;
    private JSONObject pdfLinks;
    private ReadingTracker readingTracker;
    private PersonalPdfStore personalPdfs;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(GREEN);
        getWindow().setNavigationBarColor(GREEN);
        personalPdfs = new PersonalPdfStore(new File(getFilesDir(), "personal"));
        readingTracker = new ReadingTracker(getPreferences(MODE_PRIVATE), readCatalog(),
                new File(getFilesDir(), "library"), personalPdfs);
        container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(Color.rgb(246, 244, 237));
        setContentView(container);

        web = new WebView(this);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String name = uri.getLastPathSegment();
                if (!"https".equals(uri.getScheme()) || !HOST.equals(uri.getHost())) {
                    return null;
                }
                if (TRACKER_PATH.equals(uri.getPath())) {
                    byte[] html = readingTracker.render().getBytes(StandardCharsets.UTF_8);
                    WebResourceResponse response = new WebResourceResponse("text/html", "UTF-8",
                            new ByteArrayInputStream(html));
                    // The tracker is regenerated after each change to reading progress.
                    response.setResponseHeaders(Collections.singletonMap("Cache-Control", "no-store"));
                    return response;
                }
                if ("index.html".equals(name) || "police.html".equals(name) || "videos.html".equals(name)) {
                    try {
                        return new WebResourceResponse("text/html", "UTF-8", getAssets().open(name));
                    } catch (IOException ignored) {
                        return null;
                    }
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!request.isForMainFrame()) {
                    return true;
                }
                return route(uri);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return route(Uri.parse(url));
            }
        });
        showGuide();
        if (saved == null || web.restoreState(saved) == null) {
            web.loadUrl(HOME);
        }
        if (saved != null && saved.getString("document") != null) {
            openPdf(saved.getString("document"));
        }
    }

    private boolean route(Uri uri) {
        if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) {
            return true;
        }
        if (!HOST.equals(uri.getHost())) {
            openBrowser(uri);
            return true;
        }
        String path = uri.getPath();
        if ("/import".equals(path)) {
            pickDocument(false);
            return true;
        }
        if ("/add-pdf".equals(path)) {
            pickDocument(true);
            return true;
        }
        if ("/finish".equals(path) || "/unfinish".equals(path)) {
            readingTracker.setFinished(uri.getQueryParameter("document"), "/finish".equals(path));
            refreshTracker();
            return true;
        }
        if (path != null && path.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            openPdf(path.substring(1));
            return true;
        }
        return !"/index.html".equals(path) && !"/police.html".equals(path)
                && !"/videos.html".equals(path) && !TRACKER_PATH.equals(path);
    }

    private JSONArray readCatalog() {
        try {
            return new JSONArray(readAssetText("reading-catalog.json"));
        } catch (IOException | JSONException failure) {
            return new JSONArray();
        }
    }

    private String readAssetText(String name) throws IOException {
        try (InputStream input = getAssets().open(name);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            return output.toString("UTF-8");
        }
    }

    private void refreshTracker() {
        String url = web.getUrl();
        if (url != null && TRACKER_PATH.equals(Uri.parse(url).getPath())) {
            web.reload();
        }
    }

    private void openBrowser(Uri uri) {
        if ((!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) || uri.getHost() == null) {
            return;
        }
        Intent browser = new Intent(Intent.ACTION_VIEW, uri);
        browser.addCategory(Intent.CATEGORY_BROWSABLE);
        browser.setPackage("com.android.chrome");
        try {
            startActivity(browser);
        } catch (ActivityNotFoundException missingChrome) {
            browser.setPackage(null);
            try {
                startActivity(browser);
            } catch (ActivityNotFoundException missingBrowser) {
                toast("Install a browser to open this link.");
            }
        }
    }

    private void showGuide() {
        container.removeAllViews();
        container.addView(web, new LinearLayout.LayoutParams(-1, -1));
    }

    private void pickDocument(boolean pdf) {
        if (importing) {
            toast("The library is importing.");
            return;
        }
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType(pdf ? "application/pdf" : "*/*");
        startActivityForResult(picker, pdf ? PICK_PDF : PICK_ARCHIVE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (request == PICK_PDF) {
            importPdf(data.getData());
        } else if (request == PICK_ARCHIVE) {
            importArchive(data.getData());
        }
    }

    private void importArchive(Uri archive) {
        importing = true;
        AlertDialog progress = new AlertDialog.Builder(this)
                .setMessage("Importing the PDF library…").setCancelable(false).show();
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(archive)) {
                int count = LibraryImport.unpack(input, getFilesDir());
                runOnUiThread(() -> finishImport(progress, count + " PDFs are ready to read offline."));
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> finishImport(progress,
                        "Choose India Citizen Library.zip or a ZIP containing PDFs in the reading-pack folders."));
            }
        }, "library-import").start();
    }

    private void importPdf(Uri uri) {
        importing = true;
        AlertDialog progress = new AlertDialog.Builder(this)
                .setMessage("Adding PDF…").setCancelable(false).show();
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                String path = personalPdfs.add(input, displayName(uri));
                runOnUiThread(() -> {
                    importing = false;
                    if (!isDestroyed()) {
                        progress.dismiss();
                        openPdf(path);
                        refreshTracker();
                    }
                });
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> finishImport(progress,
                        "Choose a readable, password-free PDF under 512 MB."));
            }
        }, "personal-pdf-import").start();
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // The picker may grant access to the file even if its provider rejects metadata queries.
        }
        return "Imported PDF";
    }

    private void finishImport(AlertDialog progress, String message) {
        importing = false;
        if (!isDestroyed()) {
            progress.dismiss();
            refreshTracker();
            new AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK", null).show();
        }
    }

    private void openPdf(String path) {
        boolean personal = PersonalPdfStore.isPersonalPath(path);
        if (!personal && !LibraryImport.isReadingPath(path)) {
            return;
        }
        File file = personal ? personalPdfs.file(path) : new File(new File(getFilesDir(), "library"), path);
        try {
            closePdf();
            if (!personal && !file.isFile()) {
                file = copyBundledPdf(path);
            }
            ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            try {
                renderer = new PdfRenderer(descriptor);
            } catch (IOException | RuntimeException failure) {
                // PdfRenderer takes ownership of the descriptor only after construction succeeds.
                descriptor.close();
                throw failure;
            }
            currentDocument = path;
            int savedPage = readingTracker.savedPage(path);
            page = Math.max(0, Math.min(savedPage, renderer.getPageCount() - 1));
            zoomed = false;
            String title = personal ? personalPdfs.info(path).title
                    : file.getName().replaceFirst("^[0-9]{2} ", "").replaceFirst("\\.pdf$", "");
            showPdf(title);
        } catch (IOException | RuntimeException failure) {
            closePdf();
            showGuide();
            if (personal) {
                toast("This personal PDF could not be opened.");
            } else {
                new AlertDialog.Builder(this)
                        .setMessage("This PDF could not be opened. Import India Citizen Library.zip to add the reading pack.")
                        .setPositiveButton("Import library", (dialog, which) -> pickDocument(false))
                        .setNegativeButton("Cancel", null).show();
            }
        }
    }

    private File copyBundledPdf(String path) throws IOException {
        // PdfRenderer needs a seekable file. openPdf closes the previous renderer before reusing this file.
        File cache = new File(getCacheDir(), "bundled-document.pdf");
        try (InputStream input = getAssets().open(path);
             FileOutputStream output = new FileOutputStream(cache)) {
            byte[] buffer = new byte[64 * 1024];
            int amount;
            while ((amount = input.read(buffer)) != -1) {
                output.write(buffer, 0, amount);
            }
        }
        return cache;
    }

    private void showPdf(String title) {
        container.removeAllViews();
        LinearLayout header = bar();
        header.addView(button("Back", view -> leavePdf()));
        TextView heading = new TextView(this);
        heading.setText(title);
        heading.setTextColor(Color.WHITE);
        heading.setMaxLines(2);
        heading.setTextSize(14);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(button("Zoom", view -> {
            zoomed = !zoomed;
            renderPage();
        }));
        header.addView(button("Links", view -> showPageLinks()));
        container.addView(header);

        vertical = new ScrollView(this);
        horizontal = new HorizontalScrollView(this);
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_XY);
        horizontal.addView(image);
        vertical.addView(horizontal);
        container.addView(vertical, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout controls = bar();
        previous = button("Previous", view -> changePage(page - 1));
        pageLabel = button("", view -> jumpToPage());
        next = button("Next", view -> changePage(page + 1));
        controls.addView(previous);
        controls.addView(pageLabel, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(next);
        container.addView(controls);
        vertical.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (renderer != null && r - l != oldR - oldL) {
                renderPage();
            }
        });
    }

    private void showPageLinks() {
        if (pdfLinks == null) {
            try {
                pdfLinks = new JSONObject(readAssetText("pdf-links.json"));
            } catch (IOException | JSONException failure) {
                pdfLinks = new JSONObject();
            }
        }
        JSONObject book = pdfLinks.optJSONObject(currentDocument);
        JSONArray links = book == null ? null : book.optJSONArray(Integer.toString(page + 1));
        if (links == null || links.length() == 0) {
            toast("No web links were found on this page.");
            return;
        }
        String[] options = new String[links.length()];
        for (int index = 0; index < options.length; index++) {
            options[index] = links.optString(index);
        }
        new AlertDialog.Builder(this).setTitle("Open in Chrome")
                .setItems(options, (dialog, which) -> openBrowser(Uri.parse(options[which])))
                .setNegativeButton("Cancel", null).show();
    }

    private LinearLayout bar() {
        LinearLayout row = new LinearLayout(this);
        row.setBackgroundColor(GREEN);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(8, 4, 8, 4);
        return row;
    }

    private Button button(String text, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setOnClickListener(click);
        return button;
    }

    private void changePage(int requestedPage) {
        if (requestedPage >= 0 && requestedPage < renderer.getPageCount()) {
            page = requestedPage;
            renderPage();
        }
    }

    private void jumpToPage() {
        int pages = renderer.getPageCount();
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 to " + pages);
        new AlertDialog.Builder(this).setTitle("Go to page").setView(input)
                .setPositiveButton("Go", (dialog, which) -> {
                    try {
                        int selected = Integer.parseInt(input.getText().toString());
                        if (selected < 1 || selected > pages) {
                            toast("Enter a page from 1 to " + pages + ".");
                        } else {
                            changePage(selected - 1);
                        }
                    } catch (NumberFormatException invalid) {
                        toast("Enter a page number.");
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void renderPage() {
        int viewWidth = vertical.getWidth();
        if (viewWidth < 1 || renderer == null) {
            return;
        }
        int total = renderer.getPageCount();
        if (total == 0) {
            toast("This PDF has no pages.");
            leavePdf();
            return;
        }
        clearBitmap();
        try (PdfRenderer.Page documentPage = renderer.openPage(page)) {
            int displayWidth = viewWidth * (zoomed ? 2 : 1);
            float ratio = (float) documentPage.getHeight() / documentPage.getWidth();
            int displayHeight = Math.max(1, Math.round(displayWidth * ratio));
            // Cap the bitmap size independently of the displayed zoom.
            int renderWidth = Math.min(displayWidth, Math.max(1, Math.min(2048, (int) (4096 / ratio))));
            int renderHeight = Math.max(1, Math.round(renderWidth * ratio));
            bitmap = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            documentPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            image.setLayoutParams(new android.widget.FrameLayout.LayoutParams(displayWidth, displayHeight));
            image.setImageBitmap(bitmap);
            image.setContentDescription("PDF page " + (page + 1) + " of " + total);
            previous.setEnabled(page > 0);
            next.setEnabled(page < total - 1);
            previous.setAlpha(previous.isEnabled() ? 1 : .45f);
            next.setAlpha(next.isEnabled() ? 1 : .45f);
            pageLabel.setText((page + 1) + " / " + total);
            vertical.scrollTo(0, 0);
            horizontal.scrollTo(0, 0);
            readingTracker.recordPage(currentDocument, page, total);
        } catch (RuntimeException failure) {
            toast("This page could not be rendered.");
        }
    }

    private void clearBitmap() {
        if (bitmap != null) {
            image.setImageDrawable(null);
            bitmap.recycle();
            bitmap = null;
        }
    }

    private void closePdf() {
        clearBitmap();
        if (renderer != null) {
            renderer.close();
            renderer = null;
        }
        currentDocument = null;
    }

    private void leavePdf() {
        closePdf();
        showGuide();
        refreshTracker();
    }

    @Override
    public void onBackPressed() {
        if (renderer != null) {
            leavePdf();
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
        out.putString("document", currentDocument);
    }

    @Override
    protected void onDestroy() {
        closePdf();
        container.removeAllViews();
        web.destroy();
        super.onDestroy();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
