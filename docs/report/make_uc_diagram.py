from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent / "use-case-diagram.png"
W, H = 1800, 1200
img = Image.new("RGB", (W, H), "white")
d = ImageDraw.Draw(img)

GREEN = "#1F7A5C"
DARK = "#123B2E"
MUTED = "#52675C"
LINE = "#6B8177"
FILL = "#E4F3E9"
FILL_OWNER = "#C9E8D9"
BORDER = "#B7D6C6"

font_title = ImageFont.truetype(r"C:\Windows\Fonts\arialbd.ttf", 30)
font_actor = ImageFont.truetype(r"C:\Windows\Fonts\arialbd.ttf", 22)
font_uc = ImageFont.truetype(r"C:\Windows\Fonts\arial.ttf", 21)
font_note = ImageFont.truetype(r"C:\Windows\Fonts\arial.ttf", 19)
font_small = ImageFont.truetype(r"C:\Windows\Fonts\arial.ttf", 17)


def wrap(text, max_width, font):
    words = text.split()
    lines, current = [], ""
    for word in words:
        candidate = word if not current else f"{current} {word}"
        if d.textlength(candidate, font=font) <= max_width:
            current = candidate
        else:
            lines.append(current)
            current = word
    if current:
        lines.append(current)
    return lines


def ellipse(cx, cy, w, h, text, owner=False):
    box = (cx - w // 2, cy - h // 2, cx + w // 2, cy + h // 2)
    d.ellipse(box, fill=FILL_OWNER if owner else FILL, outline=GREEN if owner else BORDER, width=4 if owner else 3)
    lines = wrap(text, w - 50, font_uc)
    line_height = 25
    total = len(lines) * line_height
    y = cy - total / 2 + 2
    for line in lines:
        tw = d.textlength(line, font=font_uc)
        d.text((cx - tw / 2, y), line, font=font_uc, fill=DARK)
        y += line_height


def actor(x, y, label, foot=0):
    # head, body, arms, legs
    d.ellipse((x - 24, y - 88, x + 24, y - 40), outline=DARK, width=4, fill="white")
    d.line([(x, y - 40), (x, y + 30)], fill=DARK, width=5)
    d.line([(x - 44, y - 10), (x + 44, y - 10)], fill=DARK, width=5)
    d.line([(x, y + 30), (x - 34, y + 88)], fill=DARK, width=5)
    d.line([(x, y + 30), (x + 34, y + 88)], fill=DARK, width=5)
    tw = d.textlength(label, font=font_actor)
    d.text((x - tw / 2, y + 104 + foot), label, font=font_actor, fill=DARK)


# System boundary
d.rounded_rectangle((250, 150, 1580, 1120), radius=26, fill="#F7FBF9", outline=GREEN, width=4)
d.text((282, 170), "QuickBite Platform", font=font_title, fill=GREEN)

# Shared authentication note
note = "UC-01 Register / sign in is shared by all three actors and is required before the use cases below."
for i, line in enumerate(wrap(note, 860, font_note)):
    d.text((650, 205 + i * 26), line, font=font_note, fill=MUTED)

# Use cases (cx, cy, text, owner)
customer = [
    (610, 390, "Manage profile & addresses", True),
    (610, 530, "Browse stores & search dishes", False),
    (610, 670, "Place order & pay", False),
    (610, 810, "Track order", False),
    (610, 950, "Submit review", False),
]
merchant = [
    (1190, 390, "Manage menu categories & dishes", True),
    (1190, 560, "Prepare & hand over orders", False),
    (1190, 730, "View sales analytics", False),
]
courier = [
    (1190, 900, "Claim & deliver orders", False),
    (1190, 1035, "Update availability", False),
]

# Fan connector lines are drawn before ellipses so the ellipse fill masks the ends.
for cx, cy, _, _ in customer:
    d.line([(182, 560), (cx - 168, cy)], fill=LINE, width=3)
for cx, cy, _, _ in merchant:
    d.line([(1608, 380), (cx + 168, cy)], fill=LINE, width=3)
for cx, cy, _, _ in courier:
    d.line([(1608, 920), (cx + 168, cy)], fill=LINE, width=3)

for cx, cy, text, owner in customer + merchant + courier:
    ellipse(cx, cy, 336, 84, text, owner)

# Actors
actor(105, 560, "Customer")
actor(1695, 380, "Merchant")
actor(1695, 920, "Courier")

# Legend
d.rounded_rectangle((300, 1138, 1580, 1190), radius=10, fill="white", outline=BORDER, width=2)
d.rectangle((320, 1153, 350, 1176), fill=FILL_OWNER, outline=GREEN, width=2)
d.text((362, 1152), "Member 1 scope", font=font_small, fill=MUTED)
d.rectangle((520, 1153, 550, 1176), fill=FILL, outline=BORDER, width=2)
d.text((562, 1152), "Other team members", font=font_small, fill=MUTED)
d.text((850, 1152), "Solid line: actor association", font=font_small, fill=MUTED)

img.save(OUT, "PNG")
print(OUT, img.size)
