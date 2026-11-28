"""Build Android assets from the reading guides and PDF library data."""

from collections import defaultdict
from html import escape
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.parse import quote
import json
import shutil

from library_content import bundled_documents, load_json
from pdf_index import index_pdf


ROOT = Path(__file__).resolve().parent


def document_link(item):
    result = f'<a href="{quote(item["path"])}">{escape(item["title"])}</a>'
    if item.get("source"):
        result += f' <small>· <a href="{escape(item["source"], quote=True)}">Source</a></small>'
    if item.get("license") and item.get("section") != "ncert":
        result += f' <small>· {escape(item["license"])}</small>'
    return f"<li>{result}</li>"


def grouped_links(documents):
    groups = defaultdict(list)
    for item in documents:
        groups[item["group"]].append(document_link(item))
    return "".join(
        f'<details><summary>{escape(group)}</summary><ul>{"".join(links)}</ul></details>'
        for group, links in groups.items()
    )


def build_guide(library, documents):
    guide = (library / "00 START HERE.html").read_text(encoding="utf-8")
    guide = guide.replace(
        "</header>",
        '<nav aria-label="Reading tools"><a href="progress.html"><strong>Reading tracker</strong></a>'
        ' · <a href="add-pdf"><strong>Add a PDF</strong></a>'
        ' · <a href="videos.html"><strong>YouTube examples</strong></a></nav></header>',
        1,
    )
    references = "".join(document_link(item) for item in documents if not item.get("section"))
    chapters = grouped_links(item for item in documents if item.get("section") == "ncert")
    additional = grouped_links(item for item in documents if item.get("section") == "additional")
    first_section = (
        '<section><h2>Offline PDFs included</h2>'
        '<p>Start with the <strong>Citizen’s field guide</strong> for practical examples. '
        'Use <strong>Links</strong> in a bundled PDF to send web addresses on that page to Chrome.</p>'
        '<p class="sources">The original Gazette editions accompany the reader’s original commentary. '
        'Use current official text for amendments and commencement details.</p>'
        f'<ul>{references}</ul>'
        '<h3>NCERT textbook chapters</h3>'
        '<p class="sources">Unmodified PDFs published by NCERT on DIKSHA under '
        '<a href="https://creativecommons.org/licenses/by-nc-nd/4.0/">CC BY-NC-ND 4.0</a>.</p>'
        f'{chapters}'
        + (f'<h3>Additional PDFs</h3>{additional}' if additional else '')
        + '</section>'
    )
    guide = guide.replace("<main>", "<main>" + first_section, 1)
    guide = guide.replace(
        "<h2>Your downloaded library</h2>",
        '<h2>Optional personal library</h2><details><summary>Browse textbook and reference catalogue</summary>',
    )
    guide = guide.replace(
        "<p>Open any entry below to read the downloaded PDF.</p>",
        '<p><a href="import">Import India Citizen Library.zip</a> to read the archived reference PDFs. '
        'Use <a href="add-pdf">Add a PDF</a> to add a single document from your phone.</p>',
    )
    return guide.replace("</section>\n</main>", "</details></section>\n</main>", 1)


def stage_assets(repo):
    library = repo / "reader"
    build = repo / "build"
    build.mkdir(exist_ok=True)
    if build.resolve() != repo / "build":
        raise ValueError("The generated build directory must stay inside the repository")
    destination = build / "assets"
    documents = bundled_documents(repo)
    # Keep the optional ZIP catalogue available when its PDFs are absent from the checkout.
    optional = load_json(repo / "content/optional-library.json")
    catalog = list(optional["catalog"])
    links = dict(optional["links"])
    with TemporaryDirectory(prefix="catalog-", dir=build) as scratch:
        staging = Path(scratch) / "assets"
        staging.mkdir()
        for item in documents:
            path = item["path"]
            pdf = library / path
            pages, page_links = index_pdf(pdf)
            if page_links:
                links[path] = page_links
            catalog.append({
                "path": path, "title": item["title"], "group": item["group"],
                "pages": pages, "bundled": True,
            })
            asset = staging / path
            asset.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(pdf, asset)
        (staging / "index.html").write_text(build_guide(library, documents), encoding="utf-8")
        for name in ("police.html", "videos.html"):
            shutil.copyfile(library / name, staging / name)
        for name, payload in (("pdf-links.json", links), ("reading-catalog.json", catalog)):
            (staging / name).write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
        # Build a complete replacement first so failed indexing leaves the last usable assets in place.
        previous = Path(scratch) / "previous"
        if destination.exists():
            if destination.resolve() != build / "assets":
                raise ValueError("The generated assets directory must stay inside the build directory")
            destination.rename(previous)
        try:
            staging.rename(destination)
        except OSError:
            if previous.exists():
                previous.rename(destination)
            raise
    print(f"Staged {len(documents)} bundled PDFs and {len(catalog)} catalogue entries.")


if __name__ == "__main__":
    stage_assets(ROOT)
