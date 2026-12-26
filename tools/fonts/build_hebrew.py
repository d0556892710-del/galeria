"""Inter + Hebrew at iPhone's size: Noto Sans Hebrew (whose letters have the same proportions as
iPhone's SF Hebrew: 'נשמרו' 4.25 vs 4.26 wide per height) scaled to 83.4%, so a Hebrew letter is
0.513 em tall as on iPhone (Noto's are 0.615 em). Merged into each Inter weight the app uses."""
import sys, copy
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from fontTools import subset
from fontTools.ttLib.scaleUpem import scale_upem
from fontTools.merge import Merger

NOTO = sys.argv[1]; RES = sys.argv[2]; OUT = sys.argv[3]
SCALE = 0.513 / 0.615
HEBREW = list(range(0x0590, 0x0600)) + list(range(0xFB1D, 0xFB50))
FILES = {"inter_regular.ttf": 400, "inter_medium.ttf": 500, "inter_semibold.ttf": 600, "inter_bold.ttf": 700, "inter_display_bold.ttf": 700}

for fname, wght in FILES.items():
    inter = TTFont(f"{RES}/{fname}")
    upm = inter["head"].unitsPerEm
    heb = instancer.instantiateVariableFont(TTFont(NOTO), {"wght": wght, "wdth": 100})
    opts = subset.Options(); opts.layout_features = ["*"]; opts.name_IDs = ["*"]; opts.notdef_outline = False
    opts.glyph_names = False
    sub = subset.Subsetter(opts); sub.populate(unicodes=HEBREW); sub.subset(heb)
    # Scale the outlines to Inter's em, times SCALE (scale_upem also scales metrics and layout).
    scale_upem(heb, round(upm * SCALE))
    heb["head"].unitsPerEm = upm
    heb.save(f"{OUT}/heb_{wght}.ttf")
    tmp_inter = f"{OUT}/tmp_{fname}"; inter.save(tmp_inter)
    merged = Merger().merge([tmp_inter, f"{OUT}/heb_{wght}.ttf"])
    # Keep Inter's vertical metrics and names; name it as our own build (OFL: modified fonts).
    for rec in merged["name"].names:
        if rec.nameID in (1, 4, 6, 16):
            s = rec.toUnicode().replace("Inter", "Photos Sans")
            rec.string = s.replace(" ", "") if rec.nameID == 6 else s
    merged.save(f"{OUT}/{fname}")
    print(fname, "glyphs", len(merged.getGlyphOrder()), "hebrew", sum(1 for c in merged.getBestCmap() if 0x5D0 <= c <= 0x5EA))
