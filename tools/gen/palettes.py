# palettes.py <res>: the colours and styles of the themes added in 2.11 and 2.12 (the first fourteen are hand-written
# in values/theme_colors.xml, values-night/theme_colors.xml and values/themes.xml). Writes
# values/theme_colors_more.xml, values-night/theme_colors_more.xml and values/themes_more.xml.
#
# Each theme is given as bg -> bg2 (screen gradient), card, card border, fg, fg2 (secondary text), accent, accent2,
# for light and for dark. Every fg is at least 7:1 on its card, every fg2 at least 4.5:1 and every accent at least
# 3:1 (WCAG 2); check() below fails the run if a change breaks that. Names are neutral on purpose: the comment says
# what each theme is inspired by, nothing in the app does.
import sys

KEYS = ("bg", "bg2", "card", "border", "fg", "fg2", "accent", "accent2")
T = {
    # Apple's Liquid Glass (iOS 26 / CarPlay): frosted cards over a vivid gradient
    "glass": dict(label="Glass",
        light=("#C9D8F2", "#F2D6E6", "#B8FFFFFF", "#D9DEEA", "#0A0A0F", "#3C3C43", "#007AFF", "#C55300"),
        dark=("#0E1330", "#3A1747", "#1FFFFFFF", "#38FFFFFF", "#FFFFFF", "#C9CCDA", "#64B5FF", "#FFB340"),
        solid=dict(light="#F7F8FC", dark="#262A45")),       # what the translucent card looks like on the gradient
    # Mercedes MBUX Hyperscreen: black glass, rose-gold accents, floating content
    "halo": dict(label="Halo",
        light=("#F7F4F2", "#ECE5E1", "#FFFFFF", "#E6D5CF", "#15161B", "#474B57", "#A65A47", "#2F5BD3"),
        dark=("#000000", "#0B1022", "#0D0F17", "#3A2C2A", "#F4F1EE", "#ADB3C2", "#E6A595", "#5A8CFF")),
    # Dracula / Alucard
    "nocturne": dict(label="Nocturne",
        light=("#FFFBEB", "#ECE9DF", "#FFFDF5", "#DEDCCF", "#1F1F1F", "#6C664B", "#A3144D", "#644AC9"),
        dark=("#282A36", "#191A21", "#343746", "#44475A", "#F8F8F2", "#C0C4DA", "#FF79C6", "#8BE9FD")),
    # Kanagawa (after Hokusai's Great Wave): Lotus / Wave
    "wave": dict(label="Wave",
        light=("#F2ECBC", "#E5DDB0", "#F9F5DC", "#D5CEA3", "#43436C", "#545464", "#4D699B", "#C84053"),
        dark=("#1F1F28", "#16161D", "#2A2A37", "#54546D", "#DCD7BA", "#C8C093", "#E6C384", "#D27E99")),
    # Solarized
    "lagoon": dict(label="Lagoon",
        light=("#FDF6E3", "#EEE8D5", "#FFFCF2", "#DDD6C1", "#002B36", "#586E75", "#268BD2", "#CB4B16"),
        dark=("#002B36", "#001E26", "#073642", "#0E4B59", "#FDF6E3", "#93A1A1", "#B58900", "#2AA198")),
    # Rivian's 2025 cel-shaded interface: ink outlines, signal yellow
    "trail": dict(label="Trail",
        light=("#F3EFE4", "#E4DECD", "#FFFDF6", "#1E2528", "#1B2124", "#4A5457", "#9A6A00", "#0F7C70"),
        dark=("#161B1E", "#1F2629", "#222A2E", "#5D7076", "#F6F2E9", "#B8C1C3", "#FFC72C", "#6FD3C4")),
    # Material 3 Expressive, mint seed: tonal fills, pills
    "tonal": dict(label="Tonal",
        light=("#F4FBF8", "#E3EAE7", "#DDEBE6", "#BEC9C5", "#161D1C", "#3F4947", "#006A60", "#3D6373"),
        dark=("#0E1513", "#161D1B", "#1F2A27", "#3F4946", "#DDE4E1", "#BEC9C5", "#82D5C8", "#ADCAE6")),
    # BMW Panoramic iDrive: a band of information across the top
    "panorama": dict(label="Panorama",
        light=("#F2F3F5", "#E3E6EA", "#FFFFFF", "#CDD3DB", "#0B0E13", "#4B5361", "#1C69D4", "#C4161C"),
        dark=("#000000", "#0A0D12", "#11151B", "#262C35", "#F5F7FA", "#A3ACB9", "#3FA9F5", "#E3262F")),
    # Rosé Pine: Dawn / Main
    "dusk": dict(label="Dusk",
        light=("#FAF4ED", "#F2E9E1", "#FFFAF3", "#DFDAD9", "#4F4A70", "#6B6788", "#B4637A", "#286983"),
        dark=("#191724", "#16141F", "#1F1D2E", "#403D52", "#E0DEF4", "#908CAA", "#EBBCBA", "#F6C177")),
    # Gruvbox: retro warm instruments
    "campfire": dict(label="Campfire",
        light=("#FBF1C7", "#F2E5BC", "#F9F5D7", "#D5C4A1", "#282828", "#665C54", "#AF3A03", "#427B58"),
        dark=("#282828", "#1D2021", "#32302F", "#504945", "#FBF1C7", "#BDAE93", "#FABD2F", "#8EC07C")),
    # ---- 2.12: after famous premium car interfaces and the best-selling paid car launchers ----
    # the big-gauge dashboards of the paid car launchers (AGAMA, CarWebGuru): no car, a speedometer in the middle
    "velocity": dict(label="Velocity",
        light=("#EEF3F8", "#DCE6F0", "#FFFFFF", "#C9D6E3", "#0A1622", "#44566A", "#0072BF", "#6D3FD1"),
        dark=("#05080F", "#0B1526", "#101B2C", "#1E3550", "#EAF6FF", "#9DB4CC", "#00D1FF", "#8B6CFF")),
    # a luxury watch dial (Rolls-Royce / Bentley clocks, Swiss watches): no car, gold on navy or ivory
    "chrono": dict(label="Chrono",
        light=("#F6F1E7", "#EAE1CF", "#FFFCF5", "#D9CBAE", "#1C1A16", "#5E5546", "#8A6A22", "#8A2230"),
        dark=("#0A1020", "#121A30", "#141D33", "#2E3550", "#F3EBDD", "#B9AE98", "#D4AF61", "#E0605A")),
    # Italian supercar cockpits: hexagons, black and orange, a segmented speed bar
    "apex": dict(label="Apex",
        light=("#F3F3F1", "#E2E2DE", "#FFFFFF", "#CFCFC8", "#0D0D0D", "#4A4A45", "#C24E00", "#7A6200"),
        dark=("#060606", "#121212", "#151515", "#33302A", "#F5F5F0", "#A8A69E", "#FF7A1A", "#F5D10A")),
    # synthwave / outrun: a striped sun over a neon grid
    "outrun": dict(label="Outrun",
        light=("#FFE3F1", "#D7EEFF", "#FFF6FB", "#F1C2DD", "#24103A", "#5D4775", "#C2187A", "#00798A"),
        dark=("#12002A", "#3A0B52", "#1E0A36", "#4A1D6E", "#FFF0FA", "#D0B6E6", "#FF2E97", "#21E6F0")),
    # Nothing OS: monochrome, a dot-matrix clock and speed, one red dot; no car
    "dot": dict(label="Dot",
        light=("#EDEDED", "#E4E4E4", "#FAFAFA", "#D6D6D6", "#000000", "#555555", "#D71921", "#5A5A5A"),
        dark=("#000000", "#000000", "#111111", "#262626", "#FFFFFF", "#A0A0A0", "#FF3B3B", "#BDBDBD")),
    # German virtual cockpits (Audi, Porsche): two round instruments either side of the car
    "cockpit": dict(label="Cockpit",
        light=("#ECEEF1", "#DADDE2", "#FFFFFF", "#C7CCD3", "#0B0D10", "#4C535C", "#B8001F", "#2D5B9A"),
        dark=("#05070A", "#10141A", "#12161C", "#2A3038", "#F2F4F7", "#A0A8B3", "#FF2D3F", "#5AA9FF")),
    # a fighter-jet head-up display: phosphor green lines, a big heading; no car
    "pilot": dict(label="Pilot",
        light=("#EEF2EA", "#E0E7DA", "#F8FBF5", "#B9C9B4", "#0B2210", "#3E5843", "#1B7F3A", "#9A5800"),
        dark=("#020604", "#06120A", "#07140C", "#1D5A30", "#C8FFD4", "#7FCB95", "#3BFF6E", "#FFC83D")),
    # ---- 2.14: six more, after design that is famous well beyond cars ----
    # the northern lights over a Scandinavian winter night (Polestar's calm, Nordic light)
    "aurora": dict(label="Aurora",
        light=("#E3F3F0", "#E8E4F6", "#FFFFFF", "#CFE2DE", "#0B1F24", "#3F5A60", "#007A63", "#6A44C2"),
        dark=("#03101A", "#0B1430", "#0D1B29", "#1D3A4A", "#E8FFF8", "#9CC2C0", "#3DF5B0", "#B48CFF")),
    # Japanese craft as in Lexus interiors: kumiko lattice, washi paper, indigo and vermilion
    "kumiko": dict(label="Kumiko",
        light=("#F5F0E6", "#ECE4D3", "#FFFBF3", "#DCCFB6", "#1A1F33", "#4F5368", "#B7282E", "#27467A"),
        dark=("#0D1322", "#141B2E", "#172036", "#2C3756", "#F3ECDD", "#B3AC9C", "#F0645A", "#8FB0E8")),
    # Frutiger Aero, the glossy 2000s look: blue sky, green hills, bubbles
    "aero": dict(label="Aero",
        light=("#BDE5FF", "#E6F7DC", "#F3FAFF", "#A8D4EE", "#062A40", "#355A70", "#0A72B5", "#2B7F1C"),
        dark=("#04223A", "#082F25", "#0B2E48", "#1E5778", "#F0FAFF", "#A7CDE0", "#4FC3FF", "#7EE06A")),
    # a newspaper front page: masthead, serif type, column rules, newsprint
    "gazette": dict(label="Gazette",
        light=("#F2EDE1", "#EAE3D2", "#FAF6EC", "#2A2723", "#141210", "#4E4840", "#9E1B1B", "#1F4E79"),
        dark=("#121110", "#191715", "#1C1A17", "#6E665A", "#F2ECDF", "#B5AC9C", "#E8655A", "#8DB6E2")),
    # the starlight headliner of Rolls-Royce: fibre-optic stars and shooting stars, champagne details
    "starlight": dict(label="Starlight",
        light=("#F3EEF6", "#E7DFEE", "#FFFFFF", "#DDD2E4", "#1A1424", "#504761", "#7A5A1E", "#5B3FA8"),
        dark=("#05040C", "#130B24", "#110D1E", "#2C2340", "#F6F1FF", "#B2A9C6", "#E3C88A", "#A08CFF")),
    # Braun and Dieter Rams: a plain clock with a yellow seconds hand, round buttons, a speaker grille; no car
    "bauhaus": dict(label="Bauhaus",
        light=("#E8E6E1", "#DCD9D1", "#F5F4F0", "#CFCBC2", "#1B1B1A", "#55534E", "#2B2B2A", "#9A6400"),
        dark=("#171716", "#0E0E0D", "#232321", "#3A3936", "#F2F1EC", "#A9A69E", "#E8E6DF", "#FFC21A")),
    # 2.31: a custom head-unit screen (the owner's picture): graphite cards, a rail of apps, a big live map; signal red
    "atlas": dict(label="Atlas",
        light=("#EEF0F3", "#E1E4EA", "#FFFFFF", "#D5D9E0", "#101318", "#4A5160", "#C4271D", "#1F5FAF"),
        dark=("#07080A", "#111318", "#15181D", "#272B33", "#F4F6F9", "#A9AFBA", "#FF5A4E", "#5AB0FF")),
    # 2.15, the animated Drive themes (SceneView draws the world; these are the frosted cards over it). bg/bg2 only
    # show for a moment before the scene's first frame. The cards are see-through, so "solid" is what they look like.
    # a country highway lined with trees
    "highway": dict(label="Highway",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#1E6FD9", "#2E7D32"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#64B5FF", "#7CD67F"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # a city avenue at the foot of towers
    "metro": dict(label="Metro",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#1565C0", "#B23C8A"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#7FB8FF", "#FF8AD0"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # a coast road above the sea
    "coast": dict(label="Coast",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#00739E", "#C2185B"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#4FD0FF", "#FF9EC4"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # a desert highway through the dunes
    "dunes": dict(label="Dunes",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#B4500C", "#1E6FA8"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FFB066", "#7CC4FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # a winter mountain pass
    "alpine": dict(label="Alpine",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#1F5FA8", "#2E7D5B"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#8EC2FF", "#7FD8B0"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Karakoram Highway along the Indus, with painted trucks
    "karakoram": dict(label="Karakoram",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#0F7A6E", "#B8460E"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#5FE0CF", "#FFA060"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # monsoon rain on a wet road
    "monsoon": dict(label="Monsoon",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#2563A8", "#4F7A2A"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#8FC0F5", "#A6D27A"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # cherry blossom avenues below a snow-capped volcano
    "sakura": dict(label="Sakura",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#C2185B", "#2E6E9E"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FF8FBE", "#8EC8FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # synthwave: a neon grid, a striped sun, glowing palms
    "neon": dict(label="Neon",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#B0126E", "#00727F"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FF5FBF", "#3EE8FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # a mountain valley at sundown: violet and orange sky, snow peaks lit by the setting sun (2.19, the owner's picture)
    "sunset": dict(label="Sunset",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#B5452A", "#6A3FA0"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FFA27A", "#C6A2FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Faisal Mosque below the Margalla Hills (2.19 background)
    "islamabad": dict(label="Islamabad",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#1F6B3A", "#2E5FA8"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#6FD39A", "#8FC0F5"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Badshahi Mosque at evening (2.19 background)
    "badshahi": dict(label="Badshahi",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#A8432C", "#2E5FA8"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FF9B7E", "#8FC0F5"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Pakistan Monument and the national flag (2.19 background)
    "monument": dict(label="Monument",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#01612C", "#2E5FA8"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#5FD08E", "#8FC0F5"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # Mazar-e-Quaid among palms (2.19 background)
    "karachi": dict(label="Karachi",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#0E6E8C", "#2E7D32"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#6FD0EE", "#A6D27A"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # Minar-e-Pakistan, jacaranda in flower (2.19 background)
    "minar": dict(label="Minar",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#7A3FB0", "#2E6E9E"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#C9A2FF", "#8EC8FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Swat valley and its river (2.19 background)
    "swat": dict(label="Swat",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#1F6B4A", "#2563A8"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#6FD3A8", "#8FC0F5"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Bosphorus Bridge at dusk (2.19 background)
    "bosphorus": dict(label="Bosphorus",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#2E4FA0", "#B5452A"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#9FB8FF", "#FFA27A"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # a country road through sunflower fields (2.25 background)
    "sunflower": dict(label="Sunflower",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#9A5B00", "#2E6E9E"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FFC94A", "#8EC8FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # an avenue of cherry blossom by a lake below a snow-capped volcano (2.25 background)
    "cherry": dict(label="Cherry",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#C2185B", "#2E6E9E"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#FF8FBE", "#8EC8FF"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
    # the Blue Mosque at dusk (2.19 background)
    "bluemosque": dict(label="Bluemosque",
        light=("#DCEBF7", "#EEF4F8", "#D6FFFFFF", "#290D1420", "#0D1420", "#3D4756", "#3A4FA8", "#B5452A"),
        dark=("#070B16", "#111827", "#C40A0E16", "#26FFFFFF", "#F4F7FB", "#B4BFCE", "#A8B8FF", "#FFA27A"),
        solid=dict(light="#F2F5F8", dark="#12161E")),
}

def rgb(h): h = h.lstrip("#")[-6:]; return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
def lum(h): return sum(w * (c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4) for w, c in zip((0.2126, 0.7152, 0.0722), rgb(h)))
def ratio(a, b): la, lb = sorted((lum(a), lum(b)), reverse=True); return (la + 0.05) / (lb + 0.05)
def mix(a, b, t): return "#" + "".join(f"{round((x * (1 - t) + y * t) * 255):02X}" for x, y in zip(rgb(a), rgb(b)))
def argb(h, alpha="FF"): h = h.lstrip("#"); return "#" + (h if len(h) == 8 else alpha + h)

def colours(name, mode):
    p = dict(zip(KEYS, T[name][mode])); dark = mode == "dark"
    solid = T[name].get("solid", {}).get(mode, p["card"])
    on = "#FFFFFF" if ratio(p["accent"], "#FFFFFF") >= ratio(p["accent"], "#000000") else mix(p["bg"], "#000000", 0.3)
    if ratio(p["accent"], on) < 4.5: on = "#000000" if ratio(p["accent"], "#000000") > ratio(p["accent"], "#FFFFFF") else "#FFFFFF"
    return solid, {
        "cScreenTop": argb(p["bg"]), "cScreenBottom": argb(p["bg2"]), "cRail": argb(p["card"]), "cCard": argb(p["card"]),
        "cTile": argb(p["card"]), "cHair": argb(p["border"]), "cFg": argb(p["fg"]), "cSoft": argb(mix(p["fg"], p["fg2"], 0.5)),
        "cMuted": argb(p["fg2"]), "cAccent": argb(p["accent"]), "cOnAccent": argb(on), "cGlow": argb(p["accent"], "33"),
        "cDial": "#0DFFFFFF" if dark else argb(p["fg"], "0F"), "cTick": argb(mix(p["fg"], p["fg2"], 0.5)),
        "cTick2": argb(p["fg2"], "99"), "cAccent2": argb(p["accent2"]),
    }

def check():
    bad = []
    for n in T:
        for m in ("light", "dark"):
            p = dict(zip(KEYS, T[n][m])); card = T[n].get("solid", {}).get(m, p["card"])
            for k, need in (("fg", 7), ("fg2", 4.5), ("accent", 3), ("accent2", 3)):
                r = ratio(p[k], card)
                if r < need: bad.append(f"{n} {m}: {k} {r:.2f} < {need}")
    if bad: sys.exit("contrast too low:\n  " + "\n  ".join(bad))

if __name__ == "__main__":
    check()
    R = sys.argv[1]
    for mode, folder in (("light", "values"), ("dark", "values-night")):
        out = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Generated by tools/gen/palettes.py: do not edit. -->", "<resources>"]
        for n in T:
            for k, v in colours(n, mode)[1].items(): out.append(f'    <color name="{n}_{k}">{v}</color>')
        open(f"{R}/{folder}/theme_colors_more.xml", "w").write("\n".join(out + ["</resources>", ""]))
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Generated by tools/gen/palettes.py: do not edit. -->", "<resources>"]
    for n, t in T.items():
        out.append(f'    <style name="Theme.CarLCD.{t["label"]}">')
        for k in colours(n, "light")[1]: out.append(f'        <item name="{k}">@color/{n}_{k}</item>')
        out.append("    </style>")
    open(f"{R}/values/themes_more.xml", "w").write("\n".join(out + ["</resources>", ""]))
    print("palettes written:", ", ".join(T))
