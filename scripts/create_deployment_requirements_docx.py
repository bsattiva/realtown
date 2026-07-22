from pathlib import Path

from docx import Document
from docx.enum.style import WD_STYLE_TYPE
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "docs" / "deployment-requirements.docx"


def set_cell_shading(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:fill"), fill)
    tc_pr.append(shd)


def set_cell_margins(table, top=80, start=120, bottom=80, end=120):
    tbl_pr = table._tbl.tblPr
    margins = tbl_pr.first_child_found_in("w:tblCellMar")
    if margins is None:
        margins = OxmlElement("w:tblCellMar")
        tbl_pr.append(margins)
    for side, value in (("top", top), ("start", start), ("bottom", bottom), ("end", end)):
        node = margins.find(qn(f"w:{side}"))
        if node is None:
            node = OxmlElement(f"w:{side}")
            margins.append(node)
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")


def set_table_width(table, width_dxa):
    tbl_pr = table._tbl.tblPr
    tbl_w = tbl_pr.first_child_found_in("w:tblW")
    if tbl_w is None:
        tbl_w = OxmlElement("w:tblW")
        tbl_pr.append(tbl_w)
    tbl_w.set(qn("w:w"), str(width_dxa))
    tbl_w.set(qn("w:type"), "dxa")


def set_run_font(run, name="Calibri", size=11, color="000000", bold=False):
    run.font.name = name
    run._element.rPr.rFonts.set(qn("w:eastAsia"), name)
    run.font.size = Pt(size)
    run.font.color.rgb = RGBColor.from_string(color)
    run.bold = bold


def add_heading(doc, text, level=1):
    paragraph = doc.add_paragraph(style=f"Heading {level}")
    paragraph.add_run(text)
    return paragraph


def add_body(doc, text):
    paragraph = doc.add_paragraph(style="Normal")
    paragraph.add_run(text)
    return paragraph


def add_bullet(doc, text):
    paragraph = doc.add_paragraph(style="List Bullet")
    paragraph.add_run(text)
    return paragraph


def add_numbered(doc, text):
    paragraph = doc.add_paragraph(style="List Number")
    paragraph.add_run(text)
    return paragraph


def add_code_block(doc, lines):
    table = doc.add_table(rows=1, cols=1)
    table.style = "Code Block Table"
    set_table_width(table, 9360)
    set_cell_margins(table, top=100, bottom=100, start=140, end=140)
    cell = table.cell(0, 0)
    set_cell_shading(cell, "F2F4F7")
    paragraph = cell.paragraphs[0]
    paragraph.paragraph_format.space_after = Pt(0)
    for index, line in enumerate(lines):
        if index:
            paragraph.add_run("\n")
        run = paragraph.add_run(line)
        set_run_font(run, "Consolas", 9.5, "1F2933")
    return table


def add_key_value_table(doc, rows):
    table = doc.add_table(rows=1, cols=2)
    table.style = "Light Grid"
    set_table_width(table, 9360)
    set_cell_margins(table)
    table.autofit = False
    table.columns[0].width = Inches(1.8)
    table.columns[1].width = Inches(4.7)
    header = table.rows[0].cells
    header[0].text = "Area"
    header[1].text = "Requirement"
    for cell in header:
        set_cell_shading(cell, "E8EEF5")
        for paragraph in cell.paragraphs:
            for run in paragraph.runs:
                set_run_font(run, bold=True)
    for label, value in rows:
        cells = table.add_row().cells
        cells[0].text = label
        cells[1].text = value
    for row in table.rows[1:]:
        for cell in row.cells:
            for paragraph in cell.paragraphs:
                paragraph.paragraph_format.space_after = Pt(0)
                for run in paragraph.runs:
                    set_run_font(run)
    return table


def configure_styles(doc):
    section = doc.sections[0]
    section.top_margin = Inches(1)
    section.right_margin = Inches(1)
    section.bottom_margin = Inches(1)
    section.left_margin = Inches(1)
    section.header_distance = Inches(0.492)
    section.footer_distance = Inches(0.492)

    styles = doc.styles
    normal = styles["Normal"]
    normal.font.name = "Calibri"
    normal._element.rPr.rFonts.set(qn("w:eastAsia"), "Calibri")
    normal.font.size = Pt(11)
    normal.paragraph_format.space_after = Pt(6)
    normal.paragraph_format.line_spacing = 1.25

    for name, size, color, before, after in (
        ("Heading 1", 16, "2E74B5", 18, 10),
        ("Heading 2", 13, "2E74B5", 14, 7),
        ("Heading 3", 12, "1F4D78", 10, 5),
    ):
        style = styles[name]
        style.font.name = "Calibri"
        style._element.rPr.rFonts.set(qn("w:eastAsia"), "Calibri")
        style.font.size = Pt(size)
        style.font.color.rgb = RGBColor.from_string(color)
        style.font.bold = True
        style.paragraph_format.space_before = Pt(before)
        style.paragraph_format.space_after = Pt(after)

    for name in ("List Bullet", "List Number"):
        style = styles[name]
        style.font.name = "Calibri"
        style._element.rPr.rFonts.set(qn("w:eastAsia"), "Calibri")
        style.font.size = Pt(11)
        style.paragraph_format.space_after = Pt(4)
        style.paragraph_format.line_spacing = 1.25

    if "Code Block Table" not in styles:
        styles.add_style("Code Block Table", WD_STYLE_TYPE.TABLE)


def main():
    doc = Document()
    configure_styles(doc)

    title = doc.add_paragraph()
    title.paragraph_format.space_after = Pt(3)
    run = title.add_run("Deployment Requirements")
    set_run_font(run, size=22, color="0B2545", bold=True)

    subtitle = doc.add_paragraph()
    subtitle.paragraph_format.space_after = Pt(12)
    run = subtitle.add_run("Runtime deployment plan for the real-world browser app and Unity WebGL interior")
    set_run_font(run, size=11, color="555555")

    add_heading(doc, "Goal", 1)
    add_body(
        doc,
        "Prepare the project so it can be deployed easily later, preferably to a fresh VPS, without relying on fragile manual steps. "
        "The current VPS is memory-tight, so deployment is parked for now. These requirements capture what should be changed so deployment is boring when a better host is available.",
    )

    add_heading(doc, "Build Requirements", 1)
    for item in (
        "Provide one production build command from the repository root, for example npm run build:web.",
        "The build command should build the Vite/Babylon app under real.",
        "The final deployable artifact should be real/dist.",
        "Unity WebGL should continue to be built locally from the Unity editor using Real World -> Build WebGL To App.",
        "Do not require Node, Unity, or build tooling on the VPS.",
    ):
        add_bullet(doc, item)

    add_heading(doc, "Unity WebGL Wrapper Patch", 1)
    add_body(doc, "Unity regenerates these files during WebGL builds:")
    for item in (
        "real/public/unity-interior/index.html",
        "real/public/unity-interior/TemplateData/style.css",
    ):
        add_bullet(doc, item)
    add_body(doc, "The project should include an automated patch step such as real/scripts/patch-unity-webgl.mjs and npm run patch:unity.")
    for item in (
        "Fullscreen Unity canvas.",
        "Hidden Unity footer.",
        "Fixed fullscreen container.",
        "Correct canvas sizing for desktop and mobile.",
    ):
        add_bullet(doc, item)
    add_body(doc, "The production build command should run the Unity wrapper patch before building the Vite app.")

    add_heading(doc, "Static Hosting Requirements", 1)
    add_key_value_table(
        doc,
        (
            ("Artifact", "The deployed app is static: Vite files from real/dist plus Unity WebGL files under real/dist/unity-interior."),
            ("Routing", "Unknown routes should fall back to index.html."),
            (".wasm.gz", "Serve with Content-Encoding: gzip and application/wasm."),
            (".js.gz", "Serve with Content-Encoding: gzip and application/javascript."),
            (".data.gz", "Serve with Content-Encoding: gzip and application/octet-stream."),
        ),
    )

    add_heading(doc, "Docker Runtime", 1)
    add_body(doc, "Dockerizing the runtime is desirable. The image should contain nginx, built Vite files, Unity WebGL files, correct nginx headers for Unity .gz assets, and SPA fallback config.")
    add_body(doc, "Suggested files:")
    for item in ("Dockerfile", "docker/nginx.conf", ".dockerignore", "deploy/docker-compose.yml"):
        add_bullet(doc, item)
    add_body(doc, "Expected flow:")
    add_code_block(
        doc,
        [
            "Build Unity locally in the editor",
            "        ↓",
            "Patch Unity WebGL wrapper",
            "        ↓",
            "Build Vite app into real/dist",
            "        ↓",
            "Build Docker image containing real/dist",
            "        ↓",
            "Run image on VPS with Docker Compose",
        ],
    )
    add_body(doc, "Example runtime Dockerfile shape:")
    add_code_block(
        doc,
        [
            "FROM nginx:alpine",
            "COPY docker/nginx.conf /etc/nginx/conf.d/default.conf",
            "COPY real/dist /usr/share/nginx/html",
        ],
    )

    add_heading(doc, "Not In Scope For Now", 1)
    for item in (
        "Do not dockerize the Unity build process yet.",
        "Do not run Unity builds on the VPS.",
        "Do not rely on the VPS to run npm run build.",
        "Do not introduce a Node production server for this static app.",
    ):
        add_bullet(doc, item)
    add_body(doc, "Unity-in-Docker is possible, but it is heavy, licensing-sensitive, slower, and unnecessary while Unity is still being iterated manually in the editor.")

    add_heading(doc, "Deploy Scripts", 1)
    add_body(doc, "Add example scripts even before deployment is active:")
    for item in ("deploy/deploy.example.ps1", "deploy/deploy.example.sh"):
        add_bullet(doc, item)
    add_body(doc, "The scripts should document the future rsync flow:")
    add_code_block(doc, ["npm run build:web", "rsync -avz --delete real/dist/ user@server:/var/www/real-world/"])
    add_body(doc, "They should also document the Docker flow:")
    add_code_block(doc, ["npm run build:web", "docker build -t real-world .", "docker compose up -d"])

    add_heading(doc, "Smoke Checks", 1)
    add_body(doc, "Add a production asset smoke check that verifies:")
    for item in (
        "real/dist/index.html exists.",
        "Unity WebGL build files exist under real/dist/unity-interior/Build.",
        "unity-interior.wasm.gz exists.",
        "unity-interior.data.gz exists.",
        "unity-interior.framework.js.gz exists.",
        "The Unity index.html fullscreen patch is present.",
        "The Unity CSS fullscreen patch is present.",
    ):
        add_bullet(doc, item)
    add_body(doc, "This should prevent deploying a build where Unity reset the wrapper files.")

    add_heading(doc, "Recommended Future VPS", 1)
    for item in (
        "At least 2 GB RAM.",
        "nginx or Docker support.",
        "Enough disk for static assets and Docker images.",
        "SSH access.",
        "A subdomain for this app, not a path under an existing site.",
    ):
        add_bullet(doc, item)
    add_body(doc, "Use a subdomain such as real.example.com because Unity WebGL and SPA routing are simpler that way.")

    add_heading(doc, "Summary Decisions", 1)
    add_key_value_table(
        doc,
        (
            ("Best first deployment", "Fresh VPS with nginx or Docker, serving static files only."),
            ("Best transfer model", "Build locally, upload real/dist, or package real/dist into a Docker nginx image."),
            ("Most valuable automation", "Automatically patch Unity WebGL wrapper files after Unity builds."),
            ("Main avoidance", "Do not run Unity or Node production services on the VPS for this app."),
        ),
    )

    OUT.parent.mkdir(parents=True, exist_ok=True)
    doc.save(OUT)
    print(OUT)


if __name__ == "__main__":
    main()
