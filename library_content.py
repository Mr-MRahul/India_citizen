"""Resolve bundled PDFs and their presentation metadata from repository content."""

from pathlib import Path
from urllib.parse import urlsplit
import json


def load_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def bundled_documents(repo):
    library = repo / "reader"
    references = load_json(repo / "content/bundled-references.json")
    chapters = [
        {
            "path": f"01 Books/06 DIKSHA NCERT/{item['book']}/Chapter {item['chapter']:02}.pdf",
            "title": item["title"],
            "group": item["book"],
            "source": item["source"],
            "license": item["license"],
            "section": "ncert",
        }
        for item in load_json(repo / "diksha_chapters.json")
    ]
    extra = library / "05 Additional PDFs"
    # Keep the relative path stable so title and category changes preserve reading progress.
    overrides_path = repo / "content/additional-metadata.json"
    overrides = load_json(overrides_path) if overrides_path.exists() else {}
    added = []
    for pdf in sorted(extra.rglob("*")):
        if not pdf.is_file() or pdf.suffix.lower() != ".pdf":
            continue
        relative = pdf.relative_to(extra).as_posix()
        path = pdf.relative_to(library).as_posix()
        group = "Additional PDFs" if pdf.parent == extra else str(pdf.parent.relative_to(extra)).replace("\\", " / ")
        metadata = overrides.get(relative, {})
        added.append({
            "path": path,
            "title": metadata.get("title", pdf.stem),
            "group": metadata.get("group", group),
            "source": metadata.get("source"),
            "license": metadata.get("license"),
            "section": "additional",
        })
    documents = [*references, *chapters, *added]
    seen = set()
    for item in documents:
        path = item["path"]
        pdf = (library / path).resolve()
        parts = Path(path).parts
        if (not pdf.is_relative_to(library.resolve()) or not pdf.is_file() or len(parts) not in range(2, 6)
                or any(part in (".", "..") or ":" in part or "\\" in part for part in parts)
                or path.lower() in seen):
            raise ValueError(f"Missing, unsafe or duplicate PDF path: {path}")
        seen.add(path.lower())
        for field in ("title", "group"):
            if not isinstance(item[field], str) or not item[field].strip():
                raise ValueError(f"{path}: {field} must be a non-empty string")
        source = item.get("source")
        if source:
            uri = urlsplit(source)
            if uri.scheme not in ("http", "https") or not uri.hostname:
                raise ValueError(f"{path}: source must be an HTTP or HTTPS URL")
    return documents
