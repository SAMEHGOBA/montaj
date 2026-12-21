package com.samgoba.montaj;

import android.graphics.Color;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Filter presets, transitions, overlay positions, fonts and colours. */
public final class Filters {
    private Filters() {}

    // ---------------- looks ----------------
    public static final String[] LOOK_AR = {
            "بدون فلتر", "حيوي", "سينمائي", "أبيض وأسود", "أبيض وأسود ناعم", "سيبيا", "دافئ", "بارد",
            "ذهبي", "فينيت", "فينيت قوي", "فينيت ناعم", "حدة", "حدة خفيفة", "حاد جدا", "ناعم", "ناعم جدا",
            "حلم", "قديم", "كروس بروسيس", "نيجاتيف", "ساطع", "غامق", "تباين عالي", "تباين منخفض",
            "مشبع", "باهت", "ليلي", "نهاري", "تركواز وبرتقالي", "أخضر", "بنفسجي", "وردي", "أحمر",
            "أزرق", "ضباب", "حبيبات فيلم", "حبيبات خفيفة", "بسترة", "ألوان بارزة", "سينمائي أزرق",
            "صحراء", "ثلج", "غروب", "شروق", "توهج", "رفع الظل", "ألوان حادة", "باهت دافئ", "بارد باهت",
            "أنمي", "مائي", "نحاسي", "فضي", "زيتي", "سينمائي دافئ", "إتش دي آر", "دخان", "ماتريكس",
            "منتصف الليل", "نار", "جليد", "ريترو", "بولارويد", "فيلم قديم", "ساطع وقوي", "هادئ",
            "كلاسيك", "ضبابي", "تشويش حركة", "صدى", "حرق", "تعريض ناقص", "أحمر فقط", "أخضر فقط",
            "أزرق فقط", "حرارة", "صقيع", "لوك لوغاريتمي", "سينمائي داكن", "متوازن", "حيوي جدا",
            "دافئ باهت", "أزرق باهت", "أبيض ناصع"
    };
    public static final String[] LOOK_EN = {
            "No filter", "Vivid", "Cinematic", "Black & white", "Soft B&W", "Sepia", "Warm", "Cool",
            "Golden", "Vignette", "Strong vignette", "Soft vignette", "Sharpen", "Light sharpen", "Ultra sharp",
            "Soft", "Very soft", "Dreamy", "Vintage", "Cross process", "Negative", "Bright", "Dark",
            "High contrast", "Low contrast", "Saturated", "Faded", "Night", "Daylight", "Teal & orange",
            "Green", "Purple", "Pink", "Red boost", "Blue boost", "Haze", "Film grain", "Light grain",
            "Posterize", "Colour pop", "Blue cinema", "Desert", "Snow", "Sunset", "Sunrise", "Glow",
            "Shadow lift", "Crunch", "Faded warm", "Faded cool", "Anime", "Aqua", "Copper", "Silver",
            "Olive", "Warm cinema", "HDR look", "Smoke", "Matrix", "Midnight", "Fire", "Ice", "Retro",
            "Polaroid", "Old film", "Bright & punchy", "Calm", "Classic", "Blurry", "Motion blur", "Echo",
            "Overexposed", "Underexposed", "Red only", "Green only", "Blue only", "Heat", "Frost",
            "Log look", "Dark cinema", "Balanced", "Extra vivid", "Faded warm 2", "Faded blue", "Crisp white"
    };
    public static final String[] LOOK_CHAIN = {
            "",
            "eq=contrast=1.12:saturation=1.35",
            "eq=contrast=1.18:saturation=0.92:brightness=-0.02,colorbalance=bs=0.06:rs=-0.02",
            "hue=s=0,eq=contrast=1.08",
            "hue=s=0,eq=contrast=0.95:brightness=0.05,gblur=sigma=0.6",
            "colorchannelmixer=.393:.769:.189:0:.349:.686:.168:0:.272:.534:.131",
            "colortemperature=temperature=4300",
            "colortemperature=temperature=8800",
            "eq=brightness=0.04:saturation=1.2,colorbalance=rs=0.10:gs=0.05:bs=-0.06",
            "vignette=PI/4.5",
            "vignette=PI/3.2",
            "vignette=PI/6",
            "unsharp=5:5:1.2",
            "unsharp=3:3:0.6",
            "unsharp=7:7:1.6",
            "gblur=sigma=1.2",
            "gblur=sigma=2.6,eq=brightness=0.04",
            "gblur=sigma=2.0,eq=brightness=0.07:contrast=0.95:saturation=1.05",
            "curves=preset=vintage",
            "curves=preset=cross_process",
            "negate",
            "eq=brightness=0.10",
            "eq=brightness=-0.10",
            "eq=contrast=1.35",
            "eq=contrast=0.8:brightness=0.04",
            "eq=saturation=1.6",
            "eq=saturation=0.65:contrast=0.9:brightness=0.06",
            "eq=brightness=-0.06:contrast=1.2:saturation=0.85,colorbalance=bs=0.12",
            "eq=brightness=0.05:saturation=1.1,colorbalance=bs=-0.04",
            "colorbalance=rs=0.10:bs=-0.08:rh=0.05:bh=-0.05,eq=saturation=1.12:contrast=1.05",
            "colorbalance=gs=0.12:gm=0.06",
            "colorbalance=bs=0.12:rs=0.08",
            "colorbalance=rs=0.14:bs=0.05,eq=saturation=1.1",
            "colorbalance=rs=0.18:rm=0.08",
            "colorbalance=bs=0.18:bm=0.08",
            "eq=contrast=0.85:brightness=0.08,gblur=sigma=1.6",
            "noise=alls=14:allf=t",
            "noise=alls=7:allf=t",
            "lutrgb=r='val/32*32':g='val/32*32':b='val/32*32'",
            "eq=saturation=1.5:contrast=1.15",
            "colorbalance=bs=0.15:bm=0.05,eq=contrast=1.12:saturation=0.9",
            "colortemperature=temperature=3800,eq=saturation=1.15",
            "colortemperature=temperature=9500,eq=brightness=0.05",
            "colorbalance=rs=0.16:gs=0.04:bs=-0.10,eq=saturation=1.2",
            "colorbalance=rs=0.10:gs=0.08:bs=-0.06,eq=brightness=0.05:saturation=1.1",
            "gblur=sigma=3,eq=brightness=0.10,unsharp=3:3:0.4",
            "curves=all='0/0.06 1/1'",
            "eq=contrast=1.3:saturation=1.25,unsharp=5:5:0.8",
            "curves=preset=vintage,eq=brightness=0.05:saturation=0.9",
            "eq=saturation=0.8:contrast=0.9,colorbalance=bs=0.08",
            "eq=saturation=1.5:contrast=1.2,hue=h=5",
            "colorbalance=bs=0.14:gs=0.10:rs=-0.05",
            "colorbalance=rs=0.14:gs=0.06:bs=-0.08,eq=saturation=1.1",
            "eq=saturation=0.25:contrast=1.15:brightness=0.03",
            "colorbalance=gs=0.10:rs=-0.04:bs=-0.04,eq=saturation=0.95",
            "eq=contrast=1.15:saturation=1.05,colorbalance=rh=0.08:bh=-0.06",
            "eq=contrast=1.28:saturation=1.18,unsharp=3:3:0.5",
            "gblur=sigma=3.4,eq=contrast=0.9:brightness=0.06",
            "colorbalance=gs=0.18:gm=0.10:bm=-0.06,eq=contrast=1.15",
            "eq=brightness=-0.10:contrast=1.25,colorbalance=bs=0.16:bm=0.06",
            "colorbalance=rs=0.20:gs=-0.02:bs=-0.10,eq=saturation=1.25",
            "colorbalance=bs=0.20:gs=0.06:rs=-0.06,eq=brightness=0.03",
            "curves=preset=vintage,noise=alls=10:allf=t,eq=saturation=1.1",
            "curves=preset=vintage,eq=brightness=0.10:contrast=0.9:saturation=0.85",
            "curves=preset=vintage,noise=alls=16:allf=t,vignette=PI/4",
            "eq=brightness=0.08:contrast=1.2:saturation=1.25",
            "eq=saturation=0.9:contrast=0.95:brightness=0.03,colorbalance=bs=0.05",
            "eq=contrast=1.1:saturation=1.05",
            "gblur=sigma=5",
            "tmix=frames=6:weights='1 1 1 1 1 1'",
            "tmix=frames=4:weights='1 1 1 1'",
            "eq=brightness=0.20:contrast=0.95",
            "eq=brightness=-0.18:contrast=1.1",
            "hue=s=0,colorchannelmixer=rr=1:gg=0:bb=0",
            "hue=s=0,colorchannelmixer=rr=0:gg=1:bb=0",
            "hue=s=0,colorchannelmixer=rr=0:gg=0:bb=1",
            "colortemperature=temperature=3200,eq=saturation=1.3",
            "colortemperature=temperature=11000,eq=saturation=1.1",
            "eq=contrast=0.75:saturation=0.8:brightness=0.08",
            "eq=brightness=-0.05:contrast=1.3:saturation=0.85,vignette=PI/4",
            "eq=contrast=1.05:saturation=1.05:brightness=0.01",
            "eq=saturation=1.8:contrast=1.15",
            "curves=preset=vintage,eq=saturation=0.75:brightness=0.07",
            "eq=saturation=0.7:brightness=0.06,colorbalance=bs=0.10",
            "eq=brightness=0.06:contrast=1.18"
    };

    // ---------------- transitions ----------------
    public static final String[] TRANS_AR = {
            "قطع مباشر", "تلاشي", "تلاشي أسود", "تلاشي أبيض", "دوبان", "مسح لليسار", "مسح لليمين",
            "مسح لفوق", "مسح لتحت", "انزلاق لليسار", "انزلاق لليمين", "انزلاق لفوق", "انزلاق لتحت",
            "انسياب لليسار", "انسياب لليمين", "انسياب لفوق", "انسياب لتحت", "دايرة بتفتح", "دايرة بتقفل",
            "قص دايرة", "قص مستطيل", "إشعاعي", "ستارة رأسية", "ستارة أفقية", "قطري فوق شمال",
            "قطري فوق يمين", "قطري تحت شمال", "قطري تحت يمين", "بيكسل", "بلور أفقي", "رمادي",
            "ضغط أفقي", "ضغط رأسي", "زوم إن", "شرائح أفقية", "شرائح رأسية", "شرائح فوق", "شرائح تحت",
            "مسافة", "مسح قطري فوق شمال", "مسح قطري فوق يمين", "مسح قطري تحت شمال", "مسح قطري تحت يمين"
    };
    public static final String[] TRANS_EN = {
            "Hard cut", "Fade", "Fade black", "Fade white", "Dissolve", "Wipe left", "Wipe right",
            "Wipe up", "Wipe down", "Slide left", "Slide right", "Slide up", "Slide down",
            "Smooth left", "Smooth right", "Smooth up", "Smooth down", "Circle open", "Circle close",
            "Circle crop", "Rect crop", "Radial", "Vert open", "Horz open", "Diag top-left",
            "Diag top-right", "Diag bottom-left", "Diag bottom-right", "Pixelize", "H blur", "Fade grays",
            "Squeeze h", "Squeeze v", "Zoom in", "H slices", "V slices", "Wipe top", "Wipe bottom",
            "Distance", "Wipe TL", "Wipe TR", "Wipe BL", "Wipe BR"
    };
    public static final String[] TRANS_ID = {
            "none", "fade", "fadeblack", "fadewhite", "dissolve", "wipeleft", "wiperight",
            "wipeup", "wipedown", "slideleft", "slideright", "slideup", "slidedown",
            "smoothleft", "smoothright", "smoothup", "smoothdown", "circleopen", "circleclose",
            "circlecrop", "rectcrop", "radial", "vertopen", "horzopen", "diagtl",
            "diagtr", "diagbl", "diagbr", "pixelize", "hblur", "fadegrays",
            "squeezeh", "squeezev", "zoomin", "hlslice", "vuslice", "wipetl", "wipebl",
            "distance", "wipetl", "wipetr", "wipebl", "wipebr"
    };

    // ---------------- motion ----------------
    public static final String[] MOTION_AR = {"ثابت", "زوم إن", "زوم أوت", "تحريك يمين", "تحريك شمال", "تحريك لتحت"};
    public static final String[] MOTION_EN = {"Still", "Zoom in", "Zoom out", "Pan right", "Pan left", "Pan down"};

    // ---------------- speeds ----------------
    public static final float[] SPEEDS = {0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f};
    public static final String[] SPEED_LABELS = {"0.25x", "0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x", "3x", "4x"};

    public static final String[] ROTATE_AR = {"بدون", "90°", "180°", "270°"};
    public static final int[] ROTATE_VAL = {0, 90, 180, 270};

    // ---------------- overlay positions ----------------
    public static final String[] POS_AR = {"فوق يمين", "فوق شمال", "فوق نص", "نص", "تحت يمين", "تحت شمال", "تحت نص"};
    public static final String[] POS_EN = {"Top right", "Top left", "Top center", "Center", "Bottom right", "Bottom left", "Bottom center"};
    public static final int[] POS_GRAV = {
            android.view.Gravity.TOP | android.view.Gravity.END,
            android.view.Gravity.TOP | android.view.Gravity.START,
            android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL,
            android.view.Gravity.CENTER,
            android.view.Gravity.BOTTOM | android.view.Gravity.END,
            android.view.Gravity.BOTTOM | android.view.Gravity.START,
            android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL
    };

    // ---------------- shapes ----------------
    public static final String[] SHAPE_AR = {"بدون شكل", "دايرة", "مستطيل", "مثلث", "نجمة", "قلب", "سهم"};
    public static final String[] SHAPE_EN = {"No shape", "Circle", "Rectangle", "Triangle", "Star", "Heart", "Arrow"};

    // ---------------- colours ----------------
    public static final int[] COLORS = {
            Color.WHITE, Color.BLACK, 0xFFFF3B30, 0xFFFF9500, 0xFFFFD60A, 0xFF34C759,
            0xFF32ADE6, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55, 0xFFA2845E, 0xFF8E8E93
    };
    public static final String[] COLOR_AR = {"أبيض", "أسود", "أحمر", "برتقالي", "أصفر", "أخضر", "سماوي", "أزرق", "بنفسجي", "وردي", "بني", "رمادي"};
    public static final String[] COLOR_EN = {"White", "Black", "Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Purple", "Pink", "Brown", "Grey"};

    // ---------------- fonts ----------------
    private static final String[][] FONT_FILES = {
            {"/system/fonts/NotoNaskhArabic-Regular.ttf", "نسخ عربي"},
            {"/system/fonts/NotoSansArabic-Regular.ttf", "سانس عربي"},
            {"/system/fonts/DroidNaskh-Regular.ttf", "درويد نسخ"},
            {"/system/fonts/Roboto-Regular.ttf", "روبوتو"},
            {"/system/fonts/Roboto-Bold.ttf", "روبوتو عريض"},
            {"/system/fonts/RobotoCondensed-Regular.ttf", "روبوتو مضغوط"},
            {"/system/fonts/NotoSerif-Regular.ttf", "سيريف"},
            {"/system/fonts/CutiveMono.ttf", "خط اليد"},
            {"/system/fonts/DancingScript-Regular.ttf", "دانسينج"},
            {"/system/fonts/ComingSoon.ttf", "كومينج"}
    };
    private static List<String> fontPaths;
    private static List<String> fontNames;

    /** Fonts that actually exist on this phone. Never fetched from the internet. */
    public static synchronized void loadFonts() {
        if (fontPaths != null) return;
        fontPaths = new ArrayList<>();
        fontNames = new ArrayList<>();
        for (String[] f : FONT_FILES) {
            if (new File(f[0]).exists()) {
                fontPaths.add(f[0]);
                fontNames.add(f[1]);
            }
        }
        if (fontPaths.isEmpty()) {
            fontPaths.add("");
            fontNames.add("افتراضي");
        }
    }

    public static int fontCount() { loadFonts(); return fontPaths.size(); }
    public static String fontPath(int i) { loadFonts(); return fontPaths.get(Math.max(0, Math.min(i, fontPaths.size() - 1))); }
    public static String fontName(int i) { loadFonts(); return fontNames.get(Math.max(0, Math.min(i, fontNames.size() - 1))); }
}
