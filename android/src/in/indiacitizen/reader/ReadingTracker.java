package in.indiacitizen.reader;

import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;
import java.io.File;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class ReadingTracker {
    private static final String OPENED = "opened:";
    private static final String LAST_READ = "lastRead:";
    private static final String PAGE_COUNT = "pageCount:";
    private static final String FINISHED = "finished:";
    private final SharedPreferences preferences;
    private final JSONArray catalog;
    private final File importedLibrary;
    private final PersonalPdfStore personal;

    ReadingTracker(SharedPreferences preferences, JSONArray catalog, File importedLibrary, PersonalPdfStore personal) {
        this.preferences = preferences;
        this.catalog = catalog;
        this.importedLibrary = importedLibrary;
        this.personal = personal;
    }

    int savedPage(String path) {
        return preferences.getInt(path, 0);
    }

    void recordPage(String path, int page, int total) {
        // Keep the resume page separate from the set of pages opened, since readers can jump between pages.
        BitSet pages = pagesOpened(path, total);
        pages.set(page);
        preferences.edit()
                .putInt(path, page)
                .putInt(PAGE_COUNT + path, total)
                .putString(OPENED + path, Base64.encodeToString(pages.toByteArray(), Base64.NO_WRAP))
                .putLong(LAST_READ + path, System.currentTimeMillis())
                .apply();
    }

    void setFinished(String path, boolean finished) {
        if ((LibraryImport.isReadingPath(path) || PersonalPdfStore.isPersonalPath(path)) && preferences.contains(path)) {
            preferences.edit().putBoolean(FINISHED + path, finished).apply();
        }
    }

    private BitSet pagesOpened(String path, int total) {
        String encoded = preferences.getString(OPENED + path, "");
        BitSet pages = encoded.isEmpty() ? new BitSet()
                : BitSet.valueOf(Base64.decode(encoded, Base64.DEFAULT));
        if (pages.isEmpty() && preferences.contains(path) && total > 0) {
            // Older versions stored one bookmark. It is the only page we can recover.
            pages.set(Math.max(0, Math.min(savedPage(path), total - 1)));
        }
        if (pages.length() > total) {
            pages.clear(total, pages.length());
        }
        return pages;
    }

    String render() {
        List<Document> active = new ArrayList<>();
        List<Document> finished = new ArrayList<>();
        List<Document> unstarted = new ArrayList<>();
        for (int index = 0; index < catalog.length(); index++) {
            JSONObject item = catalog.optJSONObject(index);
            if (item == null) {
                continue;
            }
            String path = item.optString("path");
            if (!LibraryImport.isReadingPath(path)) {
                continue;
            }
            if (!item.optBoolean("bundled") && !new File(importedLibrary, path).isFile()) {
                continue;
            }
            appendDocument(path, item.optString("title"), item.optString("group"), item.optInt("pages"),
                    active, finished, unstarted);
        }
        for (PersonalPdfStore.Document item : personal.documents()) {
            appendDocument(item.path, item.title, PersonalPdfStore.GROUP, item.pages, active, finished, unstarted);
        }
        Collections.sort(active, (first, second) -> Long.compare(second.lastRead, first.lastRead));
        int total = active.size() + finished.size() + unstarted.size();
        StringBuilder html = new StringBuilder(7500)
                .append("<!doctype html><html lang='en'><head><meta charset='utf-8'>")
                .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
                .append("<title>Reading tracker</title><style>")
                .append(":root{color-scheme:light;background:#f6f4ed;color:#202b25;font:17px/1.55 system-ui,sans-serif}")
                .append("body{max-width:760px;margin:auto;padding:26px 20px 56px}")
                .append("h1,h2{font-family:Georgia,serif;color:#174b3b;line-height:1.15}")
                .append("h1{font-size:clamp(2rem,8vw,3rem);margin:24px 0 10px}h2{font-size:1.4rem;margin:24px 0 10px}")
                .append("a{color:#145b48;text-underline-offset:.16em}p{margin:5px 0}.detail{color:#485a51;font-size:.9rem}")
                .append(".card{background:#fffdf8;border:1px solid #dbd7c9;border-radius:12px;padding:14px 16px;margin:10px 0}")
                .append(".primary{display:inline-block;background:#174b3b;color:white;padding:10px 15px;border-radius:8px;text-decoration:none}")
                .append("progress{display:block;width:100%;height:10px;margin:10px 0;accent-color:#23725a}")
                .append("summary{cursor:pointer}.short-list li{margin:8px 0}")
                .append("</style></head><body><nav aria-label='Reader'><a href='/index.html'>Library</a>")
                .append(" · <a href='/add-pdf'>Add a PDF</a> · <a href='/videos.html'>YouTube examples</a>")
                .append("</nav><main><h1>Reading tracker</h1>")
                .append("<p><strong>").append(finished.size()).append(" of ").append(total).append(" PDFs finished</strong>")
                .append(" · ").append(active.size()).append(" in progress</p>")
                .append("<p class='detail'>Pages opened are counted once. Mark a PDF finished when you’re done.</p>");
        if (!active.isEmpty()) {
            Document latest = active.get(0);
            html.append("<section class='card'><p class='detail'>Continue reading</p><p><strong>")
                    .append(escape(latest.title)).append("</strong></p><a class='primary' href='")
                    .append(pdfLink(latest.path)).append("'>Resume on page ").append(latest.page + 1)
                    .append("</a></section><h2>In progress</h2>");
            for (Document document : active) {
                appendCard(html, document, false);
            }
        } else if (finished.isEmpty()) {
            html.append("<p>Open a PDF to start tracking your reading.</p>");
        }
        if (!finished.isEmpty()) {
            html.append("<h2>Finished</h2>");
            for (Document document : finished) {
                appendCard(html, document, true);
            }
        }
        if (!unstarted.isEmpty()) {
            html.append("<details><summary>Not started (").append(unstarted.size())
                    .append(")</summary><ul class='short-list'>");
            for (Document document : unstarted) {
                html.append("<li><a href='").append(pdfLink(document.path)).append("'>")
                        .append(escape(document.title)).append("</a><br><small class='detail'>")
                        .append(escape(document.group)).append("</small></li>");
            }
            html.append("</ul></details>");
        }
        return html.append("</main></body></html>").toString();
    }

    private void appendDocument(String path, String title, String group, int defaultCount, List<Document> active,
                                List<Document> finished, List<Document> unstarted) {
        int total = preferences.getInt(PAGE_COUNT + path, defaultCount);
        if (total < 1) {
            return;
        }
        int count = pagesOpened(path, total).cardinality();
        Document document = new Document(path, title, group, total, count,
                Math.max(0, Math.min(savedPage(path), total - 1)), preferences.getLong(LAST_READ + path, 0));
        if (preferences.getBoolean(FINISHED + path, false)) {
            finished.add(document);
        } else if (count > 0) {
            active.add(document);
        } else {
            unstarted.add(document);
        }
    }

    private void appendCard(StringBuilder html, Document document, boolean finished) {
        html.append("<article class='card'><p class='detail'>").append(escape(document.group))
                .append("</p><p><a href='").append(pdfLink(document.path)).append("'><strong>")
                .append(escape(document.title)).append("</strong></a></p><p class='detail'>")
                .append(document.opened).append(" of ").append(document.total).append(" pages opened")
                .append(" · Last page ").append(document.page + 1).append("</p>")
                .append("<progress aria-label='Pages opened' value='").append(document.opened)
                .append("' max='").append(document.total).append("'></progress><a href='")
                .append(finished ? "/unfinish?document=" : "/finish?document=")
                .append(escape(Uri.encode(document.path))).append("'>")
                .append(finished ? "Move back to in progress" : "Mark as finished").append("</a></article>");
    }

    private static String pdfLink(String path) {
        return "/" + escape(Uri.encode(path, "/"));
    }

    private static String escape(String text) {
        return TextUtils.htmlEncode(text);
    }

    private static final class Document {
        final String path;
        final String title;
        final String group;
        final int total;
        final int opened;
        final int page;
        final long lastRead;

        Document(String path, String title, String group, int total, int opened, int page, long lastRead) {
            this.path = path;
            this.title = title;
            this.group = group;
            this.total = total;
            this.opened = opened;
            this.page = page;
            this.lastRead = lastRead;
        }
    }
}
