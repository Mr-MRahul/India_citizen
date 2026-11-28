from pathlib import Path
from xml.sax.saxutils import escape
import os

from reportlab.lib.colors import HexColor
from reportlab.lib.enums import TA_LEFT
from reportlab.lib.styles import ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen.canvas import Canvas
from reportlab.platypus import Paragraph

out = Path(__file__).resolve().parent / "reader/01 Books/00 Citizens Field Guide.pdf"
fonts = Path(os.environ["WINDIR"]) / "Fonts"
pdfmetrics.registerFont(TTFont("Segoe", fonts / "segoeui.ttf"))
pdfmetrics.registerFont(TTFont("SegoeBold", fonts / "segoeuib.ttf"))
green, ink, muted, paper = map(HexColor, ["#174B3B", "#24352E", "#4D6258", "#F8F5EB"])
width, height = 390, 620

pages = [
    (
        "Government and voting", "Who can fix a problem, and who makes the rules?",
        [
            ("Find the responsible level", "Parliament makes Union laws. State legislatures make state laws within the constitutional division of powers. Municipalities and panchayats handle local functions assigned under state law. For a streetlight or a damaged road, first identify who maintains that stretch."),
            ("Trace a policy announcement", "Pick a Bill in Parliament. Find its latest text, its progress through each House and any date it takes effect. A headline about a proposal, a passed Act, and a commencement notification describe different stages."),
            ("Check your electoral roll", "Look up your current constituency and your entry on the electoral roll. If you moved, check the Election Commission’s services for updating the entry. Candidate information, including affidavits, is another useful starting point."),
            ("Read the Constitution alongside the example", "Read the Preamble, Part III on rights, Part IV on Directive Principles, Article 51A on duties and the parts on panchayats and municipalities. Articles 32 and 226 help explain constitutional remedies."),
        ],
        [("Election Commission voter services", "https://voters.eci.gov.in/"), ("Parliament of India", "https://sansad.in/")]
    ),
    (
        "Records and complaints", "A simple decision can save you weeks of follow-up.",
        [
            ("Request an existing record through RTI", "If you want to understand a delayed road repair, request records such as the work order, scheduled completion date and any inspection report held by the authority. Identify the office that holds the records and check its applicable filing rules."),
            ("Ask for action through a grievance channel", "If you want the road repaired, give the responsible office the location, the problem, any dates and the action you want. Keep the complaint reference and later replies in the same place."),
            ("Build a consumer complaint", "Suppose a newly purchased mixer fails and the seller rejects your request. Keep the invoice, warranty, photos and correspondence. Write a short timeline and state the remedy you are asking for. The National Consumer Helpline helps with pre-litigation grievances. e-Jagriti is the portal for formal Consumer Commission filings."),
            ("Keep a copy of what you submit", "Save the exact request, its attachments and the acknowledgement. For a problem with a state or local body, check that authority’s procedures and portals."),
        ],
        [("Central RTI portal", "https://rtionline.gov.in/"), ("National Consumer Helpline", "https://consumerhelpline.gov.in/"), ("e-Jagriti", "https://e-jagriti.gov.in/")]
    ),
    (
        "Police and everyday disputes", "Small disputes can take a different legal course when the facts change.",
        [
            ("If an argument turns physical", "Step away, seek medical care if needed, and write down the sequence of events. A shove, an injury, blocking an exit, threats or deliberate damage can each raise different questions under the BNS. Keep original messages, receipts and witness details."),
            ("If you are reporting an offence", "Ask how the report was recorded and keep the reference. BNSS section 173 governs reporting cognizable offences, including reporting outside the local station’s area. Section 174 covers the route for non-cognizable offences, where a Magistrate’s order is generally needed to investigate."),
            ("If police contact you", "Ask for the officer’s name, station and case reference. Clarify whether you are being contacted as a witness or suspect. Keep any written notice and seek legal advice promptly. If arrested, ask for written grounds in a language you understand, to inform someone you trust, and to meet an advocate during interrogation."),
            ("Know the help numbers", "Call 112 for emergencies. For suspected financial cyber fraud, promptly alert your bank or payment provider and report through 1930. Call NALSA at 15100 for legal aid."),
        ],
        [("NCRB guide to criminal procedure", "https://www.ncrb.mha.gov.in/uploads/SankalanPortal/ChaptersBNSS.html"), ("NALSA legal aid", "https://nalsa.gov.in/legal-aid/")]
    ),
    (
        "Taxes, invoices and money", "Learn from the financial records you already see.",
        [
            ("Follow the money on a payslip", "Mark gross pay, deductions and take-home pay. TDS is tax deducted at source. Keep salary records and compare tax deductions with the information available on the income-tax portal. An ITR is the return you submit for the relevant year."),
            ("Choose the year before looking up the form", "Income earned in financial year 2025–26 falls under the 1961 Act and is reported for assessment year 2026–27. Income earned in financial year 2026–27 is covered by the 2025 Act for tax year 2026–27. Check the department’s current forms and instructions when filing."),
            ("Read a GST invoice", "Suppose the taxable price is ₹1,000 and the assumed GST rate is 18%. For this example of an intra-state sale, the GST is ₹180, made up of ₹90 CGST and ₹90 SGST. The invoice total is ₹1,180. Real rates depend on what is supplied and when."),
            ("Read a budget table", "Compare a Budget Estimate, a Revised Estimate and an Actual figure for the same spending item. This shows how the initial plan compares with updated expectations and recorded expenditure."),
        ],
        [("Income-tax returns guidance", "https://www.incometax.gov.in/iec/foportal/help/all-topics/e-filing-services/income-tax-returns"), ("GST Council", "https://www.gstcouncil.gov.in/faq")]
    )
]

doc = Canvas(str(out), pagesize=(width, height))
doc.setTitle("Citizen’s Field Guide")
doc.setAuthor("India Citizen Reader")

def paragraph(text, y, size, leading, color, bold=False):
    style = ParagraphStyle("body", fontName="SegoeBold" if bold else "Segoe", fontSize=size, leading=leading, textColor=color, alignment=TA_LEFT)
    section = Paragraph(text, style)
    _, depth = section.wrap(width - 58, height)
    section.drawOn(doc, 29, y - depth)
    return y - depth

for number, (title, intro, blocks, sources) in enumerate(pages, 1):
    doc.setFillColor(paper)
    doc.rect(0, 0, width, height, fill=1, stroke=0)
    doc.setFillColor(green)
    doc.rect(0, height - 7, width, 7, fill=1, stroke=0)
    paragraph("CITIZEN’S FIELD GUIDE", 586, 10, 12, green, True)
    y = paragraph(escape(title), 561, 24, 28, green, True)
    y = paragraph(escape(intro), y - 7, 11.5, 15, muted) - 18
    for heading, body in blocks:
        y = paragraph(escape(heading), y, 12.2, 15, green, True)
        y = paragraph(escape(body), y - 2, 11.1, 15, ink) - 12
    for label, url in sources:
        y = paragraph(f'<link href="{escape(url)}" color="#174B3B"><u>{escape(label)}</u></link>', y, 9.5, 13, green)
    assert y > 44, (title, y)
    doc.setStrokeColor(HexColor("#CDBE9E"))
    doc.line(29, 41, width - 29, 41)
    doc.setFont("Segoe", 9)
    doc.setFillColor(muted)
    doc.drawString(29, 26, "India Citizen Reader  ·  November 2026")
    doc.drawRightString(width - 29, 26, str(number))
    doc.showPage()

doc.save()
