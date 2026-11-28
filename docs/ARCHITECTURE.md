# Architecture and tech stack

The reader is a single Android application that uses a native PDF screen and local HTML for the library, tracker and guides.

```mermaid
flowchart LR
    Files[PDF files and metadata] --> Stage[Python asset generator]
    Guides[HTML guides] --> Stage
    Stage --> Assets[PDFs, catalogue, HTML and link index]
    Assets --> APK[Signed Android APK]
    APK --> Reader[Android reader]
    Picker[Android file picker] --> Personal[App-private PDF store]
    Personal --> Reader
    Reader --> Progress[On-device progress]
    Reader --> Browser[Chrome or system browser]
```

## Stack

| Layer | Technology |
| --- | --- |
| App | Java, Android SDK and a native `PdfRenderer` screen |
| Guides and tracker | Local HTML and CSS served through Android WebView |
| Device files | Android Storage Access Framework and app-private files |
| Progress | Android `SharedPreferences` keyed by document path |
| Content preparation | Python, pypdf, PDFium through pypdfium2, and ReportLab for the Field Guide |
| APK build | PowerShell, javac, D8, AAPT2, zipalign and apksigner |

The app has no backend or account. It uses the Android file picker for personal imports and hands external HTTP and HTTPS links to Chrome, with the system browser as fallback. The guides and tracker work offline.

## Modules and boundaries

- **`ReaderActivity`** handles navigation, launches the file picker, displays PDFs, and redirects external links. It uses the original PDF renderer and zoom/page controls for every document type.
- **`ReadingTracker`** calculates per-document progress and renders the tracker. A last-page bookmark from an older app becomes a saved reading position. A page counts once after rendering successfully. Completion is recorded when you mark a PDF finished.
- **`PersonalPdfStore`** copies, validates and indexes your selected PDFs. It calculates a SHA-256 ID while copying, validates that Android can open the PDF, and installs its file and metadata together. Personal files and legacy ZIP imports use separate storage.
- **`LibraryImport`** handles the original ZIP collection. It validates paths and stages the replacement before installing the archive.
- **`library_content.py`** resolves the reference manifests, NCERT chapter list and PDFs in the additional content folder.
- **`pdf_index.py`** extracts PDF page counts and outbound links. It does not rewrite PDF bytes.
- **`prepare_library.py`** creates the reading catalogue, library view and link index before replacing the generated assets. The existing optional ZIP catalogue and its link metadata remain available even when those third-party PDF files are absent from the source checkout.

## Content data

Build output under `build/assets/` includes:

| File | Contents |
| --- | --- |
| `index.html`, `police.html`, `videos.html` | Local reader pages |
| `reading-catalog.json` | One row per known PDF with path, title, group, page count and bundled flag |
| `pdf-links.json` | Outbound links by document path and one-based PDF page number |
| PDF paths from the catalogue | Unmodified copies of bundled files |

The bundled path is also the progress identifier, so a title change is safe. A personal document is stored under a digest-based ID. Progress records the last page, a bit set of opened pages, completion status and recent activity. It remains local to the installed app.

[Android’s Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
