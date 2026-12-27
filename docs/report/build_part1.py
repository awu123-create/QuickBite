from pathlib import Path

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_ALIGN_VERTICAL, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_TAB_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt

from report_lib import (
    add_page_field,
    set_cell_margins,
    set_cell_shading,
    set_font,
    set_para_border,
    set_repeat_header,
    set_row_cant_split,
    set_table_borders,
    set_table_fixed,
    set_table_width,
)

ROOT = Path(__file__).parent
OUT = ROOT / "QuickBite_Part1_Requirements_Analysis_and_Use_Cases.docx"
GREEN = "1F7A5C"
DARK = "123B2E"
INK = "1F2937"
MUTED = "5B6F65"
LIGHT = "EAF4EF"
PALE = "F5FAF7"
BORDER = "CFE0D6"
FONT = "Times New Roman"
HEAD = "Arial"

doc = Document()
section = doc.sections[0]
section.page_width = Cm(21.0)
section.page_height = Cm(29.7)
section.top_margin = Cm(2.0)
section.bottom_margin = Cm(1.9)
section.left_margin = Cm(2.2)
section.right_margin = Cm(2.2)
section.header_distance = Cm(1.0)
section.footer_distance = Cm(0.85)
W = 16.2


def rich(p, text, size=10.5, color=INK, bold=False, italic=False, font=FONT):
    import re

    for part in re.split(r"(\*\*.+?\*\*|`.+?`)", text):
        if not part:
            continue
        if part.startswith("**") and part.endswith("**"):
            run = p.add_run(part[2:-2])
            set_font(run, font, size, bold=True, italic=italic, color=color)
        elif part.startswith("`") and part.endswith("`"):
            run = p.add_run(part[1:-1])
            set_font(run, "Consolas", size - 0.8, color="9A3412")
        else:
            run = p.add_run(part)
            set_font(run, font, size, bold=bold, italic=italic, color=color)
    return p


# Header and footer
header = section.header
hp = header.paragraphs[0]
hp.paragraph_format.space_before = Pt(0)
hp.paragraph_format.space_after = Pt(2)
hp.paragraph_format.tab_stops.add_tab_stop(Cm(W), WD_TAB_ALIGNMENT.RIGHT)
run = hp.add_run("QuickBite  ·  Requirements Analysis and Use Cases")
set_font(run, FONT, 8.5, color=MUTED)
run = hp.add_run("\tPart 1")
set_font(run, FONT, 8.5, color=MUTED)
set_para_border(hp, "bottom", BORDER, 6, 2)

footer = section.footer
fp = footer.paragraphs[0]
fp.paragraph_format.space_before = Pt(0)
fp.paragraph_format.space_after = Pt(0)
fp.paragraph_format.tab_stops.add_tab_stop(Cm(W), WD_TAB_ALIGNMENT.RIGHT)
run = fp.add_run("Database Systems  ·  Group Project")
set_font(run, FONT, 8, color=MUTED)
run = fp.add_run("\tPage ")
set_font(run, FONT, 8, color=MUTED)
add_page_field(fp, "PAGE", size=8)
run = fp.add_run(" of ")
set_font(run, FONT, 8, color=MUTED)
add_page_field(fp, "NUMPAGES", size=8)

settings = doc.settings.element
if settings.find(qn("w:updateFields")) is None:
    el = OxmlElement("w:updateFields")
    el.set(qn("w:val"), "true")
    settings.append(el)


def p(text="", size=10.5, color=INK, bold=False, italic=False, space_after=3.5, space_before=0,
      align=None, keep=False):
    par = doc.add_paragraph()
    par.paragraph_format.space_after = Pt(space_after)
    par.paragraph_format.space_before = Pt(space_before)
    par.paragraph_format.line_spacing = 1.22
    par.paragraph_format.first_line_indent = Cm(0)
    if align == "justify":
        par.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    elif align == "center":
        par.alignment = WD_ALIGN_PARAGRAPH.CENTER
    if keep:
        par.paragraph_format.keep_with_next = True
    rich(par, text, size=size, color=color, bold=bold, italic=italic)
    return par


def bullet(text, size=10.2):
    par = doc.add_paragraph()
    par.paragraph_format.left_indent = Cm(0.62)
    par.paragraph_format.first_line_indent = Cm(-0.38)
    par.paragraph_format.space_after = Pt(2)
    par.paragraph_format.line_spacing = 1.18
    run = par.add_run("•  ")
    set_font(run, FONT, size, bold=True, color=GREEN)
    rich(par, text, size=size)
    return par


def h1(text, before=15):
    par = doc.add_paragraph()
    par.paragraph_format.space_before = Pt(before)
    par.paragraph_format.space_after = Pt(5)
    par.paragraph_format.keep_with_next = True
    par.paragraph_format.line_spacing = 1.15
    run = par.add_run(text)
    set_font(run, HEAD, 13.5, bold=True, color=DARK)
    set_para_border(par, "bottom", GREEN, 7, 3)
    return par


def h2(text):
    par = doc.add_paragraph()
    par.paragraph_format.space_before = Pt(9)
    par.paragraph_format.space_after = Pt(3)
    par.paragraph_format.keep_with_next = True
    run = par.add_run(text)
    set_font(run, HEAD, 11, bold=True, color=GREEN)
    return par


def caption(text):
    par = doc.add_paragraph()
    par.alignment = WD_ALIGN_PARAGRAPH.CENTER
    par.paragraph_format.space_before = Pt(2)
    par.paragraph_format.space_after = Pt(7)
    par.paragraph_format.line_spacing = 1.0
    run = par.add_run(text)
    set_font(run, FONT, 8.8, color=MUTED)
    return par


def table(headers, rows, widths, font_size=8.6, caption_text=None, first_col_bold=False,
          center=False, header=True):
    ncols = len(headers) if headers else len(rows[0][0])
    table_obj = doc.add_table(rows=0, cols=ncols)
    table_obj.alignment = WD_TABLE_ALIGNMENT.CENTER
    table_obj.autofit = False
    set_table_fixed(table_obj)
    set_table_width(table_obj, sum(widths))
    set_table_borders(table_obj, BORDER, 4)
    if header and headers:
        hdr = table_obj.add_row()
        set_repeat_header(hdr)
        set_row_cant_split(hdr)
        for i, text in enumerate(headers):
            cell = hdr.cells[i]
            cell.width = Cm(widths[i])
            set_cell_shading(cell, GREEN)
            set_cell_margins(cell, 55, 55, 80, 80)
            cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
            par = cell.paragraphs[0]
            par.paragraph_format.space_before = Pt(0)
            par.paragraph_format.space_after = Pt(0)
            par.paragraph_format.line_spacing = 1.0
            run = par.add_run(text)
            set_font(run, HEAD, 8.4, bold=True, color="FFFFFF")
    for ridx, row in enumerate(rows):
        tr = table_obj.add_row()
        set_row_cant_split(tr)
        fill = PALE if ridx % 2 == 1 else None
        for cidx, value in enumerate(row):
            cell = tr.cells[cidx]
            cell.width = Cm(widths[cidx])
            if fill:
                set_cell_shading(cell, fill)
            set_cell_margins(cell, 42, 42, 75, 75)
            cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
            par = cell.paragraphs[0]
            par.paragraph_format.space_before = Pt(0)
            par.paragraph_format.space_after = Pt(0)
            par.paragraph_format.line_spacing = 1.1
            if center or cidx == 0 and first_col_bold:
                if center:
                    par.alignment = WD_ALIGN_PARAGRAPH.CENTER
            for j, line in enumerate(str(value).split("\n")):
                if j > 0:
                    par = cell.add_paragraph()
                    par.paragraph_format.space_before = Pt(0)
                    par.paragraph_format.space_after = Pt(0)
                    par.paragraph_format.line_spacing = 1.1
                rich(par, line, size=font_size, bold=first_col_bold and cidx == 0)
    if caption_text:
        caption(caption_text)
    else:
        spacer(5)
    return table_obj


def spacer(pt=5):
    par = doc.add_paragraph()
    par.paragraph_format.space_before = Pt(0)
    par.paragraph_format.space_after = Pt(0)
    par.paragraph_format.line_spacing = 1.0
    run = par.add_run("")
    set_font(run, FONT, pt)


def use_case_table(rows):
    table_obj = doc.add_table(rows=0, cols=2)
    table_obj.alignment = WD_TABLE_ALIGNMENT.CENTER
    table_obj.autofit = False
    set_table_fixed(table_obj)
    set_table_width(table_obj, 16.2)
    set_table_borders(table_obj, BORDER, 4)
    for ridx, (label, value) in enumerate(rows):
        tr = table_obj.add_row()
        set_row_cant_split(tr)
        c0, c1 = tr.cells
        c0.width = Cm(3.35)
        c1.width = Cm(12.85)
        set_cell_shading(c0, LIGHT)
        set_cell_margins(c0, 45, 45, 80, 80)
        set_cell_margins(c1, 45, 45, 85, 85)
        c0.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
        c1.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
        par = c0.paragraphs[0]
        par.paragraph_format.space_before = Pt(0)
        par.paragraph_format.space_after = Pt(0)
        par.paragraph_format.line_spacing = 1.1
        run = par.add_run(label)
        set_font(run, HEAD, 8.4, bold=True, color=DARK)
        for j, line in enumerate(str(value).split("\n")):
            par = c1.paragraphs[0] if j == 0 else c1.add_paragraph()
            par.paragraph_format.space_before = Pt(0)
            par.paragraph_format.space_after = Pt(0)
            par.paragraph_format.line_spacing = 1.1
            rich(par, line, size=8.4)
    spacer(7)
    return table_obj


def image(filename, width=15.8, caption_text=None):
    par = doc.add_paragraph()
    par.alignment = WD_ALIGN_PARAGRAPH.CENTER
    par.paragraph_format.space_before = Pt(4)
    par.paragraph_format.space_after = Pt(1)
    par.paragraph_format.keep_with_next = True
    par.add_run().add_picture(str(ROOT / filename), width=Cm(width))
    if caption_text:
        caption(caption_text)
    else:
        spacer(5)


# ------------------------------------------------------------------
# Title block
# ------------------------------------------------------------------
p("DATABASE SYSTEMS  ·  GROUP PROJECT", size=8.8, color=GREEN, bold=True, space_after=4)
p("Part 1 — Requirements Analysis and Use Cases", size=23, color=DARK, bold=True, space_after=2)
p("QuickBite Food Delivery Platform", size=14, color=GREEN, space_after=7)
p("Prepared by Zhang Jinze (Member 1)  ·  Student ID 2024150210  ·  Team QuickBite  ·  December 2026",
  size=9, color=MUTED, space_after=7)
rule = p("", space_after=8)
set_para_border(rule, "bottom", GREEN, 10, 3)
p("This document establishes the requirements baseline for QuickBite, a web-based food ordering and real-time delivery platform. It identifies the stakeholders, defines functional and non-functional requirements, models the use cases for the three user roles, and records user stories, acceptance criteria and traceability to the implemented system. The baseline is derived from the team's project plan and was validated against the 13-table MySQL schema and the REST/SSE contract in the repository.",
  size=9.8, color=INK, italic=True, align="justify", space_after=6)

# ------------------------------------------------------------------
# 1.1 Case study
# ------------------------------------------------------------------
h1("1.1  Case Study and Problem Statement", before=6)
p("QuickBite addresses a common small-scale food-delivery scenario: independent restaurants need a lightweight way to publish menus and receive orders; customers want to discover food and follow delivery without repeated phone calls; and couriers need a fair, live queue of available deliveries. Informal channels such as chat messages, phone calls and spreadsheets make menu changes, order status and delivery coordination difficult to keep consistent.")
p("QuickBite is a browser-based platform with three roles. Customers search stores and dishes, build a cart, check out in two steps (order placement and cashier confirmation), pay, track live status and review delivered orders. Merchants manage their store menu, prepare incoming orders and view sales analytics. Couriers update their availability, claim orders from a live pool and complete pickup and delivery. Each account has exactly one role, and the role determines the workspace and permitted operations.")
p("The case is deliberately rich from a database perspective: it uses 13 normalized InnoDB tables, one-to-many and many-to-many relationships, unique and check constraints, snapshot pricing on order lines, and nine categories of SQL analytics. It therefore demonstrates both Web development concepts and database design in one coherent application.")

# ------------------------------------------------------------------
# 1.2 Stakeholders
# ------------------------------------------------------------------
h1("1.2  Stakeholders, Roles and Goals")
p("The system has three primary actors and one secondary stakeholder group. A visitor may browse the public catalog; registration creates a Customer, Merchant or Courier account. Authentication is shared by all roles and is a precondition for every protected workspace.")
table(
    ["Stakeholder", "Primary goal", "Main concerns"],
    [
        ["Customer", "Discover food, place and pay for an order quickly, follow delivery and review the meal.",
         "Accurate menu and prices, clear order status, simple checkout, reliable delivery address handling."],
        ["Merchant", "Publish and maintain a menu, process incoming orders and understand sales performance.",
         "Control over categories, dishes, images and availability; a live order queue; useful analytics."],
        ["Courier", "Find and claim available deliveries, manage availability and complete delivery.",
         "Fair order pool, clear pickup/delivery information, simple status updates on a small screen."],
        ["Group / Instructor", "Deliver a complete, consistent Web application and an English report that demonstrates database design and SQL skills.",
         "Correctness, security, integrity, traceability between requirements and implementation, and reproducible setup."],
    ],
    widths=[2.7, 7.3, 6.2], font_size=8.5, first_col_bold=True,
    caption_text="Table 1  Stakeholders and their goals",
)

# ------------------------------------------------------------------
# 1.3 Functional requirements
# ------------------------------------------------------------------
h1("1.3  Functional Requirements")
p("Functional requirements are grouped by business capability and assigned a priority. **Must** requirements are required for the course project and the live demo; **Should** requirements improve completeness and usability. The identifiers are used again in the use cases and traceability matrix.")
table(
    ["ID", "Requirement", "Actor", "Priority"],
    [
        ["FR-01", "A visitor can self-register as a Customer, Merchant or Courier with a unique phone number, password and full name. A Merchant also supplies first-store details; a Courier supplies a vehicle type.",
         "Visitor", "Must"],
        ["FR-02", "A registered user can sign in with phone and password. The server verifies the BCrypt hash, creates a session and returns the role; sign-out invalidates the session. Role workspaces and protected APIs reject unauthenticated or wrong-role requests.",
         "All", "Must"],
        ["FR-03", "A signed-in user can view and update their full name and unique phone number. E-mail is optional and read-only after registration.",
         "All", "Must"],
        ["FR-04", "A Customer can list, create, update and delete delivery addresses. The first address is automatically the default; setting another address as default clears the previous default; deleting the default promotes the most recently updated remaining address.",
         "Customer", "Must"],
        ["FR-05", "A Merchant can create, rename, reorder and delete menu categories for an owned store. Categories support at most two levels; a category with child categories or dishes cannot be deleted.",
         "Merchant", "Must"],
        ["FR-06", "A Merchant can create, update, delete and toggle availability of dishes with a name, description, price, image and category. Dish images are uploaded to object storage through the media service; MySQL stores only the controlled path.",
         "Merchant", "Must"],
        ["FR-07", "A visitor or Customer can view store details and the store menu, search stores by city or keyword, and search dishes by keyword. Unavailable dishes remain visible but cannot be added to a cart.",
         "Visitor / Customer", "Must"],
        ["FR-08", "A Customer can add, update quantity and remove items in a cart scoped to one store. Quantities and line totals reflect the current dish price.",
         "Customer", "Must"],
        ["FR-09", "A Customer can check out by choosing an address, entering contact details and an optional remark. The server validates availability, recalculates the total and creates the order, item snapshots and payment record in one transaction.",
         "Customer", "Must"],
        ["FR-10", "A Customer can confirm cashier payment through a two-step lock (PENDING_PAYMENT to PAID). The payment method and payment time are recorded, and the cart is cleared.",
         "Customer", "Must"],
        ["FR-11", "A Customer can list current and historical orders and open an order detail page with a status timeline. Cancellation is allowed only before payment.",
         "Customer", "Must"],
        ["FR-12", "A Merchant can view incoming orders for owned stores, filter them by status and advance an order through PAID, PREPARING and READY. State changes are performed only through the shared order-state service.",
         "Merchant", "Must"],
        ["FR-13", "A Courier can update availability, view READY orders in a live pool, atomically claim one order and advance it through DELIVERING and DELIVERED. Claiming uses a conditional update that must affect exactly one row.",
         "Courier", "Must"],
        ["FR-14", "A Customer receives server-sent events for order status and rider progress. The tracking view loads an initial snapshot and then subscribes to the event stream, re-fetching the snapshot on reconnect.",
         "Customer", "Must"],
        ["FR-15", "A Customer can submit one review per delivered order with a rating, an optional comment and optional images. Review images are stored through the media service.",
         "Customer", "Must"],
        ["FR-16", "An authorized user can view read-only analytics covering the nine required SQL query categories over all 13 tables. The analytics views do not write business tables.",
         "Merchant / Team", "Should"],
        ["FR-17", "Dish and review images are uploaded to MinIO; the database stores only object paths or URLs, never BLOB payloads. Static fallback images keep read-only views usable when MinIO is unavailable.",
         "Merchant / Customer", "Must"],
        ["FR-18", "Every static UI label, button, status badge and table heading supports an EN | ZH (English / Chinese) toggle. English is the default language and all formal deliverables are in English.",
         "All", "Should"],
        ["FR-19", "The server enforces authentication, role and ownership checks on every write and on every private read. Unauthorized requests return 401 or 403; a user can only modify their own profile, addresses, store menu or orders.",
         "All", "Must"],
    ],
    widths=[1.15, 9.55, 3.2, 1.35], font_size=8.2, first_col_bold=False,
    caption_text="Table 2  Functional requirements",
)

# ------------------------------------------------------------------
# 1.4 Non-functional
# ------------------------------------------------------------------
h1("1.4  Non-Functional Requirements")
p("Non-functional requirements define qualities that apply across all features. They are stated as verifiable expectations and are cross-checked by the project architecture, test suite and database migrations.")
table(
    ["ID", "Quality attribute", "Requirement"],
    [
        ["NFR-01", "Security and privacy", "Passwords are stored as BCrypt hashes; sessions use an HttpOnly, SameSite=Lax cookie; all SQL uses prepared/native parameter binding; media paths are validated; private data is protected by ownership checks. No plaintext password or BLOB payload is stored in MySQL."],
        ["NFR-02", "Data integrity", "The schema is normalized to 3NF with primary keys, foreign keys, unique constraints and CHECK constraints. Multi-table writes are transactional; order lines snapshot item name and unit price; addresses maintain exactly one default; courier claiming is atomic."],
        ["NFR-03", "Usability and accessibility", "Each role has a focused workspace; forms use labels, keyboard focus and clear error messages; list/empty/loading/error states are explicit; layouts adapt from desktop to a 390 px viewport; the UI supports English and Chinese."],
        ["NFR-04", "Performance", "Lookups use indexed keys; list and analytics queries avoid unnecessary joins and repeated round trips; live views use a snapshot-plus-SSE pattern so only changed data is pushed."],
        ["NFR-05", "Reliability and consistency", "Transactions roll back as a unit; invalid state transitions are rejected; SSE events are published only after commit; reconnecting clients reload a fresh snapshot; read-only views retain static image fallbacks."],
        ["NFR-06", "Maintainability", "Backend code is split into domain modules with explicit ownership; REST and SSE contracts are maintained in OpenAPI; shared UI, i18n and formatting utilities avoid duplication; CI and architecture tests guard boundaries."],
        ["NFR-07", "Portability and operations", "MySQL 8.4 and MinIO run from Docker Compose; connection and storage settings come from environment variables; the application can be started with one documented command set."],
        ["NFR-08", "Observability", "A health endpoint and a runtime-check page verify that the API and database are reachable; failures are reported with a clear status and a retry action."],
        ["NFR-09", "Documentation and consistency", "Bilingual README and project specification are kept in sync; the English report describes the same requirements, architecture and schema that the application implements."],
    ],
    widths=[1.15, 3.0, 11.1], font_size=8.3,
    caption_text="Table 3  Non-functional requirements",
)

# ------------------------------------------------------------------
# 1.5 Use case model
# ------------------------------------------------------------------
h1("1.5  Use Case Model")
p("Figure 1 provides a role-based overview of the business use cases. All three actors first register or sign in (UC-01); the diagram then focuses on the goals that each authenticated role can pursue. Use cases owned by Member 1 are highlighted; the remaining use cases are owned by the other team members and are included to show the complete interaction scope.")
image("use-case-diagram.png", width=15.9,
      caption_text="Figure 1  Role-based use case overview for QuickBite")

h2("1.5.1  Use case summary")
table(
    ["Use case", "Primary actor", "Goal", "Related requirements"],
    [
        ["UC-01 Register / sign in", "Visitor / all roles", "Create an account and establish an authenticated session.", "FR-01, FR-02, FR-19"],
        ["UC-02 Manage profile and address book", "Customer", "Maintain contact details and delivery addresses.", "FR-03, FR-04"],
        ["UC-03 Manage menu", "Merchant", "Maintain categories, dishes, images and availability.", "FR-05, FR-06, FR-17"],
        ["UC-04 Browse and search", "Customer", "Discover stores and dishes and open a store menu.", "FR-07"],
        ["UC-05 Place order and pay", "Customer", "Build a cart, check out and confirm payment.", "FR-08, FR-09, FR-10, FR-11"],
        ["UC-06 Prepare order", "Merchant", "Process an incoming order to READY.", "FR-12"],
        ["UC-07 Claim and deliver", "Courier", "Claim a READY order and complete delivery.", "FR-13"],
        ["UC-08 Track order", "Customer", "Follow live status and rider progress.", "FR-14"],
        ["UC-09 Submit review", "Customer", "Rate a delivered order and attach optional media.", "FR-15, FR-17"],
        ["UC-10 View analytics", "Merchant / Team", "Inspect sales and operational analytics.", "FR-16"],
        ["UC-11 Update availability", "Courier", "Switch availability for new deliveries.", "FR-13"],
    ],
    widths=[4.7, 3.0, 5.9, 2.6], font_size=8.3,
    caption_text="Table 4  Use case summary",
)

h2("1.5.2  Use case specifications")
p("The following specifications detail the account, profile/address, menu and core ordering flows. Each specification follows the same template: actor, preconditions, trigger, main success scenario, alternative flows and postconditions.", size=9.6, color=MUTED)

use_case_table([
    ("Use case", "**UC-01  Register / sign in**"),
    ("Primary actor", "Visitor; Customer, Merchant or Courier after registration."),
    ("Preconditions", "The visitor has no active session; the phone number is not registered."),
    ("Trigger", "The visitor opens `/login` and selects the sign-in or create-account tab."),
    ("Main success scenario",
     "1. The visitor chooses a role and enters phone, full name, password and optional e-mail.\n"
     "2. A Merchant also enters first-store details; a Courier selects a vehicle type.\n"
     "3. The server validates required fields, password length (8–72), role-specific fields and phone uniqueness.\n"
     "4. The server hashes the password with BCrypt and, in one transaction, writes `app_user` plus the role row (`store` + `merchant_store`, or `courier`).\n"
     "5. The server creates an HttpSession, stores the role and user id, and returns the public user profile.\n"
     "6. The browser is redirected to the role workspace."),
    ("Alternative flows",
     "A1. Invalid or missing field: return 400 and keep the form values.\n"
     "A2. Phone already registered: return 409 and ask for another number.\n"
     "A3. Wrong phone/password at sign-in: return 401 with a generic message."),
    ("Postconditions", "A user and role profile exist; the session is authenticated; the role workspace is available."),
    ("Related requirements", "FR-01, FR-02, FR-19"),
])

use_case_table([
    ("Use case", "**UC-02  Manage profile and address book**"),
    ("Primary actor", "Customer (profile editing is available to all signed-in roles)."),
    ("Preconditions", "The actor is signed in; for address operations the role is CUSTOMER."),
    ("Trigger", "The actor opens `/profile` from the workspace navigation."),
    ("Main success scenario",
     "1. The page loads the current user profile and, for a Customer, the address book.\n"
     "2. The actor edits full name and/or phone and submits; the server validates non-empty values and phone uniqueness.\n"
     "3. The actor creates an address with label, recipient, phone, city and street address; the first address becomes default.\n"
     "4. The actor edits an address, marks it as default, or deletes it; the server checks ownership.\n"
     "5. When a default address is changed, the previous default is cleared; when the default is deleted, the most recently updated remaining address is promoted.\n"
     "6. The page refreshes the profile and address list and shows a success message."),
    ("Alternative flows",
     "A1. Phone is already used by another account: return 409 and keep the form open.\n"
     "A2. Empty/invalid field: return 400 with a field-level explanation.\n"
     "A3. Address does not belong to the customer: return 404/403.\n"
     "A4. Unauthenticated request: emit a sign-in prompt and preserve the return path."),
    ("Postconditions", "The profile is updated and/or the address book is consistent with exactly one default address (when at least one address exists)."),
    ("Related requirements", "FR-03, FR-04, FR-19"),
])

use_case_table([
    ("Use case", "**UC-03  Manage menu**"),
    ("Primary actor", "Merchant."),
    ("Preconditions", "The actor is signed in as MERCHANT and is authorized for the selected store through `merchant_store`."),
    ("Trigger", "The actor opens `/merchant/menu?storeId=<id>`."),
    ("Main success scenario",
     "1. The system loads the store menu snapshot: categories, dishes, images and availability.\n"
     "2. The Merchant creates a top-level category or a second-level category and sets its sort order.\n"
     "3. The Merchant creates a dish in a category with name, description, price and availability.\n"
     "4. The Merchant optionally uploads a dish image; the media service stores the object and returns a controlled path, which is saved on the dish.\n"
     "5. The Merchant edits or deletes a category or dish; the server enforces ownership and deletion rules.\n"
     "6. After each write the page re-renders the full menu snapshot."),
    ("Alternative flows",
     "A1. A third category level is rejected (400).\n"
     "A2. A category that still has child categories or dishes cannot be deleted (409).\n"
     "A3. Invalid price, sort order, name or image path is rejected (400).\n"
     "A4. A different merchant's store or menu resource is rejected (403/404)."),
    ("Postconditions", "The menu and any media reference are persisted; the customer-facing menu reflects the change."),
    ("Related requirements", "FR-05, FR-06, FR-17, FR-19"),
])

use_case_table([
    ("Use case", "**UC-04  Place order and pay**"),
    ("Primary actor", "Customer."),
    ("Preconditions", "The Customer is signed in, the cart contains at least one available dish, and a delivery address exists."),
    ("Trigger", "The Customer opens the cart and proceeds to checkout."),
    ("Main success scenario",
     "1. The Customer selects a delivery address, confirms contact details and optionally enters a remark.\n"
     "2. The server reloads the cart and menu, rejects unavailable items and recalculates the total from current prices.\n"
     "3. In one transaction the server creates the order (status PENDING_PAYMENT), snapshots the item names and unit prices, and creates the payment record.\n"
     "4. The Customer confirms cashier payment; a two-step lock moves the order from PENDING_PAYMENT to PAID and records the payment method and paid time.\n"
     "5. The cart is cleared; an after-commit event notifies the merchant workspace."),
    ("Alternative flows",
     "A1. Empty cart, missing address or unavailable dish: reject with 400/409 and keep the cart.\n"
     "A2. A duplicate payment request does not create a second payment record; the current order state is returned.\n"
     "A3. A concurrent status change prevents an invalid transition."),
    ("Postconditions", "The order is PAID, order lines contain a stable price snapshot, the cart is empty and the merchant sees the order."),
    ("Related requirements", "FR-08, FR-09, FR-10, FR-11, FR-14"),
])

use_case_table([
    ("Use case", "**UC-05  Prepare order**"),
    ("Primary actor", "Merchant."),
    ("Preconditions", "The Merchant is signed in and owns the store; the order is PAID."),
    ("Trigger", "The Merchant opens `/merchant/orders`."),
    ("Main success scenario",
     "1. The page loads the store's incoming orders and subscribes to live order events.\n"
     "2. The Merchant filters by status and opens an order to inspect items, contact and remark.\n"
     "3. The Merchant starts preparation, moving the order to PREPARING.\n"
     "4. When the food is ready, the Merchant marks it READY.\n"
     "5. After each committed transition, the customer tracking view and courier pool receive an event."),
    ("Alternative flows",
     "A1. An illegal transition (for example DELIVERED to PREPARING) is rejected.\n"
     "A2. An order that does not belong to the Merchant's store is rejected (403/404).\n"
     "A3. A dropped SSE connection triggers a snapshot reload on reconnect."),
    ("Postconditions", "The order is PREPARING or READY; the customer sees the new stage; the READY order is available in the courier pool."),
    ("Related requirements", "FR-12, FR-14"),
])

use_case_table([
    ("Use case", "**UC-06  Claim and deliver order**"),
    ("Primary actor", "Courier."),
    ("Preconditions", "The Courier is signed in, is marked available, and the order is READY with no courier."),
    ("Trigger", "The Courier opens the delivery pool."),
    ("Main success scenario",
     "1. The page loads available READY orders and the Courier's active delivery.\n"
     "2. The Courier claims an order; the server executes a conditional update requiring `courier_id IS NULL` and status READY, and checks that one row was affected.\n"
     "3. The Courier confirms pickup; the order moves to DELIVERING.\n"
     "4. The Courier confirms delivery; the order moves to DELIVERED and the delivery timestamps are recorded.\n"
     "5. The customer tracking page receives live updates; the order becomes eligible for review."),
    ("Alternative flows",
     "A1. Another Courier claimed first: the claim affects zero rows and the pool refreshes (409/conflict).\n"
     "A2. The Courier is not available or the order is not READY: reject the action.\n"
     "A3. A delivery event is published only after the transaction commits."),
    ("Postconditions", "The order is DELIVERED and linked to the Courier; the delivery record is complete."),
    ("Related requirements", "FR-13, FR-14, FR-15"),
])

# ------------------------------------------------------------------
# 1.6 User stories
# ------------------------------------------------------------------
h1("1.6  User Stories and Acceptance Criteria")
p("The following stories express the same requirements from the user's perspective. Each story is small enough to be implemented and tested independently; the acceptance criteria use concrete, observable behaviour.")
table(
    ["ID", "As a…", "I want to…", "So that…", "Acceptance criteria"],
    [
        ["US-01", "visitor", "register with my phone and choose a role", "I can enter the correct workspace",
         "Unique phone and valid role are required; a Merchant supplies store details; a Courier supplies a vehicle; success returns 201 and an authenticated session."],
        ["US-02", "signed-in user", "sign in and sign out securely", "my account is protected",
         "Correct phone/password creates a session; wrong credentials return 401; sign-out invalidates the session and protected pages redirect to login."],
        ["US-03", "customer", "edit my name/phone and manage delivery addresses", "checkout is fast and accurate",
         "Profile update rejects duplicate phones; address create/edit/delete enforces ownership; exactly one default address is maintained."],
        ["US-04", "merchant", "organize dishes into categories and upload photos", "customers see an accurate, appealing menu",
         "Category and dish CRUD works; images use the controlled media path; unavailable dishes cannot be ordered; deleting a non-empty category is blocked."],
        ["US-05", "customer", "search stores and dishes and inspect a menu", "I can choose what to eat",
         "Search by city/keyword returns matching stores/dishes; a store menu shows categories, prices and availability."],
        ["US-06", "customer", "place an order and pay", "my order is recorded and sent to the kitchen",
         "Checkout recalculates totals server-side; order lines snapshot prices; payment moves PENDING_PAYMENT to PAID in a transaction; the cart is cleared."],
        ["US-07", "merchant", "see incoming orders and mark progress", "I can prepare and hand over food",
         "The queue lists PAID/PREPARING/READY orders; transitions follow the state machine; changes appear live to the customer."],
        ["US-08", "courier", "claim and deliver available orders", "I can earn from deliveries and keep my schedule",
         "Only READY unclaimed orders can be claimed; exactly one courier wins a claim; pickup and delivery update the order and timeline."],
        ["US-09", "customer", "follow my order and review it afterwards", "I know when it arrives and can give feedback",
         "The tracking view shows live stages; a delivered order accepts one review with rating, comment and optional images."],
    ],
    widths=[1.0, 1.85, 3.7, 3.4, 6.25], font_size=7.9,
    caption_text="Table 5  User stories and acceptance criteria",
)

# ------------------------------------------------------------------
# 1.7 Traceability
# ------------------------------------------------------------------
h1("1.7  Requirements Traceability")
p("The traceability matrix connects requirements to implementation modules and tests. Backend modules are organized by domain; frontend routes are owned by the same role boundaries; database migrations are the single source of schema truth.")
table(
    ["Requirement area", "FR / NFR", "Implementation and verification", "Owner"],
    [
        ["User management", "FR-01–FR-04, FR-19",
         "`AuthController`, `AuthService`, `CustomerAddressController`, `CustomerAddressService`; `/login`, `/profile`.\nTests: `AuthControllerTest`, `AuthServiceTest`, `CustomerAddressServiceTest`; frontend `ProfileWorkbench.test`.",
         "Member 1"],
        ["Menu administration", "FR-05, FR-06, FR-17",
         "`MerchantMenuController`, `MerchantMenuService`, `MediaController`, `StorageService`; `/merchant/menu`.\nTests: `MerchantMenuServiceTest`, `MerchantMenuIntegrationTest`, `MediaControllerTest`, `StorageServiceTest`.",
         "Member 1"],
        ["Ordering and payment", "FR-07–FR-11",
         "`OrderController`, `CustomerOrderService`, cart/order repositories; `/`, `/stores/:id`, `/cart`, `/checkout`, `/pay/:id`, `/orders`.\nTests: `CustomerOrderServiceTest`, `OrderControllerTest`, persistence integration tests.",
         "Member 2"],
        ["Fulfilment and tracking", "FR-12–FR-14",
         "`MerchantOrderController`, `CourierController`, `OrderTrackingController`, `SseHub`; `/merchant/orders`, `/courier`, `/orders/:id`.\nTests: `MerchantOrderServiceTest`, `CourierServiceTest`, `OrderTrackingServiceTest`, `SseHubTest`.",
         "Member 3"],
        ["Reviews", "FR-15",
         "`ReviewController`, `ReviewService`, `ReviewRepository`; `/orders/:id`.\nTests: `ReviewServiceTest`, `ReviewControllerTest`.",
         "Member 3"],
        ["Analytics", "FR-16",
         "`StatsController`; `/stats`; SQL lab queries and analytics tests.",
         "Member 4"],
        ["Cross-cutting quality", "NFR-01–NFR-09",
         "Modular package layout, OpenAPI contract, CI, architecture tests, Compose setup; module architecture and contract tests, frontend test suite, CI checks.",
         "All"],
    ],
    widths=[2.75, 2.1, 9.6, 1.75], font_size=8.0,
    caption_text="Table 6  Requirements-to-implementation traceability",
)

p("The course functional requirements map directly to the implemented scope: **User Management** is covered by FR-01–FR-04 and FR-19; **bounded entity CRUD** is demonstrated by the address book, menu categories and dishes; the **nine SQL query categories** are owned by Member 4 and exposed through the analytics workspace. Member 1's deliverables are therefore the authentication/profile/address/menu scope plus this requirements section.", size=9.4)

# ------------------------------------------------------------------
# 1.8 Assumptions, constraints, out of scope
# ------------------------------------------------------------------
h1("1.8  Assumptions, Constraints and Out of Scope")
h2("Assumptions")
bullet("Users access QuickBite through a modern desktop or mobile browser; no native mobile application is required.")
bullet("Each account has exactly one active role at a time; a merchant owns one or more stores through `merchant_store`; a customer's cart is scoped to one store.")
bullet("Payment is simulated cashier confirmation in the course environment; no real payment gateway is called.")
bullet("Delivery addresses are text-based; the tracking view shows order stages and a simulated route rather than live GPS coordinates.")
bullet("MinIO is available in the full demo; read-only views fall back to bundled static images when it is not.")
bullet("The default language is English; a Chinese interface toggle is provided, while formal report and presentation deliverables remain English only.")

h2("Constraints")
bullet("Team size is four members; each member owns a vertical slice of routes, modules and tables.")
bullet("The relational database is MySQL 8.4 LTS with InnoDB and utf8mb4; the schema is fixed at 13 business tables with a 3-part DDL script.")
bullet("The backend uses Java 21 and Spring Boot 3.5 with native SQL through `JdbcClient`; the frontend uses Vue 3, Vue Router, TanStack Query and Tailwind CSS.")
bullet("The final report and web application must be submitted in English; the group leader is responsible for the final package and naming convention.")
bullet("The course deadline and demonstration environment limit the scope to the flows described in this document.")

h2("Out of scope")
bullet("Real payment processing, refunds, chargebacks and financial reconciliation.")
bullet("Native iOS/Android apps, push notifications and live GPS-based rider navigation.")
bullet("A back-office administration console or automated dispute resolution.")
bullet("Multi-currency pricing, coupons, loyalty points, delivery-fee optimisation and multi-store carts.")
bullet("External identity providers (OAuth/SSO); authentication is local phone + password.")

# ------------------------------------------------------------------
# 1.9 Summary
# ------------------------------------------------------------------
h1("1.9  Summary")
p("This section defined the QuickBite requirements baseline: three primary actors, 19 functional requirements, 9 non-functional requirements, 11 use cases, and 9 user stories with acceptance criteria. The scope is deliberately bounded so that the team can implement a complete, demonstrable vertical slice of a food-delivery business while satisfying the course requirements for user management, entity CRUD, complex SQL and a coherent database design.")
p("The traceability matrix shows that every functional requirement has an owner, an implementation location and a verification path. For Member 1 specifically, the baseline covers registration and session authentication, profile and address-book management, merchant menu administration with image handling, and this requirements analysis section. The next parts of the report build on this baseline with the logical and physical data models, the MySQL DDL, the architecture and transaction design, and the UI/UX and analytics evidence.")

# Source note
p("Source documents: team project plan (`docs/PROJECT_SPEC.md`), OpenAPI contract (`api/openapi/openapi.yaml`), database migrations (`backend/src/main/resources/db/migration/`), and the repository README. All screenshots and implementation references in the final report come from the team repository.", size=8.2, color=MUTED, italic=True, space_before=8)

# Save
doc.core_properties.title = "QuickBite — Part 1: Requirements Analysis and Use Cases"
doc.core_properties.subject = "Database Systems group project"
doc.core_properties.author = "Zhang Jinze (Member 1)"
doc.core_properties.keywords = "QuickBite, requirements, use cases, UML, database systems"
doc.save(OUT)
print("saved", OUT)


