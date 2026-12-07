# previews.py <res> theme...: turns the sweep.sh screenshots ($CARLCD_WORK/e_<theme>_light|dark.png) into the
# Themes page previews: the 24 px status bar and 48 px navigation bar cropped off, scaled to 480x243 and saved as
# WebP (light in drawable-nodpi, dark in drawable-night-nodpi). An older PNG of the same name is removed.
import os, sys
from PIL import Image

S = os.environ.get("CARLCD_WORK", "/tmp/carlcd")
R = sys.argv[1]
for t in sys.argv[2:]:
    for mode, folder in (("light", "drawable-nodpi"), ("dark", "drawable-night-nodpi")):
        im = Image.open(f"{S}/e_{t}_{mode}.png").convert("RGB")
        im = im.crop((0, 24, im.width, im.height - 48)).resize((480, 243), Image.LANCZOS)
        out = f"{R}/{folder}/preview_{t}"
        if os.path.exists(out + ".png"): os.remove(out + ".png")
        im.save(out + ".webp", "WEBP", quality=86, method=4)
print("previews written:", len(sys.argv) - 2)
