"""Extract PDF page counts and external links without modifying the documents."""

from urllib.parse import urlsplit
import re

from pypdf import PdfReader
from pypdfium2 import PdfDocument


URL_PATTERN = re.compile(r"\b(?:https?://|www\.)[^\s<>\u201c\u201d\"']+", re.I)


def web_url(value):
    text = str(value).strip().rstrip(".,;:)]}")
    if text.lower().startswith("www."):
        text = "https://" + text
    try:
        parsed = urlsplit(text)
        if (parsed.scheme.lower() in ("http", "https") and parsed.hostname
                and "." in parsed.hostname and not any(c.isspace() for c in text)):
            return text
    except ValueError:
        pass
    return None


def index_pdf(pdf):
    page_links = {}
    with pdf.open("rb") as stream, PdfDocument(str(pdf)) as rendered:
        reader = PdfReader(stream)
        total = len(reader.pages)
        if total < 1:
            raise ValueError(f"PDF has no pages: {pdf}")
        for number, page in enumerate(reader.pages, 1):
            links = set()
            # A clickable annotation can point to a URL that never appears in the page text.
            for reference in page.get("/Annots", []):
                try:
                    action = reference.get_object().get("/A")
                    if action:
                        link = web_url(action.get_object().get("/URI", ""))
                        if link:
                            links.add(link)
                except (AttributeError, ValueError, TypeError):
                    continue
            rendered_page = rendered.get_page(number - 1)
            try:
                text_page = rendered_page.get_textpage()
                try:
                    links.update(filter(None, (
                        web_url(match.group()) for match in URL_PATTERN.finditer(text_page.get_text_bounded())
                    )))
                finally:
                    text_page.close()
            finally:
                rendered_page.close()
            if links:
                page_links[number] = sorted(links)
    return total, page_links
