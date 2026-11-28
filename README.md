# India Citizen Reader

India Citizen Reader is an offline Android app for reading about Indian government, the Constitution, everyday law, taxes and money. It ships with 40 PDFs, a citizen’s field guide, police-case examples and links to official YouTube videos. The reading tracker stores your last page, distinct pages opened and completion status on your phone.

Download the signed Android app from [GitHub Releases](https://github.com/Mr-MRahul/India_citizen/releases/latest).

## Add a PDF

- **On your phone** — Tap **Add a PDF**, select a PDF from Android’s file picker, then find it in **Reading tracker** under **My PDFs**. The app keeps its own offline copy.
- **In the app package** — Drop a PDF you can bundle into `reader/05 Additional PDFs/`. A subfolder becomes a category. Run `python prepare_library.py` and build again. The PDF appears under **Additional PDFs** and in the tracker.

See [Adding PDFs](docs/ADDING_PDFS.md) for metadata, URL indexing, file limits and examples.

## Build and maintain

- [Build and signing](docs/BUILD.md) covers dependencies, PowerShell commands, versioning and updating an installed copy.
- [Architecture and tech stack](docs/ARCHITECTURE.md) explains the source modules, generated assets, Android storage and content flow.
- [PDF sources and reuse terms](docs/CONTENT_SOURCES.md) records the provenance of the bundled library.

| Path | Role |
| --- | --- |
| `android/` | Android manifest, app code and resources |
| `reader/` | Guides and PDF source files |
| `content/` | Bundled reference metadata and optional archive inventory |
| `diksha_chapters.json` | Direct source, title and license for every bundled NCERT chapter |
| `prepare_library.py` | Generates the app’s library, reading catalogue and PDF link index |
| `build-apk.ps1` | Compiles, packages, aligns, signs and verifies the APK |

The repository and project archive include the 40 bundled PDFs needed to rebuild the app. The optional personal reading archive and signing key are kept separately.
