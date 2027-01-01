import sys, json
R=sys.argv[1]; SZ=json.load(open("sizes.json"))
NS='xmlns:android="http://schemas.android.com/apk/res/android"'
CLICK='android:clickable="true" android:focusable="true"'
BL='@drawable/focus_bg'
MED='android:fontFamily="sans-serif-medium"'; LIGHT='android:fontFamily="sans-serif-light"'; BOLD='android:textStyle="bold"'
CARD='android:background="@drawable/card_bg"'; GC='android:layout_gravity="center"'
def idattr(i): return f'android:id="@+id/{i}" ' if i else ''
def T(text="",size=16,color="cFg",id=None,extra=""):
    return f'<TextView {idattr(id)}android:layout_width="wrap_content" android:layout_height="wrap_content" android:text="{text}" android:textSize="{size}sp" android:textColor="?attr/{color}" android:includeFontPadding="false" {extra}/>\n'
def I(src,w,h=None,id=None,extra=""):
    return f'<ImageView {idattr(id)}android:layout_width="{w}dp" android:layout_height="{h or w}dp" android:src="@drawable/{src}" {extra}/>\n'
def L(ch,orient="horizontal",w="match_parent",h="wrap_content",extra="",id=None):
    return f'<LinearLayout {idattr(id)}android:layout_width="{w}" android:layout_height="{h}" android:orientation="{orient}" android:baselineAligned="false" {extra}>\n'+"".join(ch)+'</LinearLayout>\n'
def F(ch,w="match_parent",h="wrap_content",extra="",id=None):
    return f'<FrameLayout {idattr(id)}android:layout_width="{w}" android:layout_height="{h}" {extra}>\n'+"".join(ch)+'</FrameLayout>\n'
def V(w,h,bg,extra=""): return f'<View android:layout_width="{w}" android:layout_height="{h}" android:background="{bg}" {extra}/>\n'
def SP(): return '<Space android:layout_width="0dp" android:layout_height="1dp" android:layout_weight="1" />\n'
def ms(n): return f'android:layout_marginStart="{n}dp"'
def mt(n): return f'android:layout_marginTop="{n}dp"'
def W1(): return 'android:layout_weight="1"'
A=dict(radio=("tile_radio","ic_radio","Radio"),bt=("tile_bt","ic_bluetooth","Bluetooth"),aa=("tile_auto","ic_aa","Android Auto"),
   eq=("tile_eq","ic_eq","Equalizer"),yt=("tile_youtube","ic_youtube","YouTube"),music=("item_music","ic_music","Music"),
   apps=("item_apps","ic_apps","Apps"),theme=("item_theme","ic_theme","Themes"),set=("item_settings","ic_settings","Settings"))
def row(k,w="match_parent",h="0dp",extra='android:layout_weight="1"',icon=34,size=21,grav="center",gap=16):
    i,ic,lb=A[k]
    return L([I(ic,icon),T(lb,size,extra=f'{ms(gap)} {MED}')],w=w,h=h,id=i,extra=f'android:gravity="{grav}" android:background="@drawable/tile_bg" {CLICK} {extra}')
def nav(k,icon=24,size=16,w="0dp",extra='android:layout_weight="1"'):
    i,ic,lb=A[k]
    return L([I(ic,icon),T(lb,size,extra=f'{ms(9)} {MED}')],w=w,h="match_parent",id=i,extra=f'android:gravity="center" android:background="{BL}" {CLICK} {extra}')
def icon(k,box=76,ic_sz=34,size=15):
    i,ic,lb=A[k]
    return L([F([I(ic,ic_sz,extra=GC)],w=f"{box}dp",h=f"{box}dp",extra='android:background="@drawable/tile_bg"'),T(lb,size,extra=f'{mt(8)} {MED}')],
             "vertical",w="0dp",h="match_parent",id=i,extra=f'{W1()} android:gravity="center" android:background="{BL}" {CLICK}')
def sq(k,ic_sz=38,size=17,w="0dp",h="match_parent",extra='android:layout_weight="1"',bg="@drawable/tile_bg"):
    i,ic,lb=A[k]
    return L([I(ic,ic_sz),T(lb,size,extra=f'{mt(9)} {MED}')],"vertical",w=w,h=h,id=i,extra=f'android:gravity="center" android:background="{bg}" {CLICK} {extra}')
def mini(k,sz=30,box=60):     # icon-only button: the picture is small, the place to touch is not
    i,ic,lb=A[k]
    return I(ic,box,id=i,extra=f'android:padding="{(box-sz)//2}dp" android:background="{BL}" {CLICK} android:contentDescription="{lb}"')
def car(k,extra):
    w,h=SZ[k]
    return f'<com.harislcd.launcher.CarView android:id="@+id/car_view" android:layout_width="{w}dp" android:layout_height="{h}dp" android:contentDescription="Toyota Vitz" android:focusable="true" {extra}/>\n'
# the compass is an icon like the apps' (2.17, the owner: "a logo like other apps is enough"); a tap opens the big one.
# s is the size the dial had in the layout: where it was large the icon is a little larger, never the dial itself.
def compass(s,extra=""):
    box=60 if s<100 else 76
    return I("ic_compass",box,id="btn_compass",extra=f'android:padding="{box*2//9}dp" android:background="{BL}" {CLICK} android:contentDescription="Compass" {extra}')
def clock(ts,ps,font=LIGHT,extra=""):
    return L([T("9:41",ts,id="txt_time",extra=font),T("PM",ps,"cMuted",id="txt_ampm",extra=f'{ms(7)} {MED}')],w="wrap_content",extra=extra)
def date(sz,extra=""): return T("Wednesday, November 25",sz,"cMuted",id="txt_date",extra=extra)
def hilo(sz=15,extra=""):
    return L([T("High",sz,"cMuted"),T("--°",sz,id="txt_high",extra=f'{ms(6)} {MED}'),T("Low",sz,"cMuted",extra=ms(16)),T("--°",sz,id="txt_low",extra=f'{ms(6)} {MED}')],w="wrap_content",extra=extra)
def weather_row(icon_sz,temp_sz):
    return [I("ic_sun",icon_sz,id="img_weather"),L([T("--°",temp_sz,id="txt_temp",extra=LIGHT),T("",15,"cSoft",id="txt_cond",extra=mt(2))],"vertical",w="wrap_content",extra=ms(14))]
def wmini(extra=""): return L([I("ic_sun",26,id="img_weather"),T("--°",22,id="txt_temp",extra=ms(8)),T("",14,"cMuted",id="txt_cond",extra=ms(10))],w="wrap_content",extra=f'android:gravity="center_vertical" {extra}')
def speed(sz,usz=17): return [T("0",sz,id="txt_speed",extra=LIGHT),T("km/h",usz,"cMuted",extra=f'{ms(8)} {MED}')]
def heading(sz,dsz=15): return L([T("--",sz,id="txt_heading_card",extra=LIGHT),T("",dsz,"cMuted",id="txt_heading_deg")],"vertical",w="wrap_content",extra=f'android:gravity="center" {ms(14)}')
def label(t,extra=""): return T(t,12.5,"cMuted",extra=f'{MED} android:letterSpacing="0.16" android:textAllCaps="true" {extra}')
def title(sz=13,sp="0.42",extra="",color="cMuted"): return T("VITZ HYBRID",sz,color,id="txt_car_title",extra=f'{MED} android:letterSpacing="{sp}" android:singleLine="true" android:ellipsize="end" {extra}')
def div(h=44,mx=24): return V("1dp",f"{h}dp","?attr/cHair",f'android:layout_marginStart="{mx}dp" android:layout_marginEnd="{mx}dp"')
def wcard(extra="",box=70):
    return L([F([I("ic_sun",int(box*0.58),id="img_weather",extra=GC)],w=f"{box}dp",h=f"{box}dp",extra='android:background="@drawable/tile_bg"'),
      L([T("--°",32,id="txt_temp",extra=MED),T("",15,"cSoft",id="txt_cond")],"vertical",w="wrap_content",extra=ms(16)),SP(),hilo(14)],w="0dp",h="match_parent",extra=f'{"" if "layout_weight" in extra else W1()} {CARD} android:gravity="center_vertical" android:paddingStart="20dp" android:paddingEnd="20dp" {extra}')
def scard(extra=""): return L([label("Speed"),SP()]+speed(52),w="0dp",h="match_parent",extra=f'{W1()} {CARD} android:gravity="center_vertical" android:paddingStart="24dp" android:paddingEnd="26dp" {extra}')
def hcard(extra=""): return L([compass(80),heading(32),SP(),label("Heading")],w="0dp",h="match_parent",extra=f'{W1()} {CARD} android:gravity="center_vertical" android:paddingStart="20dp" android:paddingEnd="24dp" {extra}')
def root(kind,ch,orient="vertical"):
    ex=f'{NS} android:background="@drawable/screen_bg" android:padding="14dp"'
    return '<?xml version="1.0" encoding="utf-8"?>\n'+(L(ch,orient,h="match_parent",extra=ex) if kind=="L" else F(ch,h="match_parent",extra=ex))
# A theme's signature background (BackdropView draws it in code in the theme's colours); see BackdropView.java.
BD=dict(glass="blobs",halo="rays",nocturne="stars",wave="waves",lagoon="ripples",trail="topo",tonal="shapes",panorama="horizon",
        dusk="sunset",campfire="embers",outrun="grid",apex="hex",dot="dots",pilot="hud",chrono="sunburst",velocity="beams",cockpit="arcs",
        aurora="aurora",kumiko="kumiko",aero="bubbles",gazette="newsprint",starlight="starlight",bauhaus="grille")
def save(name,xml):
    if name in BD:   # the screen background moves to a frame under the pattern; the layout keeps its padding
        head='<?xml version="1.0" encoding="utf-8"?>\n'; body=xml[len(head):]
        root_attrs=f'{NS} android:background="@drawable/screen_bg" android:padding="14dp"'
        assert root_attrs in body
        body=body.replace(root_attrs,'android:padding="14dp"',1)
        xml=head+F([f'<com.harislcd.launcher.BackdropView android:layout_width="match_parent" android:layout_height="match_parent" android:tag="{BD[name]}" />\n',body],h="match_parent",extra=f'{NS} android:background="@drawable/screen_bg"')
    open(f"{R}/layout/activity_main_{name}.xml","w").write(xml)
PADNAV='android:paddingStart="16dp" android:paddingEnd="16dp"'
ONE='android:maxLines="1" android:includeFontPadding="false"'
MARQ=' android:singleLine="true" android:ellipsize="marquee" android:marqueeRepeatLimit="marquee_forever"'
# Now Playing buttons are sized for a finger on a moving car: 72 dp previous / next, 84 dp play.
def npbtn(id,ic,sz=72):
    link='android:nextFocusRight="@+id/np_play"' if id=="np_prev" else 'android:nextFocusLeft="@+id/np_play"'
    return I(ic,sz,id=id,extra=f'android:padding="{round(sz*0.26)}dp" android:background="{BL}" {link} {CLICK}')
def npplay(sz=84): return I("ic_play",sz,id="np_play",extra=f'android:padding="{round(sz*0.27)}dp" android:background="@drawable/np_play_bg" android:layout_marginStart="4dp" android:layout_marginEnd="4dp" android:nextFocusLeft="@+id/np_prev" android:nextFocusRight="@+id/np_next" {CLICK}')
def nptv(id,text,size,color,extra=""):
    if "marquee" not in extra: extra+=' android:ellipsize="end"'
    return f'<TextView android:id="@+id/{id}" android:layout_width="match_parent" android:layout_height="wrap_content" android:text="{text}" android:textSize="{size}sp" android:textColor="?attr/{color}" {ONE} {extra}/>\n'
def np(w="0dp",h="match_parent",extra="",wt=True,art=True,bg=None,weight="1",side=72,play=84):
    txt=L([nptv("np_title","Nothing playing",22,"cFg",MED+MARQ),nptv("np_sub","Tap play to start",16,"cMuted",mt(4))],"vertical",w="0dp",extra=f'{W1()} android:layout_marginStart="{14 if art else 4}dp" android:layout_marginEnd="6dp"')
    pic=[F([I("ic_music",28,id="np_art",extra=GC)],w="54dp",h="54dp",extra='android:background="@drawable/tile_bg"')] if art else []
    return L(pic+[txt,npbtn("np_prev","ic_prev",side),npplay(play),npbtn("np_next","ic_next",side)],w=w,h=h,id="np_root",
             extra=f'android:gravity="center_vertical" android:minHeight="{play+4}dp" android:background="{bg or BL}" android:clickable="true" android:focusable="false" '+(f'android:layout_weight="{weight}" ' if wt else "")+extra)
def npcard(extra="",art=False,weight="1.3",side=72,play=84): return np(art=art,weight=weight,side=side,play=play,bg="@drawable/card_focus_bg",extra=f'android:paddingStart="16dp" android:paddingEnd="6dp" {extra}')
def npv(extra="",w="match_parent",h="wrap_content",small=False):
    c='android:gravity="center"'
    return L([nptv("np_title","Nothing playing",20,"cFg",f'{MED} {c} {MARQ}'),nptv("np_sub","Tap play to start",15,"cMuted",f'{mt(2)} {c}'),
              L([npbtn("np_prev","ic_prev"),npplay(),npbtn("np_next","ic_next")],w="wrap_content",extra=f'android:layout_gravity="center_horizontal" android:gravity="center_vertical" {mt(6)}')],
             "vertical",w=w,h=h,id="np_root",extra=f'android:gravity="center" android:background="{BL}" android:clickable="true" android:focusable="false" {extra}')
def dcard(extra=""): return L(speed(46)+[SP(),compass(72),heading(26)],w="0dp",h="match_parent",extra=f'{"" if "layout_weight" in extra else W1()} {CARD} android:gravity="center_vertical" android:paddingStart="22dp" android:paddingEnd="22dp" {extra}')
def infobar(h=104,extra=""):
    return L(speed(42)+[div(44,20),compass(62),heading(26),div(44,18),np(),div(44,8),mini("music"),mini("theme"),mini("set")],
      h=f"{h}dp",extra=f'android:gravity="center_vertical" android:paddingStart="30dp" android:paddingEnd="14dp" {extra}')

# CRIMSON
top=F([wmini('android:layout_gravity="start|center_vertical"'),
       L([V("190dp","2dp","?attr/cAccent"),L([clock(34,18,BOLD),date(13,'android:letterSpacing="0.12"')],"vertical",w="wrap_content",extra='android:gravity="center_horizontal" android:layout_marginStart="22dp" android:layout_marginEnd="22dp"'),V("190dp","2dp","?attr/cAccent")],w="wrap_content",extra=f'{GC} android:gravity="center_vertical"')],h="62dp")
side=lambda ks: L([row(k,extra=f'{W1()} android:paddingStart="34dp" {mt(0 if n==0 else 12)}',grav="center_vertical") for n,k in enumerate(ks)],"vertical",w="250dp",h="match_parent")
mid=L([side(["radio","bt","aa"]),F([car("crimson",GC)],w="0dp",h="match_parent",extra=W1()),side(["eq","yt","apps"])],h="0dp",extra=f'{W1()} {mt(10)}')
save("crimson",root("L",[top,mid,infobar(104,f'{CARD} {mt(12)}')]))

# IVORY
iv=[car("ivory",f'android:layout_gravity="top|center_horizontal" android:layout_marginTop="{(446-SZ["ivory"][1])//2+6}dp"'),
    L([V("4dp","match_parent","?attr/cAccent"),L([clock(62,20),date(17)],"vertical",w="wrap_content",extra=ms(16))],w="wrap_content",extra='android:layout_gravity="top|start" android:layout_marginTop="10dp"'),
    L([mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="top|end"'),
    L([L([wcard(),npcard(ms(14),weight="1.5"),dcard(ms(14))],h="112dp"),L([nav(k,26,17) for k in ["radio","bt","aa","eq","yt","music","apps"]],h="60dp",extra=mt(6))],"vertical",extra='android:layout_gravity="bottom"')]
save("ivory",root("F",iv))

# GOLD
gtop=L([SP(),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical"')
gl=L([clock(66,22),date(18,mt(4)),V("92dp","1dp","?attr/cAccent",mt(22)),
      L([L(weather_row(46,40),extra='android:gravity="center_vertical"'),hilo(15,mt(14))],"vertical",extra=f'{CARD} android:padding="20dp" {mt(26)}')],"vertical",w="290dp",h="match_parent",extra='android:gravity="center_vertical"')
gr=L([L([label("Driving"),V("0dp","1dp","?attr/cAccent",f'{W1()} {ms(14)}')],extra='android:gravity="center_vertical"'),
      L(speed(50,17),w="wrap_content",extra=f'android:layout_gravity="center_horizontal" android:gravity="bottom" {mt(8)}'),
      compass(80,f'android:layout_gravity="center_horizontal" {mt(6)}'),
      L([T("--",26,id="txt_heading_card",extra=LIGHT),T("",16,"cMuted",id="txt_heading_deg",extra=ms(10))],w="wrap_content",extra=f'android:layout_gravity="center_horizontal" android:gravity="center_vertical" {mt(4)}'),V("match_parent","1dp","?attr/cHair",mt(8)),npv(mt(8))],
     "vertical",w="290dp",extra=f'{CARD} android:paddingStart="20dp" android:paddingEnd="20dp" android:paddingTop="16dp" android:paddingBottom="12dp" android:layout_gravity="center_vertical"')
gmid=L([gl,F([car("gold",GC)],w="0dp",h="match_parent",extra=W1()),gr],h="0dp",extra=W1())
save("gold",root("L",[gtop,V("match_parent","1dp","?attr/cAccent",'android:alpha="0.55"'),gmid,V("match_parent","1dp","?attr/cAccent",'android:alpha="0.35"'),
     L([icon(k) for k in ["radio","bt","aa","eq","yt","music","apps"]],h="124dp",extra='android:paddingStart="60dp" android:paddingEnd="60dp"')]))

# FOREST
g=lambda ks,first: L([row(k,w="0dp",h="match_parent",extra=f'{W1()} {ms(0 if n==0 else 12)}',icon=30,size=20) for n,k in enumerate(ks)],h="62dp",extra="" if first else mt(8))
fo=[car("forest",f'android:layout_gravity="top|center_horizontal" android:layout_marginTop="{(408-SZ["forest"][1])//2+4}dp"'),
    L([clock(58,20),date(16,'android:letterSpacing="0.12"')],"vertical",w="wrap_content",extra='android:layout_gravity="top|start" android:layout_marginStart="14dp" android:layout_marginTop="6dp"'),
    L([wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="top|end" android:gravity="center_vertical"'),
    L([L([label("Speed"),L(speed(58),w="wrap_content",extra=f'android:gravity="bottom" {mt(8)}')],"vertical",w="0dp",extra=f'{W1()} android:gravity="center"'),
       L([np(w="match_parent",h="92dp",wt=False,bg="@drawable/card_focus_bg",extra='android:paddingStart="14dp" android:paddingEnd="8dp" android:layout_marginBottom="8dp"'),g(["radio","bt","aa"],True),g(["eq","yt","apps"],False)],"vertical",w="760dp"),
       L([compass(92),heading(32)],w="0dp",extra=f'{W1()} android:gravity="center"')],extra='android:layout_gravity="bottom" android:gravity="center_vertical"')]
save("forest",root("F",fo))

# VIOLET
i_,ic_,_=A["theme"]
themepill=L([I(ic_,22),T("Themes",15,extra=f'{ms(8)} {MED}')],w="wrap_content",id=i_,extra=f'android:gravity="center_vertical" android:background="@drawable/tile_bg" android:paddingStart="14dp" android:paddingEnd="16dp" android:paddingTop="9dp" android:paddingBottom="9dp" {CLICK} {mt(12)}')
vw=L(weather_row(52,42)+[SP(),L([label("Weather",'android:layout_gravity="end"'),hilo(15,mt(12))],"vertical",w="wrap_content")],w="0dp",h="match_parent",extra=f'{W1()} {CARD} android:gravity="center_vertical" android:paddingStart="26dp" android:paddingEnd="26dp"')
vd=L(speed(58)+[SP(),compass(80),heading(32)],w="0dp",h="match_parent",extra=f'{W1()} {CARD} android:gravity="center_vertical" android:paddingStart="28dp" android:paddingEnd="30dp" {ms(14)}')
vi=[car("violet",f'android:layout_gravity="top|center_horizontal" android:layout_marginTop="{66+(450-SZ["violet"][1])//2}dp"'),
    L([nav(k,22,15) for k in ["radio","bt","aa","eq","yt","music","apps","set"]],h="66dp",extra=CARD),
    L([themepill],"vertical",w="wrap_content",extra='android:layout_gravity="top|start" android:layout_marginTop="84dp" android:layout_marginStart="12dp"'),
    L([clock(34,20,BOLD),date(16,mt(2))],"vertical",w="wrap_content",extra='android:layout_gravity="top|end" android:layout_marginTop="84dp" android:layout_marginEnd="12dp" android:gravity="end"'),
    L([vw,npcard(ms(14)),vd],h="104dp",extra='android:layout_gravity="bottom"')]
save("violet",root("F",vi))

# SILVER: clock panel left, 2 x 3 grid of square tiles right, info bar below
sl=L([clock(54,18),date(16,f'{mt(6)} android:letterSpacing="0.1"'),V("match_parent","1dp","?attr/cHair",mt(24)),
      L([I("ic_sun",34,id="img_weather"),L([T("--°",28,id="txt_temp",extra=MED),T("",14,"cSoft",id="txt_cond")],"vertical",w="wrap_content",extra=ms(14))],extra=f'android:background="@drawable/tile_bg" android:gravity="center_vertical" android:padding="16dp" {mt(24)}')],
     "vertical",w="232dp",h="match_parent",extra='android:gravity="center_vertical"')
grow=lambda a,b,first: L([sq(a),sq(b,extra=f'{W1()} {ms(12)}')],h="0dp",extra=f'{W1()} '+("" if first else mt(12)))
sgrid=L([grow("radio","bt",True),grow("aa","eq",False),grow("yt","apps",False)],"vertical",w="312dp",h="match_parent")
smid=L([sl,V("1dp","match_parent","?attr/cHair",'android:layout_marginStart="12dp"'),F([car("silver",GC)],w="0dp",h="match_parent",extra=W1()),sgrid],h="0dp",extra=f'{W1()} {mt(4)}')
stop=L([V("120dp","1dp","?attr/cMuted"),title(17,"0.6",'android:layout_marginStart="22dp" android:layout_marginEnd="22dp"',"cFg"),V("120dp","1dp","?attr/cMuted")],h="34dp",extra='android:gravity="center"')
save("silver",root("L",[smid,V("match_parent","1dp","?attr/cHair",mt(8)),infobar(104)]))

# SKY: three glass cards across the top, a column of tiles on the right, clock bottom-left
sk=[car("sky",f'android:layout_gravity="bottom|start" android:layout_marginStart="{(1090-SZ["sky"][0])//2}dp" android:layout_marginBottom="{56+(444-SZ["sky"][1])//2}dp"'),
    L([wcard('android:layout_weight="1.02"',box=50),npcard(ms(14),weight="1.38",side=68,play=80),dcard(ms(14)+' android:layout_weight="0.86"')],h="104dp",extra='android:layout_marginEnd="162dp"'),
    L([sq(k,ic_sz=32,size=15,w="match_parent",h="0dp",extra=f'{W1()} '+("" if n==0 else mt(10))) for n,k in enumerate(["radio","bt","aa","eq","yt"])],"vertical",w="148dp",h="match_parent",extra='android:layout_gravity="end" android:layout_marginBottom="60dp"'),
    L([clock(34,18,BOLD),date(15,'android:letterSpacing="0.1"')],"vertical",w="wrap_content",extra='android:layout_gravity="bottom|start" android:layout_marginStart="8dp"'),
    L([mini("music"),mini("apps"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="bottom|end"')]
save("sky",root("F",sk))

# NOIR: nothing but the car; links in the corners
def link(k,w=104,ic_sz=32,size=16):
    i,ic,lb=A[k]
    return L([I(ic,ic_sz),T(lb,size,extra=f'{mt(8)} {MED}')],"vertical",w=f"{w}dp",id=i,extra=f'android:gravity="center" android:background="{BL}" android:paddingTop="8dp" android:paddingBottom="8dp" {CLICK}')
no=[car("noir",f'{GC} android:layout_marginBottom="26dp"'),
    L([link("radio"),link("bt"),link("aa",126),link("music")],w="wrap_content",extra='android:layout_gravity="top|start"'),
    L([clock(46,22),date(16,'android:letterSpacing="0.12"'),wmini(mt(10))],"vertical",w="wrap_content",extra='android:layout_gravity="top|end" android:gravity="end" android:layout_marginEnd="8dp"'),
    L([np(w="440dp",h="wrap_content",wt=False,art=False),div(34,14)]+speed(36)+[div(34,14),compass(54),heading(22)],w="wrap_content",extra='android:layout_gravity="bottom|start" android:gravity="center_vertical" android:layout_marginStart="10dp" android:layout_marginBottom="8dp"'),
    L([link("eq"),link("yt"),link("apps"),link("theme"),link("set")],w="wrap_content",extra='android:layout_gravity="bottom|end"')]
save("noir",root("F",no))

# AMBER: big centred clock, two capsules of apps at the bottom with the driving info between them
def cell(k):
    i,ic,lb=A[k]
    return L([I(ic,30),T(lb,16,extra=f'{mt(8)} {MED}')],"vertical",w="0dp",h="match_parent",id=i,extra=f'{W1()} android:gravity="center" android:background="{BL}" {CLICK}')
caps=lambda ks: L([x for n,k in enumerate(ks) for x in (([V("1dp","52dp","?attr/cHair",'android:layout_gravity="center_vertical"')] if n else [])+[cell(k)])],w="0dp",h="match_parent",extra=f'android:layout_weight="1" {CARD}')
atop=F([L([L(speed(26,14)+[compass(64,ms(18)),T("--",22,id="txt_heading_card",extra=f'{ms(12)} {LIGHT}'),T("",13,"cMuted",id="txt_heading_deg",extra=ms(6))],w="wrap_content",extra='android:gravity="center_vertical"')],"vertical",w="wrap_content",extra='android:layout_gravity="start|center_vertical" android:layout_marginStart="8dp"'),
        L([clock(46,26),date(15,'android:letterSpacing="0.25"')],"vertical",w="wrap_content",extra=f'{GC} android:gravity="center_horizontal"'),
        L([wmini('android:layout_marginEnd="8dp"'),mini("music"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="end|center_vertical" android:gravity="center_vertical"')],h="84dp")
ainfo=npcard('android:layout_marginStart="14dp" android:layout_marginEnd="14dp"',weight="1.5")
save("amber",root("L",[atop,F([car("amber",GC)],h="0dp",extra=W1()),L([caps(["radio","bt","aa"]),ainfo,caps(["eq","yt","apps"])],h="112dp")]))
# NORDIC: a bento grid. The car has the big cell; clock, weather, speed and heading share the small ones.
bcell=lambda ch,extra="": L(ch,"vertical",w="0dp",h="match_parent",extra=f'{W1()} {CARD} android:gravity="center_vertical" android:paddingStart="22dp" android:paddingEnd="14dp" {extra}')
nright=L([L([bcell([clock(50,20),date(16,mt(4))]),bcell([L(weather_row(42,38),w="wrap_content",extra='android:gravity="center_vertical"'),hilo(14,mt(10))],ms(12))],h="0dp",extra=W1()),
          L([bcell([label("Speed"),L(speed(58),w="wrap_content",extra=f'android:gravity="bottom" {mt(6)}')]),
             L([compass(92),heading(30)],w="0dp",h="match_parent",extra=f'{W1()} {CARD} android:gravity="center" {ms(12)}')],h="0dp",extra=f'{W1()} {mt(12)}'),
          np(w="match_parent",h="104dp",wt=False,bg="@drawable/card_focus_bg",extra=f'android:paddingStart="16dp" android:paddingEnd="6dp" {mt(12)}')],"vertical",w="0dp",h="match_parent",extra=f'{W1()} {ms(12)}')
ntop=L([F([car("nordic",GC)],w="0dp",h="match_parent",extra=f'android:layout_weight="1.2" {CARD}'),nright],h="0dp",extra=W1())
ndock=L([sq(k,ic_sz=30,size=15,extra=f'{W1()} '+("" if n==0 else ms(10))) for n,k in enumerate(["radio","bt","aa","eq","yt","music","apps","theme","set"])],h="92dp",extra=mt(12))
save("nordic",root("L",[ntop,ndock]))

# MIDNIGHT: the car on an open stage, one tall panel on the right, a dock of every app along the bottom
mpanel=L([L([clock(60,22),date(17,mt(2))],"vertical",w="wrap_content"),
          L(weather_row(34,30)+[SP(),hilo(14)],extra=f'android:gravity="center_vertical" {mt(14)}'),
          V("match_parent","1dp","?attr/cHair",mt(16)),
          F([npv(h="match_parent")],h="0dp",extra=W1())],"vertical",w="400dp",h="match_parent",extra=f'{CARD} android:paddingStart="22dp" android:paddingEnd="22dp" android:paddingTop="18dp" android:paddingBottom="8dp" {ms(12)}')
mstage=F([car("midnight",'android:layout_gravity="top|center_horizontal" android:layout_marginTop="10dp"'),
          L(speed(54)+[div(40,22),compass(76),heading(28)],w="wrap_content",extra='android:layout_gravity="bottom|center_horizontal" android:gravity="center_vertical" android:layout_marginBottom="4dp"')],w="0dp",h="match_parent",extra=W1())
mdock=L([icon(k,box=58,ic_sz=30,size=14) for k in ["radio","bt","aa","eq","yt","music","apps","theme","set"]],h="104dp",extra=f'{CARD} {mt(12)} android:paddingStart="10dp" android:paddingEnd="10dp"')
save("midnight",root("L",[L([mstage,mpanel],h="0dp",extra=W1()),mdock]))

# MOCHA: the six main apps in a rail on the left, the car in the middle, a stack of cards on the right
krail=L([sq(k,ic_sz=30,size=13,w="match_parent",h="0dp",extra=W1(),bg=BL) for k in ["radio","bt","aa","eq","yt","apps"]],"vertical",w="116dp",h="match_parent",extra=f'{CARD} android:paddingTop="6dp" android:paddingBottom="6dp"')
ktop=L([clock(40,18,BOLD),date(17,ms(18)),SP(),wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"')
kside=L([F([npv(h="match_parent")],h="0dp",extra=f'{W1()} {CARD}'),
         L([label("Speed"),SP()]+speed(50),h="100dp",extra=f'{CARD} android:gravity="center_vertical" android:paddingStart="24dp" android:paddingEnd="24dp" {mt(12)}'),
         L([compass(78),heading(30),SP(),label("Heading")],h="100dp",extra=f'{CARD} android:gravity="center_vertical" android:paddingStart="18dp" android:paddingEnd="24dp" {mt(12)}')],"vertical",w="372dp",h="match_parent")
kmain=L([ktop,L([F([car("mocha",GC)],w="0dp",h="match_parent",extra=W1()),kside],h="0dp",extra=W1())],"vertical",w="0dp",h="match_parent",extra=f'{W1()} {ms(12)}')
save("mocha",root("L",[krail,kmain],"horizontal"))

# CARBON: flat and bare. Speed and heading as instruments on the left, the apps as a plain list on the right.
def line(k):
    i,ic,lb=A[k]
    return L([I(ic,30),T(lb,21,extra=f'{ms(18)} {MED}')],h="0dp",id=i,extra=f'{W1()} android:gravity="center_vertical" android:background="{BL}" android:paddingStart="18dp" {CLICK}')
cleft=L([label("Speed"),T("0",120,id="txt_speed",extra=f'{LIGHT} {mt(2)}'),T("km/h",18,"cMuted",extra=MED),V("96dp","2dp","?attr/cAccent",mt(22)),
         L([compass(96),heading(34)],w="wrap_content",extra=f'android:gravity="center_vertical" {mt(22)}')],"vertical",w="300dp",h="match_parent",extra='android:gravity="center_vertical" android:paddingStart="16dp"')
cright=L([x for n,k in enumerate(["radio","bt","aa","eq","yt","apps"]) for x in (([V("match_parent","1dp","?attr/cHair")] if n else [])+[line(k)])],"vertical",w="300dp",h="match_parent")
ctop=L([clock(36,18,BOLD),date(16,ms(18)),SP(),wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical" android:paddingStart="16dp"')
cmid=L([cleft,F([car("carbon",GC)],w="0dp",h="match_parent",extra=W1()),cright],h="0dp",extra=W1())
save("carbon",root("L",[ctop,V("match_parent","1dp","?attr/cHair"),cmid,V("match_parent","1dp","?attr/cHair"),
     np(w="match_parent",h="100dp",wt=False,extra='android:paddingStart="16dp" android:paddingEnd="6dp"')]))


# ---------- the ten themes of 2.11 ----------
SERIF='android:fontFamily="serif"'; MONO='android:fontFamily="monospace"'
def chip(ch,extra=""): return L(ch,w="wrap_content",h="64dp",extra=f'{CARD} android:gravity="center_vertical" android:paddingStart="18dp" android:paddingEnd="18dp" {extra}')
def hrow(sz=26,dsz=16,extra=""):   # the heading as one line: "NE  45°"
    return L([T("--",sz,id="txt_heading_card",extra=LIGHT),T("",dsz,"cMuted",id="txt_heading_deg",extra=ms(10))],w="wrap_content",extra=f'android:gravity="center_vertical" {extra}')
def cellx(k,size=15,bg=BL,extra=""):
    i,ic,lb=A[k]
    return L([I(ic,30),T(lb,size,extra=f'{mt(8)} {MED} android:maxLines="1"')],"vertical",w="0dp",h="match_parent",id=i,extra=f'{W1()} android:gravity="center" android:background="{bg}" {CLICK} {extra}')
def bigspeed(sz,font=LIGHT,extra=""): return T("0",sz,id="txt_speed",extra=f'{font} {extra}')
def npart(box=190,extra=""):       # a big album-art square (the art itself is set by MainActivity)
    return F([I("ic_music",72,id="np_art",extra=GC)],w=f"{box}dp",h=f"{box}dp",extra=f'android:background="@drawable/tile_bg" {extra}')

ITAL='android:textStyle="bold|italic"'
def gauge(size,look,numsz,font=LIGHT,extra="",unit=True):
    """GaugeView draws the dial; the number is the usual txt_speed laid over its middle."""
    g=f'<com.harislcd.launcher.GaugeView android:id="@+id/gauge_view" android:layout_width="match_parent" android:layout_height="match_parent" android:tag="{look}" />\n'
    num=L([bigspeed(numsz,font)]+([T("km/h",max(14,numsz//5),"cMuted",extra=f'{MED} {mt(2)}')] if unit else []),"vertical",w="wrap_content",extra=f'{GC} android:gravity="center_horizontal"')
    return F([g,num],w=f"{size}dp",h=f"{size}dp",extra=extra)
def dial(size,extra=""): return f'<com.harislcd.launcher.DialClockView android:layout_width="{size}dp" android:layout_height="{size}dp" {extra}/>\n'
def dots(id,text,size,color="cFg",extra=""):
    return f'<com.harislcd.launcher.DotText android:id="@+id/{id}" android:layout_width="wrap_content" android:layout_height="wrap_content" android:text="{text}" android:textSize="{size}sp" android:textColor="?attr/{color}" {extra}/>\n'
def approws(ks,bg,size=19,icon_=30,gap=10,h="match_parent",w="match_parent",extra=""):
    return L([row(k,extra=f'{W1()} android:paddingStart="22dp" {mt(0 if n==0 else gap)}',grav="center_vertical",icon=icon_,size=size).replace('android:background="@drawable/tile_bg"',f'android:background="{bg}"') for n,k in enumerate(ks)],"vertical",w=w,h=h,extra=extra)

# GLASS: frosted chips along the top, the car in the open, a glass player and a glass dock along the bottom
gltop=L([clock(52,20),date(16,f'{ms(16)} android:layout_gravity="bottom" android:layout_marginBottom="10dp"'),SP(),
         chip(speed(36,15)+[div(30,14),compass(52),hrow(22,14,ms(12))]),chip([L([I("ic_sun",28,id="img_weather"),T("--°",24,id="txt_temp",extra=ms(10)),T("",14,"cMuted",id="txt_cond",extra=ms(10))],w="wrap_content",extra='android:gravity="center_vertical"')],ms(10)),
         mini("theme"),mini("set")],h="76dp",extra='android:gravity="center_vertical"')
gldock=L([cellx(k) for k in ["radio","bt","aa","eq","yt","music","apps"]],w="0dp",h="match_parent",extra=f'android:layout_weight="1.75" {CARD} {ms(12)} android:paddingStart="6dp" android:paddingEnd="6dp"')
save("glass",root("L",[gltop,F([car("glass",GC)],h="0dp",extra=W1()),L([npcard(art=True,weight="1.25"),gldock],h="104dp",extra=mt(12))]))

# HALO: black glass; content floats in three columns, the car on a lit floor, a glow line over the app row
hleft=L([clock(60,22),date(16,mt(4)),V("120dp","1dp","?attr/cHair",mt(24)),L(weather_row(40,34),extra=f'android:gravity="center_vertical" {mt(20)}'),hilo(14,mt(10))],"vertical",w="280dp",h="match_parent",extra='android:gravity="center_vertical" android:paddingStart="12dp"')
hmid=F([V("640dp","170dp","@drawable/floor_glow",'android:layout_gravity="bottom|center_horizontal"'),car("halo",GC)],w="0dp",h="match_parent",extra=W1())
hright=L([label("Speed"),L(speed(68),w="wrap_content",extra=f'android:gravity="bottom" {mt(6)}'),compass(96,mt(16)),hrow(26,16,mt(8))],"vertical",w="260dp",h="match_parent",extra='android:gravity="center"')
save("halo",root("L",[L([hleft,hmid,hright],h="0dp",extra=W1()),
     np(w="match_parent",h="96dp",wt=False,extra='android:layout_marginStart="170dp" android:layout_marginEnd="170dp" android:paddingStart="12dp"'),
     V("match_parent","2dp","@drawable/glow_line",f'{mt(6)} android:alpha="0.8"'),
     L([nav(k,24,15) for k in ["radio","bt","aa","eq","yt","music","apps","theme","set"]],h="66dp")]))

# NOCTURNE: a grid of tiles on the left, the car, a tall instrument panel with a glowing speed on the right
ngrow=lambda a,b,first: L([sq(a,ic_sz=34,size=16),sq(b,ic_sz=34,size=16,extra=f'{W1()} {ms(12)}')],h="0dp",extra=f'{W1()} '+("" if first else mt(12)))
ngrid=L([ngrow("radio","bt",True),ngrow("aa","eq",False),ngrow("yt","apps",False)],"vertical",w="300dp",h="match_parent")
# a glow round the text; the padding gives the glow room (a TextView clips its shadow to its own bounds)
GLOWTXT='android:shadowColor="?attr/cAccent" android:shadowRadius="16" android:shadowDx="0" android:shadowDy="0" android:padding="14dp"'
npanel=L([clock(46,18,BOLD),date(15,mt(2)),V("match_parent","1dp","?attr/cHair",mt(16)),label("Speed",mt(16)),
          L([bigspeed(72,LIGHT,GLOWTXT),T("km/h",17,"cMuted",extra=f'{ms(8)} {MED}')],w="wrap_content",extra=f'android:gravity="bottom" {mt(4)}'),
          L([compass(72),heading(28)],extra=f'android:gravity="center_vertical" {mt(12)}'),wmini(mt(16))],
         "vertical",w="300dp",h="match_parent",extra=f'{CARD} android:paddingStart="22dp" android:paddingEnd="18dp" android:gravity="center_vertical"')
nmid=L([ngrid,F([car("nocturne",GC)],w="0dp",h="match_parent",extra=f'{W1()} android:layout_marginStart="12dp" android:layout_marginEnd="12dp"'),npanel],h="0dp",extra=W1())
save("nocturne",root("L",[nmid,L([npcard(art=True),mini("music"),mini("theme"),mini("set")],h="96dp",extra=f'{mt(12)} android:gravity="center_vertical"')]))

# WAVE: ink-wash calm; a serif clock and a column of cards on the right, the car with the instruments on the left
wleft=F([car("wave",f'{GC} android:layout_marginBottom="20dp"'),
         L([mini("music"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="top|start"'),
         L(speed(48)+[div(36,18),compass(64),heading(26)],w="wrap_content",extra='android:layout_gravity="bottom|start" android:gravity="center_vertical" android:layout_marginStart="10dp"')],w="0dp",h="match_parent",extra=W1())
wtiles=lambda ks,first: L([row(k,w="0dp",h="match_parent",extra=f'{W1()} {ms(0 if n==0 else 10)}',icon=28,size=17,gap=10) for n,k in enumerate(ks)],h="58dp",extra=mt(12 if first else 8))
wright=L([clock(76,24,SERIF),date(17,f'{mt(2)} {SERIF}'),V("110dp","2dp","?attr/cAccent",mt(16)),
          L(weather_row(38,32)+[SP(),hilo(14)],extra=f'android:gravity="center_vertical" {mt(16)}'),
          F([npv(h="match_parent")],h="0dp",extra=f'{W1()} {CARD} {mt(16)}'),wtiles(["radio","bt","aa"],True),wtiles(["eq","yt","apps"],False)],
         "vertical",w="440dp",h="match_parent",extra=ms(12))
save("wave",root("L",[wleft,wright],"horizontal"))

# LAGOON: outline tiles; the speed inside a ring on the left, a big compass on the right
ltop=L([clock(36,18,BOLD),date(16,ms(18)),SP(),wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"')
lmid=L([F([gauge(270,"sport",72,LIGHT,GC)],w="290dp",h="match_parent"),F([car("lagoon",GC)],w="0dp",h="match_parent",extra=W1()),
        L([compass(130),hrow(28,16,mt(12))],"vertical",w="240dp",h="match_parent",extra='android:gravity="center"')],h="0dp",extra=W1())
lcells=L([cellx(k,14,"@drawable/outline_bg",'android:layout_marginStart="5dp" android:layout_marginEnd="5dp"') for k in ["radio","bt","aa","eq","yt","apps"]],w="0dp",h="match_parent",extra='android:layout_weight="1.5"')
save("lagoon",root("L",[ltop,lmid,L([lcells,npcard(ms(12),weight="1.4")],h="104dp",extra=mt(12))]))

# TRAIL: heavy ink outlines; clock, weather and a grid of tiles on the left, the car in one big outlined card
INK='android:background="@drawable/ink_bg"'
tgrow=lambda a,b,first: L([sq(a,ic_sz=34,size=16,bg="@drawable/ink_tile_bg"),sq(b,ic_sz=34,size=16,bg="@drawable/ink_tile_bg",extra=f'{W1()} {ms(12)}')],h="0dp",extra=f'{W1()} '+("" if first else mt(12)))
tleft=L([L([clock(54,20),date(15,mt(2)),L(weather_row(34,28)+[SP(),hilo(13)],extra=f'android:gravity="center_vertical" {mt(12)}')],"vertical",extra=f'{INK} android:padding="18dp"'),
         L([tgrow("radio","bt",True),tgrow("aa","eq",False),tgrow("yt","apps",False)],"vertical",h="0dp",extra=f'{W1()} {mt(12)}')],"vertical",w="440dp",h="match_parent")
tright=L([L([title(14,"0.42"),SP(),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical" android:paddingStart="20dp" android:paddingEnd="6dp"'),
          F([car("trail",GC)],h="0dp",extra=W1()),
          L(speed(46)+[div(40,16),compass(62),heading(24),div(40,14),np(art=False)],h="100dp",extra='android:gravity="center_vertical" android:paddingStart="22dp" android:paddingEnd="6dp"')],
         "vertical",w="0dp",h="match_parent",extra=f'{W1()} {INK} {ms(12)}')
save("trail",root("L",[tleft,tright],"horizontal"))

# TONAL: an extra-large clock, tonal pills for the player and every app
tnleft=L([clock(100,26),date(19,mt(4)),L(weather_row(40,34),extra=f'android:gravity="center_vertical" {mt(20)}'),
          L(speed(48)+[div(36,18),compass(64),heading(26)],extra=f'android:gravity="center_vertical" {mt(20)}')],"vertical",w="400dp",h="match_parent",extra='android:gravity="center_vertical" android:paddingStart="16dp"')
save("tonal",root("L",[L([tnleft,F([car("tonal",GC)],w="0dp",h="match_parent",extra=W1())],h="0dp",extra=W1()),
     np(w="match_parent",h="96dp",wt=False,bg="@drawable/pill_card_bg",extra=f'android:paddingStart="22dp" android:paddingEnd="8dp" {mt(12)}'),
     L([sq(k,ic_sz=30,size=14,bg="@drawable/pill_bg",extra=f'{W1()} '+("" if n==0 else ms(10))) for n,k in enumerate(["radio","bt","aa","eq","yt","music","apps","theme","set"])],h="96dp",extra=mt(12))]))

# PANORAMA: one band of information across the top, a two-colour line under it, the car, a row of every app
pband=L([L([clock(40,18,BOLD),date(14,mt(2))],"vertical",w="wrap_content"),div(48,18),
         L([I("ic_sun",32,id="img_weather"),L([T("--°",26,id="txt_temp",extra=MED),T("",13,"cMuted",id="txt_cond")],"vertical",w="wrap_content",extra=ms(10))],w="wrap_content",extra='android:gravity="center_vertical"'),
         div(48,18)]+speed(40)+[div(48,18),compass(64),heading(24),div(48,12),np(art=False)],
        h="100dp",extra=f'{CARD} android:gravity="center_vertical" android:paddingStart="22dp" android:paddingEnd="6dp"')
save("panorama",root("L",[pband,V("match_parent","3dp","@drawable/duo_line",mt(10)),F([car("panorama",GC)],h="0dp",extra=W1()),
     L([icon(k,box=60,ic_sz=30,size=14) for k in ["radio","bt","aa","eq","yt","music","apps","theme","set"]],h="100dp")]))

# DUSK: soft and muted; a tall player card with big album art on the right
dleft=L([L([clock(42,18,BOLD),date(16,ms(16)),SP(),wmini()],h="64dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"'),
         F([car("dusk",GC)],h="0dp",extra=W1()),
         L([sq(k,ic_sz=30,size=14,extra=f'{W1()} '+("" if n==0 else ms(10))) for n,k in enumerate(["radio","bt","aa","eq","yt","apps"])],h="96dp",extra=mt(12))],
        "vertical",w="0dp",h="match_parent",extra=W1())
dright=L([L([SP(),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical"'),npart(190),npv(mt(8)),
          V("match_parent","1dp","?attr/cHair",mt(10)),L(speed(40)+[SP(),compass(56),heading(22)],extra=f'android:gravity="center_vertical" {mt(8)}')],
         "vertical",w="380dp",h="match_parent",extra=f'{CARD} android:gravity="center_horizontal" android:paddingStart="20dp" android:paddingEnd="14dp" android:paddingBottom="12dp" {ms(14)}')
save("dusk",root("L",[dleft,dright],"horizontal"))

# CAMPFIRE: retro instruments; a speed read-out in a mono face, chunky square tiles
cfleft=L([label("Speed"),bigspeed(92,f'{MONO} {BOLD}',mt(2)),T("km/h",18,"cMuted",extra=MED),V("80dp","3dp","?attr/cAccent",mt(14)),
          L([compass(70),heading(26)],w="wrap_content",extra=f'android:gravity="center_vertical" {mt(14)}')],"vertical",w="290dp",h="match_parent",extra=f'{CARD} android:gravity="center_vertical" android:paddingStart="22dp"')
cfright=L([L([clock(54,20,MONO),date(15,mt(2))],"vertical",extra=f'{CARD} android:padding="16dp"'),
           L([I("ic_sun",30,id="img_weather"),T("--°",24,id="txt_temp",extra=f'{ms(10)} {MONO}'),T("",14,"cMuted",id="txt_cond",extra=ms(10))],extra=f'android:gravity="center_vertical" {mt(12)} android:paddingStart="8dp"'),
           F([npv(h="match_parent")],h="0dp",extra=f'{W1()} {CARD} {mt(12)}')],"vertical",w="300dp",h="match_parent")
save("campfire",root("L",[L([cfleft,F([car("campfire",GC)],w="0dp",h="match_parent",extra=f'{W1()} android:layout_marginStart="12dp" android:layout_marginEnd="12dp"'),cfright],h="0dp",extra=W1()),
     L([sq(k,ic_sz=36,size=15,extra=f'{W1()} '+("" if n==0 else ms(10))) for n,k in enumerate(["radio","bt","aa","eq","yt","music","apps","theme","set"])],h="110dp",extra=mt(12))]))


# ---------- 2.12: premium themes (some without the car) ----------
# VELOCITY: the big-gauge dashboard of the paid car launchers. No car: a speedometer in the middle, the apps either side.
vtop=F([L([clock(42,18,BOLD),date(16,f'{ms(16)} android:layout_gravity="center_vertical"')],w="wrap_content",extra='android:layout_gravity="start|center_vertical" android:gravity="bottom"'),
        L([compass(56),hrow(24,15,ms(12))],w="wrap_content",extra=f'{GC} android:gravity="center_vertical"'),
        L([wmini('android:layout_marginEnd="8dp"'),mini("music"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="end|center_vertical" android:gravity="center_vertical"')],h="64dp")
vmid=L([approws(["radio","bt","aa"],"@drawable/tile_bg",size=20,w="300dp",gap=12),
        F([gauge(420,"sport",110,LIGHT)],w="0dp",h="match_parent",extra=W1()),
        approws(["eq","yt","apps"],"@drawable/tile_bg",size=20,w="300dp",gap=12)],h="0dp",extra=f'{W1()} {mt(8)}')
save("velocity",root("L",[vtop,vmid,L([npcard(art=True)],h="100dp",extra=mt(12))]))

# CHRONO: a luxury watch dial in the middle. No car: date and weather on the left, speed, heading and music on the right.
cl=L([label("Today"),date(22,f'{SERIF} {mt(8)}'),clock(54,20,SERIF,mt(6)),V("90dp","1dp","?attr/cAccent",mt(22)),
      L(weather_row(40,34),extra=f'android:gravity="center_vertical" {mt(22)}'),hilo(14,mt(10)),
      L([compass(84),heading(28)],w="wrap_content",extra=f'android:gravity="center_vertical" {mt(22)}')],"vertical",w="320dp",h="match_parent",extra='android:gravity="center_vertical" android:paddingStart="18dp"')
cr=L([label("Speed"),L([bigspeed(66,SERIF),T("km/h",17,"cMuted",extra=f'{ms(8)} {MED}')],w="wrap_content",extra=f'android:gravity="bottom" {mt(4)}'),
      V("90dp","1dp","?attr/cAccent",mt(18)),F([npv(h="wrap_content")],extra=f'{CARD} {mt(18)} android:paddingTop="10dp" android:paddingBottom="8dp"')],
     "vertical",w="330dp",h="match_parent",extra='android:gravity="center_vertical"')
cmid2=L([cl,F([dial(470,GC)],w="0dp",h="match_parent",extra=W1()),cr],h="0dp",extra=W1())
save("chrono",root("L",[cmid2,V("match_parent","1dp","?attr/cAccent",f'{mt(8)} android:alpha="0.5"'),
     L([nav(k,24,16) for k in ["radio","bt","aa","eq","yt","music","apps","theme","set"]],h="64dp")]))

# APEX: an Italian supercar cockpit. Hexagons, a segmented speed bar, the car, sharp tiles with an accent edge.
atop2=L([clock(40,18,f'{BOLD} android:letterSpacing="0.06"'),date(15,f'{ms(18)} android:letterSpacing="0.2" android:textAllCaps="true"'),SP(),wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="64dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"')
aleft=L([gauge(250,"hex",72,f'{BOLD} android:letterSpacing="0.02"'),L([compass(76),heading(26)],w="wrap_content",extra=f'android:gravity="center_vertical" {mt(8)}')],"vertical",w="260dp",h="match_parent",extra='android:gravity="center"')
amid=L([aleft,F([car("apex",GC)],w="0dp",h="match_parent",extra=W1()),approws(["radio","bt","aa","eq","yt","apps"],"@drawable/angle_bg",size=18,icon_=28,gap=8,w="250dp")],h="0dp",extra=W1())
save("apex",root("L",[atop2,amid,L([npcard(art=True)],h="100dp",extra=mt(12))]))

# OUTRUN: synthwave. The car drives on a neon grid under a striped sun; neon pills for the apps.
oleft=approws(["radio","bt","aa","eq","yt","apps"],"@drawable/neon_bg",size=17,icon_=26,gap=8,w="200dp",extra='android:layout_gravity="start" android:layout_marginBottom="106dp"')
oright=L([L([bigspeed(70,ITAL,GLOWTXT),T("km/h",17,"cMuted",extra=f'{ms(8)} {MED}')],w="wrap_content",extra='android:gravity="bottom"'),
          compass(88,mt(10)),hrow(24,15,mt(6)),wmini(mt(12)),L([mini("music"),mini("theme"),mini("set")],w="wrap_content",extra=mt(6))],
         "vertical",w="220dp",extra='android:layout_gravity="end|top" android:gravity="center_horizontal"')
otop=L([clock(58,22,f'{ITAL} {GLOWTXT}'),date(16,f'android:letterSpacing="0.3" android:textAllCaps="true" {mt(2)}')],"vertical",w="wrap_content",extra='android:layout_gravity="top|center_horizontal" android:gravity="center_horizontal"')
save("outrun",root("F",[otop,car("outrun",'android:layout_gravity="bottom|center_horizontal" android:layout_marginBottom="104dp"'),oleft,oright,
     np(w="match_parent",h="92dp",wt=False,bg="@drawable/neon_bg",extra='android:layout_gravity="bottom" android:paddingStart="22dp" android:paddingEnd="8dp"')]))

# DOT: monochrome widgets with a dot-matrix clock and speed and one red dot. No car.
dcard2=lambda ch,extra="": L(ch,"vertical",w="0dp",h="match_parent",extra=f'{CARD} android:paddingStart="26dp" android:paddingEnd="20dp" android:gravity="center_vertical" {extra}')
redot=V("14dp","14dp","@drawable/dot_accent",'android:layout_gravity="center_vertical"')
drow1=L([dcard2([L([redot,label("Now",ms(10))],w="wrap_content",extra='android:gravity="center_vertical"'),
                 L([dots("txt_time","9:41",112),T("PM",22,"cMuted",id="txt_ampm",extra=f'{ms(12)} {MED}')],w="wrap_content",extra=f'android:gravity="bottom" {mt(16)}'),
                 date(19,f'{mt(14)} android:letterSpacing="0.08"')],'android:layout_weight="1.6"'),
         dcard2([label("Speed"),dots("txt_speed","0",96,extra=mt(16)),T("km/h",17,"cMuted",extra=f'{MED} {mt(10)}')],f'{W1()} {ms(12)}'),
         L([compass(130),hrow(26,15,mt(10))],"vertical",w="0dp",h="match_parent",extra=f'android:layout_weight="0.9" {CARD} android:gravity="center" {ms(12)}')],h="0dp",extra='android:layout_weight="1.45"')
drow2=L([np(w="0dp",h="match_parent",weight="1.6",bg="@drawable/card_focus_bg",extra='android:paddingStart="18dp" android:paddingEnd="8dp"'),
         L([L(weather_row(44,40),extra='android:gravity="center_vertical"'),hilo(15,mt(12))],"vertical",w="0dp",h="match_parent",extra=f'android:layout_weight="1.9" {CARD} android:paddingStart="26dp" android:gravity="center_vertical" {ms(12)}')],h="0dp",extra=f'{W1()} {mt(12)}')
save("dot",root("L",[drow1,drow2,L([sq(k,ic_sz=30,size=14,extra=f'{W1()} '+("" if n==0 else ms(10))) for n,k in enumerate(["radio","bt","aa","eq","yt","music","apps","theme","set"])],h="92dp",extra=mt(12))]))

# COCKPIT: a German virtual cockpit. A round speedometer and a big compass either side of the car.
ctop2=F([wmini('android:layout_gravity="start|center_vertical" android:layout_marginStart="8dp"'),
         L([clock(38,18,BOLD),date(14,mt(2))],"vertical",w="wrap_content",extra=f'{GC} android:gravity="center_horizontal"'),
         L([mini("music"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="end|center_vertical"')],h="64dp")
cmid3=L([F([gauge(330,"classic",80,LIGHT,GC)],w="336dp",h="match_parent"),F([car("cockpit",GC)],w="0dp",h="match_parent",extra=W1()),
         L([compass(260),hrow(28,16,mt(10))],"vertical",w="336dp",h="match_parent",extra='android:gravity="center"')],h="0dp",extra=W1())
cdock=L([cellx(k) for k in ["radio","bt","aa","eq","yt","apps"]],w="0dp",h="match_parent",extra=f'android:layout_weight="1.6" {CARD} android:paddingStart="6dp" android:paddingEnd="6dp"')
save("cockpit",root("L",[ctop2,cmid3,L([cdock,npcard(ms(12),art=True,weight="1.4")],h="100dp",extra=mt(12))]))

# PILOT: a fighter-jet head-up display. No car: the heading in the middle, the speed in a bracket box, square outlines.
ptop=L([clock(34,16,MONO),date(14,f'{ms(16)} {MONO} android:textAllCaps="true"'),SP(),wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical" android:paddingStart="12dp"')
pleft=L([label("Ground speed"),F([L([bigspeed(84,f'{MONO} {BOLD}'),T("KM/H",16,"cMuted",extra=f'{MONO} {mt(2)}')],"vertical",w="wrap_content",extra=f'{GC} android:gravity="center_horizontal"')],
         w="230dp",h="170dp",extra=f'android:background="@drawable/hud_bg" {mt(10)}')],"vertical",w="300dp",h="match_parent",extra='android:gravity="center"')
pmid=L([L([T("--",30,id="txt_heading_card",extra=f'{MONO} {BOLD}'),T("",18,"cMuted",id="txt_heading_deg",extra=f'{ms(12)} {MONO}')],w="wrap_content",extra='android:gravity="center_vertical"'),
        compass(320,mt(8))],"vertical",w="0dp",h="match_parent",extra=f'{W1()} android:gravity="center"')
pmain=L([pleft,pmid,approws(["radio","bt","aa","eq","yt","apps"],"@drawable/hud_bg",size=17,icon_=26,gap=8,w="270dp")],h="0dp",extra=W1())
save("pilot",root("L",[ptop,pmain,np(w="match_parent",h="96dp",wt=False,bg="@drawable/hud_bg",extra=f'android:paddingStart="16dp" android:paddingEnd="6dp" {mt(12)}')]))

# ---------- 2.14: six themes after design famous well beyond cars ----------
# AURORA: the northern lights behind the car; instruments in a frosted card on the left, the apps as lit outlines on the right
aurtop=L([clock(52,20),date(16,f'{ms(16)} android:layout_gravity="bottom" android:layout_marginBottom="10dp"'),SP(),
          wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="70dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"')
aurleft=L([label("Speed"),L(speed(64),w="wrap_content",extra=f'android:gravity="bottom" {mt(6)}'),V("80dp","2dp","?attr/cAccent",mt(18)),
           compass(96,mt(20)),hrow(26,16,mt(10))],"vertical",w="260dp",h="match_parent",extra=f'{CARD} android:gravity="center"')
aurmid=L([aurleft,F([car("aurora",GC)],w="0dp",h="match_parent",extra=W1()),
          approws(["radio","bt","aa","eq","yt","apps"],"@drawable/outline_bg",size=18,icon_=28,gap=8,w="250dp")],h="0dp",extra=W1())
save("aurora",root("L",[aurtop,aurmid,L([npcard(art=True)],h="100dp",extra=mt(12))]))

# KUMIKO: Japanese craft. A tall paper panel with a serif clock and a vermilion rule on the left; the car, the player
# and a row of tiles on the right; a kumiko lattice behind everything
kpanel=L([clock(64,22,SERIF),date(18,f'{mt(4)} {SERIF}'),V("72dp","3dp","?attr/cAccent",mt(20)),
          L(weather_row(40,34),extra=f'android:gravity="center_vertical" {mt(20)}'),hilo(14,mt(10)),
          V("match_parent","1dp","?attr/cHair",mt(20)),label("Speed",mt(18)),
          L([bigspeed(60,SERIF),T("km/h",17,"cMuted",extra=f'{ms(8)} {MED}')],w="wrap_content",extra=f'android:gravity="bottom" {mt(4)}'),
          L([compass(76),heading(26)],extra=f'android:gravity="center_vertical" {mt(14)}')],
         "vertical",w="330dp",h="match_parent",extra=f'{CARD} android:paddingStart="26dp" android:paddingEnd="18dp" android:gravity="center_vertical"')
kright=L([L([T("VITZ HYBRID",14,"cMuted",id="txt_car_title",extra=f'{SERIF} {BOLD} android:letterSpacing="0.5" android:layout_marginStart="12dp" android:singleLine="true" android:ellipsize="end"'),SP(),mini("music"),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical"'),
          F([car("kumiko",GC)],h="0dp",extra=W1()),
          np(w="match_parent",h="92dp",wt=False,bg="@drawable/card_focus_bg",extra=f'android:paddingStart="16dp" android:paddingEnd="8dp" {mt(10)}'),
          L([sq(k,ic_sz=30,size=15,bg="@drawable/ink_tile_bg",extra=f'{W1()} '+("" if n==0 else ms(10))) for n,k in enumerate(["radio","bt","aa","eq","yt","apps"])],h="88dp",extra=mt(10))],
         "vertical",w="0dp",h="match_parent",extra=f'{W1()} {ms(12)}')
# the speed comes first in this layout, so without this a remote's first focus would land on it (it has no ring)
save("kumiko",root("L",[kpanel,kright],"horizontal").replace('android:id="@+id/item_music" ','android:id="@+id/item_music" android:focusedByDefault="true" ',1))

# AERO: glossy 2000s. The car on a green hill under a blue sky with bubbles; a glossy speed dial and compass either side,
# a glossy player and glossy app tiles along the bottom
aetop=L([clock(50,20,MED),date(16,f'{ms(16)} android:layout_gravity="bottom" android:layout_marginBottom="10dp"'),SP(),
         wmini('android:layout_marginEnd="10dp"'),mini("music"),mini("theme"),mini("set")],h="70dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"')
aemid=L([F([gauge(240,"sport",66,MED,GC)],w="260dp",h="match_parent"),F([car("aero",GC)],w="0dp",h="match_parent",extra=W1()),
         L([compass(150),hrow(28,16,mt(12))],"vertical",w="240dp",h="match_parent",extra='android:gravity="center"')],h="0dp",extra=W1())
aecells=L([cellx(k,14,"@drawable/gloss_bg",'android:layout_marginStart="5dp" android:layout_marginEnd="5dp"') for k in ["radio","bt","aa","eq","yt","apps"]],w="0dp",h="match_parent",extra='android:layout_weight="1.5"')
save("aero",root("L",[aetop,aemid,L([npcard(art=True,weight="1.3"),L([aecells],w="0dp",h="match_parent",extra=f'android:layout_weight="1.5" {ms(12)}')],h="104dp",extra=mt(12))]))

# GAZETTE: a newspaper front page. A masthead with an ear either side, the dateline between rules, three columns
# divided by rules (the driving news, the car as the front-page photo, the music), the apps along the foot
INKRULE=lambda hgt,extra="": V("match_parent",f"{hgt}dp","?attr/cFg",extra)
gzmast=F([wmini('android:layout_gravity="start|center_vertical" android:layout_marginStart="6dp"'),
          T("VITZ HYBRID",40,id="txt_car_title",extra=f'{GC} {SERIF} {BOLD} android:letterSpacing="0.06" android:singleLine="true" android:ellipsize="end"'),
          L([mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="end|center_vertical"')],h="74dp")
gzline=L([date(15,f'{SERIF} android:textAllCaps="true" android:letterSpacing="0.12"'),SP(),label("Late edition",'android:layout_marginEnd="12dp"'),clock(24,13,SERIF)],
         h="40dp",extra='android:gravity="center_vertical" android:paddingStart="8dp" android:paddingEnd="8dp"')
gzcol=lambda ch,w,extra="": L(ch,"vertical",w=w,h="match_parent",extra=f'android:gravity="center_vertical" {extra}')
gzleft=gzcol([label("On the road"),L([bigspeed(76,f'{SERIF} {BOLD}'),T("km/h",17,"cMuted",extra=f'{ms(8)} {SERIF}')],w="wrap_content",extra=f'android:gravity="bottom" {mt(6)}'),
              V("match_parent","1dp","?attr/cHair",mt(16)),label("Heading",mt(16)),L([compass(80),heading(28)],extra=f'android:gravity="center_vertical" {mt(10)}')],"290dp",'android:paddingStart="8dp"')
gzmid=F([car("gazette",GC)],w="0dp",h="match_parent",extra=W1())
gzright=gzcol([label("Now playing",'android:layout_gravity="center_horizontal"'),npv(mt(8))],"330dp")
gzbody=L([gzleft,V("1dp","match_parent","?attr/cHair",'android:layout_marginStart="12dp" android:layout_marginEnd="12dp"'),gzmid,
          V("1dp","match_parent","?attr/cHair",'android:layout_marginStart="12dp" android:layout_marginEnd="12dp"'),gzright],h="0dp",extra=f'{W1()} {mt(8)}')
save("gazette",root("L",[gzmast,INKRULE(3),gzline,INKRULE(1),gzbody,INKRULE(3,mt(8)),
     L([nav(k,24,16) for k in ["radio","bt","aa","eq","yt","music","apps"]],h="62dp",extra=mt(4))]))

# STARLIGHT: a starlit headliner over the car. A thin clock in the middle at the top, speed and heading either side of
# the car, a slim player and a row of apps under a glow line
sltop=F([wmini('android:layout_gravity="start|center_vertical" android:layout_marginStart="8dp"'),
         L([clock(64,22,LIGHT),date(14,f'{mt(4)} android:letterSpacing="0.3" android:textAllCaps="true"')],"vertical",w="wrap_content",extra=f'{GC} android:gravity="center_horizontal"'),
         L([mini("music"),mini("theme"),mini("set")],w="wrap_content",extra='android:layout_gravity="end|center_vertical"')],h="110dp")
slmid=L([L([label("Speed"),L(speed(76),w="wrap_content",extra=f'android:gravity="bottom" {mt(6)}')],"vertical",w="220dp",h="match_parent",extra='android:gravity="center"'),
         F([car("starlight",GC)],w="0dp",h="match_parent",extra=W1()),
         L([compass(124),hrow(26,16,mt(10))],"vertical",w="220dp",h="match_parent",extra='android:gravity="center"')],h="0dp",extra=W1())
save("starlight",root("L",[sltop,slmid,
     np(w="match_parent",h="90dp",wt=False,bg="@drawable/card_focus_bg",extra='android:layout_marginStart="230dp" android:layout_marginEnd="230dp" android:paddingStart="14dp" android:paddingEnd="6dp"'),
     V("match_parent","2dp","@drawable/glow_line",f'{mt(8)} android:alpha="0.8"'),
     L([nav(k,24,16) for k in ["radio","bt","aa","eq","yt","apps"]],h="64dp")]))

# BAUHAUS: Braun and Dieter Rams. No car: a big plain clock with a yellow seconds hand on the left; the date, the
# instruments, the player and a row of round buttons on the right; a speaker grille behind
def rbtn(k,box=78,ic_sz=32,size=15):
    i,ic,lb=A[k]
    return L([F([I(ic,ic_sz,extra=GC)],w=f"{box}dp",h=f"{box}dp",extra='android:background="@drawable/round_bg" android:duplicateParentState="true"'),T(lb,size,extra=f'{mt(8)} {MED} android:maxLines="1"')],
             "vertical",w="0dp",h="match_parent",id=i,extra=f'{W1()} android:gravity="center" android:background="{BL}" {CLICK}')
bhleft=L([dial(420),L([T("9:41",26,id="txt_time",extra=MED),T("PM",15,"cMuted",id="txt_ampm",extra=f'{ms(6)} {MED}')],w="wrap_content",extra=f'android:gravity="bottom" {mt(14)}')],
         "vertical",w="450dp",h="match_parent",extra='android:gravity="center"')
bhinst=L([L([label("Speed"),L(speed(110,22),w="wrap_content",extra=f'android:gravity="bottom" {mt(6)}')],"vertical",w="wrap_content"),SP(),compass(176),heading(36)],
         h="0dp",extra=f'{W1()} {CARD} android:gravity="center_vertical" android:paddingStart="28dp" android:paddingEnd="26dp" {mt(10)}')
bhright=L([L([date(20,MED),SP(),wmini('android:layout_marginEnd="6dp"'),mini("theme"),mini("set")],h="60dp",extra='android:gravity="center_vertical" android:paddingStart="8dp"'),
           bhinst,L([npcard(art=True)],h="100dp",extra=mt(12)),
           L([rbtn(k) for k in ["radio","bt","aa","eq","yt","music","apps"]],h="124dp",extra=mt(12))],
          "vertical",w="0dp",h="match_parent",extra=f'{W1()} {ms(12)}')
save("bauhaus",root("L",[bhleft,bhright],"horizontal"))

# ATLAS (2.31, the owner's picture of a custom head-unit screen: "Make sure this layout is included"): a rail of apps on the
# left with the clock at its top; the car in the middle under its name, the speed under it and a strip of drive time,
# date and weather; on the right a big live map (the Android Auto tile: MapTile draws the street map in it, a tap opens
# Android Auto) with the heading and Home / Work, and the player under it. No volume (the owner in 2.29).
def railbtn(k): return sq(k,28,13,w="match_parent",h="0dp",extra=W1(),bg=BL)
TINT='android:tint="?attr/cFg"'
def stat(icon_,val,lab,vid=None,lid=None,iid=None):
    return L([F([I(icon_,26,id=iid,extra=f'{GC} {TINT if not iid else ""}')],w="48dp",h="48dp",extra='android:background="@drawable/tile_bg"'),
              L([T(val,22,id=vid,extra=f'{MED} android:maxLines="1"'),T(lab,13,"cMuted",id=lid,extra=f'{mt(4)} android:maxLines="1" android:ellipsize="end"')],"vertical",w="0dp",extra=f'{W1()} {ms(12)}')],
             w="0dp",h="match_parent",extra=f'{W1()} android:gravity="center_vertical" android:paddingStart="16dp" android:paddingEnd="8dp"')
# the remote: inside the map a direction search always finds the map itself first, so the way in and out is set here
def place(id_,ic,lab,other,side):
    return L([I(ic,24,extra=TINT),T(lab,16,extra=f'{ms(8)} {MED}')],w="wrap_content",h="56dp",id=id_,
             extra=f'android:gravity="center_vertical" android:paddingStart="18dp" android:paddingEnd="20dp" android:background="@drawable/pill_card_bg" {CLICK} {ms(10)} '
                   f'android:nextFocusUp="@+id/tile_auto" android:nextFocusDown="@+id/np_play" android:nextFocus{side}="@+id/{other}"')
# dyn: the same arrangement as a dynamic layout (2.32, the owner: "this layout should also be added in the dynamic themes"):
# glass panels over the moving world; the car stands outside the arrangement (so the near rain or snow can fall in front of
# it) at the place its slot has here, and the words straight on the scene (the car's name, the speed) carry a halo and the
# tag "onscene" (MainActivity.clockOnScene recolours them when the scene is darker or lighter than the panels).
ATLAS_CAR=(193,96,622,350)      # the car in the dynamic Atlas: centred in the middle column (x 154 to 854), y 96
def atlas(dyn):
    card='android:background="@drawable/glass_bg"' if dyn else CARD
    sh=('android:shadowColor="?attr/cScreenTop" android:shadowRadius="14" android:shadowDx="0" android:shadowDy="0"' if dyn else "")
    tg=(lambda t: f'android:tag="{t}"') if dyn else (lambda t: "")
    rail=L([L([clock(30,13)],h="64dp",extra='android:gravity="center"'),V("match_parent","1dp","?attr/cHair",'android:layout_marginStart="14dp" android:layout_marginEnd="14dp" android:layout_marginBottom="6dp"')]
           +[sq(k,28,13,w="match_parent",h="0dp",extra=W1()+(' android:focusedByDefault="true"' if dyn and k=="radio" else ""),bg=BL)
             for k in ["radio","bt","music","yt","eq","apps","theme","set"]],
           "vertical",w="128dp",h="match_parent",extra=f'{card} android:padding="8dp"')
    # the car's make and model: Car LCD settings › Your car (2.33), set by MainActivity.showCarName
    name=L([label("Toyota",f'android:id="@+id/txt_car_make" {sh} {tg("onscene_muted")}'),T("Vitz Hybrid",26,id="txt_car_model",extra=f'{MED} {mt(4)} {sh} {tg("onscene")} android:singleLine="true" android:ellipsize="end"')],"vertical",h="64dp",extra='android:paddingStart="8dp" android:paddingTop="6dp"')
    slot=F([],h="0dp",extra=W1()) if dyn else F([V("520dp","300dp","@drawable/halo",GC),car("atlas",GC)],h="0dp",extra=W1())
    # on the moving road the speed is in a small glass pill (as in Glass), so it reads over any part of the scene
    spd=(L([T("0",44,id="txt_speed",extra=LIGHT),T("km/h",16,"cMuted",extra=f'{ms(8)} {MED}')],w="wrap_content",h="72dp",
           extra='android:layout_gravity="center_horizontal" android:gravity="center_vertical" android:layout_marginBottom="12dp" android:paddingStart="26dp" android:paddingEnd="26dp" android:background="@drawable/glass_pill_bg"')
         if dyn else
         L(speed(64,18),w="wrap_content",extra='android:layout_gravity="center_horizontal" android:gravity="bottom" android:layout_marginBottom="10dp"'))
    strip=L([stat("ic_timer","0 min","Drive time",vid="txt_drive_time"),div(48,0),
             stat("ic_calendar","Wed 30 Dec","Date",vid="txt_date"),div(48,0),
             stat("ic_sun","--°","",vid="txt_temp",lid="txt_cond",iid="img_weather")],h="96dp",extra=card)
    # the middle column: in the moving form MainActivity centres the car over it and fits the photo to it (2.33)
    centre=L([name,slot,spd,strip],"vertical",w="0dp",h="match_parent",id="atlas_mid",extra=f'{W1()} android:layout_marginStart="12dp" android:layout_marginEnd="12dp"')
    amap=F([L([compass(60,'android:nextFocusDown="@+id/tile_auto"'),hrow(20,14,ms(2))],w="wrap_content",h="60dp",extra='android:layout_gravity="top|start" android:layout_margin="12dp" android:paddingEnd="20dp" android:gravity="center_vertical" android:background="@drawable/pill_card_bg"'),
            L([I("ic_aa",34),T("Android Auto",18,extra=f'{ms(12)} {MED}')],w="wrap_content",extra='android:layout_gravity="bottom|start" android:layout_marginStart="18dp" android:layout_marginBottom="84dp" android:gravity="center_vertical"'),
            L([place("btn_place_home","ic_home","Home","btn_place_work","Right"),place("btn_place_work","ic_work","Work","btn_place_home","Left")],w="wrap_content",extra='android:layout_gravity="bottom|start" android:layout_margin="12dp" android:layout_marginStart="2dp"')],
           h="0dp",id="tile_auto",extra=f'{W1()} android:background="@drawable/tile_bg" {CLICK} android:contentDescription="Android Auto" android:nextFocusUp="@+id/btn_compass" android:nextFocusDown="@+id/btn_place_home"')
    npl=L([L([F([I("ic_music",30,id="np_art",extra=GC)],w="64dp",h="64dp",extra='android:background="@drawable/tile_bg"'),
              L([nptv("np_title","Nothing playing",20,"cFg",MED+MARQ),nptv("np_sub","Tap play to start",15,"cMuted",mt(4))],"vertical",w="0dp",extra=f'{W1()} {ms(14)}')],extra='android:gravity="center_vertical"'),
           L([npbtn("np_prev","ic_prev"),npplay(),npbtn("np_next","ic_next")],w="wrap_content",extra=f'android:layout_gravity="center_horizontal" android:gravity="center_vertical" {mt(8)}')],
          "vertical",h="196dp",id="np_root",extra=f'{mt(12)} android:padding="16dp" android:background="@drawable/{"glass_bg" if dyn else "card_focus_bg"}" android:clickable="true" android:focusable="false"')
    right=L([amap,npl],"vertical",w="400dp",h="match_parent")
    return [rail,centre,right]
atrail,atcentre,atright=atlas(False)
save("atlas",root("L",[atrail,atcentre,atright],"horizontal"))

p=f"{R}/layout/activity_main.xml"; c=open(p).read()

# DRIVE (2.15, redone in 2.16): one arrangement for the nine animated Drive themes. SceneView fills the screen with a
# road through a world that moves with the car; the car stands on the road (640 x 360 dp, Nordic's pictures, see
# ThemeStore.carKey) and a second, see-through SceneView over it carries the rain, snow or petals that fall in front of
# the car. Laid out like a premium car's own screen: the clock straight on the scene (SceneView fades the top and the
# bottom of the picture so text stays readable), one glass capsule of controls, one glass instrument panel and one glass
# dock that holds the player and the apps.
SH='android:shadowColor="?attr/cScreenTop" android:shadowRadius="14" android:shadowDx="0" android:shadowDy="0"'
GLASS='android:background="@drawable/glass_bg"'
dtop=L([clock(66,20,f'{LIGHT} {SH}'),date(14,f'{SH} {MED} {mt(4)} android:letterSpacing="0.14" android:textAllCaps="true"')],"vertical",w="wrap_content",
       extra='android:layout_gravity="top|start" android:paddingStart="10dp" android:paddingTop="2dp"')
dchip=L([wmini('android:layout_marginEnd="10dp"'),V("1dp","30dp","?attr/cHair",'android:layout_marginEnd="6dp"'),mini("music"),mini("theme"),mini("set")],w="wrap_content",h="64dp",
        extra='android:background="@drawable/glass_pill_bg" android:gravity="center_vertical" android:paddingStart="20dp" android:paddingEnd="8dp" android:layout_gravity="top|end"')
# the speed, compass and heading in one small glass pill under the controls (2.19: the owner did not want a big card)
dinst=L([L(speed(34,14),w="wrap_content",extra='android:gravity="bottom"'),
         V("1dp","30dp","?attr/cHair",'android:layout_marginStart="14dp" android:layout_marginEnd="4dp"'),compass(60),hrow(18,13,ms(2))],w="wrap_content",h="64dp",
        extra='android:background="@drawable/glass_pill_bg" android:layout_gravity="top|end" android:layout_marginTop="76dp" android:gravity="center_vertical" android:paddingStart="22dp" android:paddingEnd="18dp"')
dnp=np(w="0dp",h="match_parent",art=True,weight="1.22",side=64,play=76,bg=BL,extra='android:paddingStart="8dp" android:paddingEnd="2dp"')
dapps=L([cellx(k,13) for k in ["radio","bt","aa","eq","yt","apps"]],w="0dp",h="match_parent",extra='android:layout_weight="1.78"')
dbottom=L([dnp,V("1dp","56dp","?attr/cHair",'android:layout_gravity="center_vertical" android:layout_marginStart="8dp" android:layout_marginEnd="8dp"'),dapps],h="96dp",
          extra=f'{GLASS} android:layout_gravity="bottom" android:padding="6dp" android:gravity="center_vertical"')
# 2.36, the owner: "bigger android auto" in Glass (Car LCD settings › Look, f_aa_big, off): this panel fills the space
# under the speed pill, right of the car (at 1280 dp: 340 dp wide, clear of the car's right edge at 904 dp). Hidden
# here; MainActivity.bigAuto shows it, takes the dock's Android Auto tile away and gives it the tile's id (and map).
dbig=F([L([I("ic_aa",34),T("Android Auto",18,extra=f'{ms(12)} {MED}')],w="wrap_content",extra='android:layout_gravity="bottom|start" android:layout_margin="18dp" android:gravity="center_vertical"')],
       w="340dp",h="match_parent",id="tile_auto_big",extra=f'android:layout_gravity="top|end" android:layout_marginTop="152dp" android:layout_marginBottom="108dp" android:visibility="gone" android:background="@drawable/tile_bg" {CLICK} android:contentDescription="Android Auto"')
scene='<com.harislcd.launcher.SceneView android:id="@+id/scene_view" android:layout_width="match_parent" android:layout_height="match_parent" />\n'
front='<com.harislcd.launcher.SceneView android:layout_width="match_parent" android:layout_height="match_parent" android:tag="front" android:clickable="false" android:focusable="false" android:importantForAccessibility="no" />\n'
# the car stands a little way back on the road (2.17), in the middle of the screen (2.19): 528 x 297 dp at (376, 226),
# as SceneView.CAR_L/T/W/H expects
dcar=f'<com.harislcd.launcher.CarView android:id="@+id/car_view" android:layout_width="528dp" android:layout_height="297dp" android:contentDescription="Toyota Vitz" android:focusable="true" android:layout_gravity="top|start" android:layout_marginStart="376dp" android:layout_marginTop="226dp"/>\n'
open(f"{R}/layout/activity_main_drive.xml","w").write('<?xml version="1.0" encoding="utf-8"?>\n'+F([scene,dcar,front,
     F([dtop,dchip,dinst,dbig,dbottom],h="match_parent",extra='android:padding="18dp"')],h="match_parent",extra=f'{NS} android:background="@drawable/screen_bg"'))
x,y,cw,ch=ATLAS_CAR
acar=f'<com.harislcd.launcher.CarView android:id="@+id/car_view" android:layout_width="{cw}dp" android:layout_height="{ch}dp" android:contentDescription="Toyota Vitz" android:focusable="true" android:layout_gravity="top|start" android:layout_marginStart="{x}dp" android:layout_marginTop="{y}dp"/>\n'
open(f"{R}/layout/activity_main_drive_atlas.xml","w").write('<?xml version="1.0" encoding="utf-8"?>\n'+F([scene,acar,front,
     L(atlas(True),"horizontal",h="match_parent",extra='android:padding="14dp"')],h="match_parent",extra=f'{NS} android:background="@drawable/screen_bg"'))

w,h=SZ["classic"]
a=c.index("            <!-- STAGE"); b=c.index("            <!-- RIGHT COLUMN -->")
strip=np(w="match_parent",h="96dp",wt=False,bg="@drawable/card_focus_bg",extra='android:layout_gravity="bottom" android:paddingStart="14dp" android:paddingEnd="8dp"')
c=c[:a]+f'''            <!-- STAGE: the car (tap its lights, wheels, mirror, fog lamps) with Now Playing underneath -->
            <FrameLayout
                android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1"
                android:layout_marginStart="12dp" android:layout_marginEnd="12dp">
                <View
                    android:layout_width="460dp" android:layout_height="330dp"
                    android:layout_gravity="center" android:layout_marginBottom="64dp"
                    android:background="@drawable/halo" />
                <com.harislcd.launcher.CarView android:id="@+id/car_view"
                    android:layout_width="{w}dp" android:layout_height="{h}dp"
                    android:layout_gravity="center" android:layout_marginBottom="64dp"
                    android:focusable="true" android:contentDescription="Toyota Vitz" />
                {strip}            </FrameLayout>

'''+c[b:]
open(p,"w").write(c)
print("layouts written")
