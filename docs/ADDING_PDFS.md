# Adding PDFs

## Add a personal copy on Android

1. Open India Citizen Reader and tap **Add a PDF**.
2. Select a readable, password-free PDF using Android’s file picker. The per-file import limit is 512 MiB.
3. The app opens its offline copy. Return to **Reading tracker** to resume it, check its progress or mark it finished. Personal entries are labelled **My PDFs**.

The app identifies identical files by their bytes. Selecting the same file again opens the existing copy and its saved page. Selecting a changed edition creates a separate entry. The optional `India Citizen Library.zip` remains a separate import for the original reading collection.

## Include a PDF in the next APK

Copy a document you have permission to bundle into:

```text
reader/
└── 05 Additional PDFs/
    └── Local government/
        └── How municipal budgets work.pdf
```

Run `python prepare_library.py` and rebuild the APK using [Build and signing](BUILD.md). The new file appears in both **Additional PDFs** and **Reading tracker**. It can be nested under up to three category folders. The PDF’s filename becomes its title by default. You can keep the visible title separate from the file path by adding metadata.

### Optional metadata

Edit `content/additional-metadata.json`. Keys are paths relative to `reader/05 Additional PDFs/`, with forward slashes. Each entry may provide `title`, `group`, `source` and `license`. The source must be an HTTP or HTTPS link.

```json
{
  "Local government/How municipal budgets work.pdf": {
    "title": "How municipal budgets work",
    "group": "Local government",
    "source": "https://example.org/municipal-budget-guide",
    "license": "CC BY 4.0"
  }
}
```

The generator indexes clickable HTTP and HTTPS annotations and recognizable web addresses in extractable PDF text. **Links** shows the results for the current page and opens them in Chrome when installed. Scanned pages require a text layer or annotations for indexing. PDFs added on the phone can be read and tracked. They do not get the build-time URL index.

Keep a bundled PDF’s relative path stable when editing its title or grouping so existing reading progress follows it. Use a distinct filename for a new edition if you want to track the editions separately. To remove a bundled PDF, remove it from the source folder and rebuild. The generator replaces the generated assets so removed files are excluded.
