import re
from pathlib import Path
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING, WD_TAB_ALIGNMENT, WD_BREAK
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_ALIGN_VERTICAL
from docx.enum.section import WD_SECTION
from docx.oxml import OxmlElement
from docx.oxml.ns import qn

# ---------- palette ----------
NAVY = "102A43"
BLUE = "1F4E79"
TEAL = "0F766E"
AMBER = "B45309"
INK = "1F2937"
MUTED = "64748B"
BORDER = "CBD5E1"
LIGHT = "F7F9FC"
LIGHT_BLUE = "EDF4FA"
LIGHT_TEAL = "EAF6F4"
LIGHT_RED = "FDECEC"

CN = "宋体"
CN_B = "黑体"
EN = "Times New Roman"
CODE = "Consolas"


def rgb(h):
    return RGBColor.from_string(h.lstrip("#"))


def set_font(run, name=CN, size=None, bold=None, italic=None, color=None):
    run.font.name = name
    rPr = run._element.get_or_add_rPr()
    rFonts = rPr.find(qn("w:rFonts"))
    if rFonts is None:
        rFonts = OxmlElement("w:rFonts")
        rPr.append(rFonts)
    for attr in ("ascii", "hAnsi", "eastAsia"):
        rFonts.set(qn(f"w:{attr}"), name)
    if size is not None:
        run.font.size = Pt(size)
    if bold is not None:
        run.bold = bold
    if italic is not None:
        run.italic = italic
    if color is not None:
        run.font.color.rgb = rgb(color)


def set_cell_shading(cell, fill):
    tcPr = cell._tc.get_or_add_tcPr()
    old = tcPr.find(qn("w:shd"))
    if old is not None:
        tcPr.remove(old)
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    tcPr.append(shd)


def set_cell_margins(cell, top=40, bottom=40, left=75, right=75):
    tcPr = cell._tc.get_or_add_tcPr()
    tcMar = tcPr.find(qn("w:tcMar"))
    if tcMar is None:
        tcMar = OxmlElement("w:tcMar")
        tcPr.append(tcMar)
    for edge, val in (("top", top), ("bottom", bottom), ("left", left), ("right", right)):
        el = tcMar.find(qn(f"w:{edge}"))
        if el is None:
            el = OxmlElement(f"w:{edge}")
            tcMar.append(el)
        el.set(qn("w:w"), str(val))
        el.set(qn("w:type"), "dxa")


def set_table_borders(table, color=BORDER, sz=4):
    tblPr = table._tbl.tblPr
    old = tblPr.find(qn("w:tblBorders"))
    if old is not None:
        tblPr.remove(old)
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        el = OxmlElement(f"w:{edge}")
        el.set(qn("w:val"), "single")
        el.set(qn("w:sz"), str(sz))
        el.set(qn("w:space"), "0")
        el.set(qn("w:color"), color)
        borders.append(el)
    tblPr.append(borders)


def set_table_width(table, width_cm):
    tblPr = table._tbl.tblPr
    tblW = tblPr.find(qn("w:tblW"))
    if tblW is None:
        tblW = OxmlElement("w:tblW")
        tblPr.append(tblW)
    tblW.set(qn("w:type"), "dxa")
    tblW.set(qn("w:w"), str(int(width_cm * 567)))


def set_table_fixed(table):
    tblPr = table._tbl.tblPr
    layout = OxmlElement("w:tblLayout")
    layout.set(qn("w:type"), "fixed")
    tblPr.append(layout)


def set_row_cant_split(row):
    trPr = row._tr.get_or_add_trPr()
    el = OxmlElement("w:cantSplit")
    el.set(qn("w:val"), "true")
    trPr.append(el)


def set_repeat_header(row):
    trPr = row._tr.get_or_add_trPr()
    el = OxmlElement("w:tblHeader")
    el.set(qn("w:val"), "true")
    trPr.append(el)


def set_para_border(p, side="bottom", color=NAVY, sz=12, space=4):
    pPr = p._p.get_or_add_pPr()
    pBdr = pPr.find(qn("w:pBdr"))
    if pBdr is None:
        pBdr = OxmlElement("w:pBdr")
        pPr.append(pBdr)
    b = OxmlElement(f"w:{side}")
    b.set(qn("w:val"), "single")
    b.set(qn("w:sz"), str(sz))
    b.set(qn("w:space"), str(space))
    b.set(qn("w:color"), color)
    pBdr.append(b)


def add_page_field(paragraph, field, color=MUTED, size=8.5):
    def r(el=None, text=None):
        run = paragraph.add_run()
        set_font(run, EN, size, color=color)
        if text is not None:
            t = OxmlElement("w:t")
            t.text = text
            run._r.append(t)
        if el is not None:
            run._r.append(el)
        return run

    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    r(begin)
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = f" {field} "
    r(instr)
    sep = OxmlElement("w:fldChar")
    sep.set(qn("w:fldCharType"), "separate")
    r(sep)
    r(text="1")
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    r(end)


class Report:
    def __init__(self, out_path, images_dir, doc=None, W=16.2):
        self.out_path = Path(out_path)
        self.images = Path(images_dir)
        if doc is not None:
            # Write into an existing document (used for the official template).
            self.doc = doc
            self.W = W
            self.section = doc.sections[-1]
            return
        self.W = W
        self.doc = Document()
        self._setup()
        self._styles()

    def _setup(self):
        s = self.doc.sections[0]
        s.page_width = Cm(21.0)
        s.page_height = Cm(29.7)
        s.top_margin = Cm(2.3)
        s.bottom_margin = Cm(2.1)
        s.left_margin = Cm(2.4)
        s.right_margin = Cm(2.4)
        s.header_distance = Cm(1.1)
        s.footer_distance = Cm(0.9)

        # The first section is reserved for the cover page.  The content
        # section (with running header and footer) is added by add_content_section().
        self.section = s

    def add_content_section(self):
        new = self.doc.add_section(WD_SECTION.NEW_PAGE)
        new.page_width = Cm(21.0)
        new.page_height = Cm(29.7)
        new.top_margin = Cm(2.3)
        new.bottom_margin = Cm(2.1)
        new.left_margin = Cm(2.4)
        new.right_margin = Cm(2.4)
        new.header_distance = Cm(1.1)
        new.footer_distance = Cm(0.9)
        self.section = new

        new.header.is_linked_to_previous = False
        hp = new.header.paragraphs[0]
        hp.paragraph_format.space_before = Pt(0)
        hp.paragraph_format.space_after = Pt(2)
        hp.paragraph_format.tab_stops.add_tab_stop(Cm(self.W), WD_TAB_ALIGNMENT.RIGHT)
        run = hp.add_run("数据库系统实验报告  ·  移动设备交互应用")
        set_font(run, CN, 8.5, color=MUTED)
        run = hp.add_run("\t张锦泽  ·  2024150210")
        set_font(run, CN, 8.5, color=MUTED)
        set_para_border(hp, "bottom", "CBD5E1", 6, 2)

        new.footer.is_linked_to_previous = False
        fp = new.footer.paragraphs[0]
        fp.paragraph_format.space_before = Pt(0)
        fp.paragraph_format.space_after = Pt(0)
        fp.paragraph_format.tab_stops.add_tab_stop(Cm(self.W), WD_TAB_ALIGNMENT.RIGHT)
        run = fp.add_run("深圳大学  ·  计算机与软件学院")
        set_font(run, CN, 8, color=MUTED)
        run = fp.add_run("\t第 ")
        set_font(run, CN, 8, color=MUTED)
        add_page_field(fp, "PAGE", size=8)
        run = fp.add_run(" 页 / 共 ")
        set_font(run, CN, 8, color=MUTED)
        add_page_field(fp, "NUMPAGES", size=8)
        run = fp.add_run(" 页")
        set_font(run, CN, 8, color=MUTED)

        settings = self.doc.settings.element
        if settings.find(qn("w:updateFields")) is None:
            el = OxmlElement("w:updateFields")
            el.set(qn("w:val"), "true")
            settings.append(el)

    def _styles(self):
        st = self.doc.styles["Normal"]
        st.font.name = CN
        st.font.size = Pt(10.5)
        st.font.color.rgb = rgb(INK)
        st.paragraph_format.line_spacing = 1.32
        st.paragraph_format.space_after = Pt(2.5)
        st.paragraph_format.space_before = Pt(0)

        for name, size, color in (("Heading 1", 15, NAVY), ("Heading 2", 11.5, NAVY), ("Heading 3", 10.5, TEAL)):
            st = self.doc.styles[name]
            st.font.name = CN_B
            st.font.size = Pt(size)
            st.font.bold = True
            st.font.color.rgb = rgb(color)
            rPr = st.element.get_or_add_rPr()
            rFonts = rPr.find(qn("w:rFonts"))
            if rFonts is None:
                rFonts = OxmlElement("w:rFonts")
                rPr.append(rFonts)
            for attr in ("ascii", "hAnsi", "eastAsia"):
                rFonts.set(qn(f"w:{attr}"), CN_B)

    # ---------- text ----------
    def _rich(self, p, text, size=10.5, color=INK, bold=False, font=CN):
        parts = re.split(r"(\*\*.+?\*\*|`.+?`)", text)
        for part in parts:
            if not part:
                continue
            if part.startswith("**") and part.endswith("**") and len(part) > 4:
                run = p.add_run(part[2:-2])
                set_font(run, font, size, bold=True, color=color)
            elif part.startswith("`") and part.endswith("`") and len(part) > 2:
                run = p.add_run(part[1:-1])
                set_font(run, CODE, size - 0.8, color="9A3412")
            else:
                run = p.add_run(part)
                set_font(run, font, size, bold=bold, color=color)

    def p(self, text="", size=10.5, color=INK, bold=False, indent=True, align=None,
          space_after=3, space_before=0, keep=False, font=CN):
        p = self.doc.add_paragraph()
        p.paragraph_format.space_after = Pt(space_after)
        p.paragraph_format.space_before = Pt(space_before)
        p.paragraph_format.line_spacing = 1.32
        p.paragraph_format.first_line_indent = Cm(0.74) if indent else Cm(0)
        if align == "center":
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        elif align == "right":
            p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
        elif align == "justify":
            p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
        if keep:
            p.paragraph_format.keep_with_next = True
        self._rich(p, text, size=size, color=color, bold=bold, font=font)
        return p

    def bullet(self, text, size=10.3, space_after=2):
        p = self.doc.add_paragraph()
        p.paragraph_format.left_indent = Cm(0.74)
        p.paragraph_format.first_line_indent = Cm(-0.37)
        p.paragraph_format.space_after = Pt(space_after)
        p.paragraph_format.line_spacing = 1.28
        run = p.add_run("•  ")
        set_font(run, EN, size, bold=True, color=TEAL)
        self._rich(p, text, size=size)
        return p

    def step(self, n, text, size=10.3):
        p = self.doc.add_paragraph()
        p.paragraph_format.left_indent = Cm(0.74)
        p.paragraph_format.first_line_indent = Cm(-0.45)
        p.paragraph_format.space_after = Pt(2)
        p.paragraph_format.line_spacing = 1.28
        run = p.add_run(f"({n})  ")
        set_font(run, EN, size, bold=True, color=BLUE)
        self._rich(p, text, size=size)
        return p

    def h1(self, text, page_break=False):
        p = self.doc.add_paragraph(style="Heading 1")
        if page_break:
            p.paragraph_format.page_break_before = True
        p.paragraph_format.space_before = Pt(0 if page_break else 16)
        p.paragraph_format.space_after = Pt(6)
        p.paragraph_format.keep_with_next = True
        p.paragraph_format.line_spacing = 1.2
        run = p.add_run(text)
        set_font(run, CN_B, 15, bold=True, color=NAVY)
        set_para_border(p, "bottom", NAVY, 10, 3)
        return p

    def h2(self, text):
        p = self.doc.add_paragraph(style="Heading 2")
        p.paragraph_format.space_before = Pt(10)
        p.paragraph_format.space_after = Pt(3)
        p.paragraph_format.keep_with_next = True
        run = p.add_run(text)
        set_font(run, CN_B, 11.5, bold=True, color=NAVY)
        return p

    def h3(self, text):
        p = self.doc.add_paragraph(style="Heading 3")
        p.paragraph_format.space_before = Pt(6)
        p.paragraph_format.space_after = Pt(2)
        p.paragraph_format.keep_with_next = True
        run = p.add_run(text)
        set_font(run, CN_B, 10.5, bold=True, color=TEAL)
        return p

    # ---------- table ----------
    def table(self, headers, rows, widths=None, font_size=8.8, header_size=8.6,
              first_col_bold=False, caption=None, align_center=False, zebra=True,
              keep_together=True, row_fills=None, cell_fills=None):
        ncols = len(headers)
        widths = widths or [self.W / ncols] * ncols
        table = self.doc.add_table(rows=1, cols=ncols)
        table.alignment = WD_TABLE_ALIGNMENT.CENTER
        table.autofit = False
        set_table_fixed(table)
        set_table_width(table, sum(widths))
        set_table_borders(table)
        hdr = table.rows[0]
        set_repeat_header(hdr)
        set_row_cant_split(hdr)
        for i, h in enumerate(headers):
            cell = hdr.cells[i]
            cell.width = Cm(widths[i])
            set_cell_shading(cell, NAVY)
            set_cell_margins(cell, 55, 55, 80, 80)
            cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
            p = cell.paragraphs[0]
            p.paragraph_format.space_before = Pt(0)
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            run = p.add_run(h)
            set_font(run, CN_B, header_size, bold=True, color="FFFFFF")
        for ridx, row in enumerate(rows):
            tr = table.add_row()
            set_row_cant_split(tr)
            fill = None
            if row_fills and ridx < len(row_fills) and row_fills[ridx]:
                fill = row_fills[ridx]
            elif zebra and ridx % 2 == 1:
                fill = "F8FAFC"
            for cidx, val in enumerate(row):
                cell = tr.cells[cidx]
                cell.width = Cm(widths[cidx])
                if fill:
                    set_cell_shading(cell, fill)
                if cell_fills and (ridx, cidx) in cell_fills:
                    set_cell_shading(cell, cell_fills[(ridx, cidx)])
                set_cell_margins(cell, 42, 42, 75, 75)
                cell.vertical_alignment = WD_ALIGN_VERTICAL.CENTER
                p = cell.paragraphs[0]
                p.paragraph_format.space_before = Pt(0)
                p.paragraph_format.space_after = Pt(0)
                p.paragraph_format.line_spacing = 1.08
                if align_center:
                    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
                lines = str(val).split("\n")
                for j, line in enumerate(lines):
                    if j > 0:
                        p = cell.add_paragraph()
                        p.paragraph_format.space_before = Pt(0)
                        p.paragraph_format.space_after = Pt(0)
                        p.paragraph_format.line_spacing = 1.08
                    self._rich(p, line, size=font_size, color=INK, bold=first_col_bold and cidx == 0)
        if keep_together:
            for row in table.rows[:-1]:
                for cell in row.cells:
                    for para in cell.paragraphs:
                        para.paragraph_format.keep_with_next = True
        if caption:
            self.caption(caption)
        else:
            self._spacer(4)
        return table

    def _spacer(self, pt=4):
        p = self.doc.add_paragraph()
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing = 1.0
        run = p.add_run("")
        set_font(run, EN, pt)

    def caption(self, text):
        p = self.doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_before = Pt(2)
        p.paragraph_format.space_after = Pt(6)
        p.paragraph_format.line_spacing = 1.0
        run = p.add_run(text)
        set_font(run, CN, 8.8, color=MUTED)
        return p

    # ---------- code ----------
    def code(self, text, label=None, size=8.2, width=None):
        width = width or self.W
        table = self.doc.add_table(rows=1, cols=1)
        table.alignment = WD_TABLE_ALIGNMENT.CENTER
        table.autofit = False
        set_table_fixed(table)
        set_table_width(table, width)
        set_table_borders(table, "E2E8F0", 4)
        cell = table.rows[0].cells[0]
        cell.width = Cm(width)
        set_cell_shading(cell, LIGHT)
        set_cell_margins(cell, 80, 75, 110, 95)
        tcPr = cell._tc.get_or_add_tcPr()
        tcBorders = OxmlElement("w:tcBorders")
        left = OxmlElement("w:left")
        left.set(qn("w:val"), "single")
        left.set(qn("w:sz"), "20")
        left.set(qn("w:space"), "0")
        left.set(qn("w:color"), TEAL)
        tcBorders.append(left)
        tcPr.append(tcBorders)
        set_row_cant_split(table.rows[0])
        p = cell.paragraphs[0]
        if label:
            p.paragraph_format.space_before = Pt(0)
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.0
            run = p.add_run(label)
            set_font(run, CN_B, 7.5, bold=True, color=TEAL)
            p = cell.add_paragraph()
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing = 1.0
        for i, line in enumerate(text.strip("\n").split("\n")):
            if i > 0:
                p = cell.add_paragraph()
                p.paragraph_format.space_before = Pt(0)
                p.paragraph_format.space_after = Pt(0)
                p.paragraph_format.line_spacing = 1.0
            run = p.add_run(line if line else " ")
            c = "64748B" if line.strip().startswith(("--", "//", "#")) else "1E293B"
            set_font(run, CODE, size, color=c)
            for t in run._element.findall(qn("w:t")):
                t.set(qn("xml:space"), "preserve")
        self._spacer(4)
        return table

    # ---------- image ----------
    def image(self, filename, width=15.6, caption=None):
        p = self.doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_before = Pt(4)
        p.paragraph_format.space_after = Pt(2)
        p.paragraph_format.line_spacing = 1.0
        p.paragraph_format.keep_with_next = True
        run = p.add_run()
        run.add_picture(str(self.images / filename), width=Cm(width))
        if caption:
            self.caption(caption)
        else:
            self._spacer(4)

    def page_break(self):
        p = self.doc.add_paragraph()
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        run = p.add_run()
        run.add_break(WD_BREAK.PAGE)

    def save(self):
        self.doc.core_properties.title = "数据库系统实验报告：移动设备交互应用"
        self.doc.core_properties.subject = "Database Systems Lab 3 - PHP + MySQL Employee Management System"
        self.doc.core_properties.author = "张锦泽 2024150210"
        self.doc.core_properties.keywords = "PHP, MySQL, CRUD, session, phpMyAdmin"
        self.doc.save(self.out_path)
        print("saved", self.out_path)
