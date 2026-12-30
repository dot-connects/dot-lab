package kr.dot.sb.model

import androidx.annotation.StringRes
import kr.dot.sb.R
import java.time.LocalDate

/**
 * Everything the user configures. Plain data so the UI can be rendered from a fixed value in screenshot tests.
 * Persisted as JSON by [ConfigStore]. Colours are ARGB Longs (0xFFRRGGBB).
 */

/** The 11 iPhone clock fonts mapped to bundled open fonts (design-system.md §4.3, spec C10). */
/** [hangul] = a font with Hangul, offered only to 한글 시계 (plan-r10); the others are digit fonts. */
enum class FontId(@StringRes val label: Int, val ios: String, val defaultWeight: Int, val hangul: Boolean = false) {
    /** The theme's digit font + weight + digit style (r9 D4b); resolved by [kr.dot.sb.ui.theme.StandbyTheme.digits]. */
    THEME(R.string.model_font_theme, "Theme", 600),
    BOLD(R.string.model_font_bold, "Bold", 800),
    LIGHT(R.string.model_font_light, "Light", 250),
    ROUNDED(R.string.model_font_rounded, "Rounded", 800),
    STENCIL(R.string.model_font_stencil, "Stencil", 800),
    SERIF(R.string.model_font_serif, "Serif", 500),
    SERIF_HEAVY(R.string.model_font_serif_heavy, "Serif Heavy", 900),
    SLAB(R.string.model_font_slab, "Slab", 700),
    RAILS(R.string.model_font_rails, "Rails", 800),
    CONDENSED(R.string.model_font_condensed, "디지털", 600),
    ROUNDED_HEAVY(R.string.model_font_rounded_heavy, "풍선", 950),
    THIN(R.string.model_font_thin, "파스텔", 350),
    // r10 face fonts (plan-r10 Global Constraints: default font per new face)
    OUTFIT(R.string.model_font_outfit, "Outfit", 100),
    BIG_SHOULDERS(R.string.model_font_big_shoulders, "Big Shoulders", 900),
    BAGEL(R.string.model_font_bagel, "Bagel Fat One", 400),
    TITAN(R.string.model_font_titan, "Titan One", 400),
    FREDOKA(R.string.model_font_fredoka, "Fredoka", 700),
    OSWALD(R.string.model_font_oswald, "Oswald", 600),
    PLEX_MONO(R.string.model_font_plex_mono, "IBM Plex Mono", 500),
    BARLOW(R.string.model_font_barlow, "Barlow Condensed", 600),
    JOST(R.string.model_font_jost, "Jost", 500),
    PLAYFAIR(R.string.model_font_playfair, "Playfair Display", 800),
    // 한글 시계 fonts (mockup KFONTS)
    HANGUL_SERIF(R.string.model_font_hangul_serif, "Gowun Batang", 700, hangul = true),
    HANGUL_GOTHIC(R.string.model_font_hangul_gothic, "Pretendard", 700, hangul = true),
    HANGUL_ROUND(R.string.model_font_hangul_round, "Jua", 400, hangul = true),
    HANGUL_PEN(R.string.model_font_hangul_pen, "Nanum Pen Script", 400, hangul = true),
}

/** r10 dropped RAINBOW and GLASS; [kr.dot.sb.settings.ConfigCodec] reads them as SOLID. */
enum class Effect(@StringRes val label: Int) { SOLID(R.string.model_effect_solid), TWO_COLOR(R.string.model_effect_two_color), GLOW(R.string.model_effect_glow) }
enum class Background(@StringRes val label: Int) { BLACK(R.string.model_bg_black), COLOR(R.string.model_bg_color), GRADIENT(R.string.model_bg_gradient) }
/** r10: Latin digits only (the other numeral systems and their UI are gone; stored values read as LATN). */
/** 문자 시계 words (12-06): the app language, or a fixed one (a Korean phone may want English words and back). */
enum class WordLang(@StringRes val label: Int, val tag: String?) {
    AUTO(R.string.model_wordlang_auto, null), KO(R.string.lang_ko, "ko"), EN(R.string.lang_en, "en"),
}

enum class Numerals(@StringRes val label: Int) {
    LATN(R.string.model_numerals_latn);

    fun convert(s: String): String = s
}
/**
 * The look of every StandBy surface (plan-r13 Part D: seven, in strip order). r13 removed PAPER, CANDLE and FLIP;
 * [kr.dot.sb.settings.ConfigCodec] reads them as DAYPAPER, MOODLIGHT (+ the candle edit) and IPHONE. [ko] is for
 * logs and settings rows only — pickers show previews, never names.
 */
enum class Theme(@StringRes val label: Int) {
    IPHONE(R.string.model_theme_iphone), DAYPAPER(R.string.model_theme_daypaper), RADIO(R.string.model_theme_radio),
    MOODLIGHT(R.string.model_theme_moodlight), SKY(R.string.model_theme_sky), NEON(R.string.model_theme_neon),
    TERMINAL(R.string.model_theme_terminal),
}

/** Board background (r9): the theme's own, or one of eight presets laid under translucent plates. */
enum class BoardBg(@StringRes val label: Int) {
    THEME(R.string.model_boardbg_theme), BLACK(R.string.model_boardbg_black), GRAPHITE(R.string.model_boardbg_graphite),
    MIDNIGHT(R.string.model_boardbg_midnight), AMBER(R.string.model_boardbg_amber), AURORA(R.string.model_boardbg_aurora),
    TIME_OF_DAY(R.string.model_boardbg_time_of_day), PHOTO_BLUR(R.string.model_boardbg_photo_blur), SOLID(R.string.model_boardbg_solid),
}

/** Reading text size (r9): message / sender / meta only; hero numbers are slot-sized and never scaled. */

/** Full-screen analog dial layout (r9): round dial, edge-following square, four big numerals, bars only, half digital. */
enum class AnalogStyle(@StringRes val label: Int) {
    ROUND(R.string.model_analog_round), RECT(R.string.model_analog_rect), BIG4(R.string.model_analog_big4),
    MINIMAL(R.string.model_analog_minimal), DUO(R.string.model_analog_duo),
}

/** 앱 바로가기: the most apps one card holds. */
const val MAX_APPS = 8

/** Global app-card options; face is retained for decoding pre-v17 per-instance options. */
data class SlotOptions(
    /** 앱 바로가기 card (plan-r14 C1): package names in tap order, at most [MAX_APPS]. */
    val apps: List<String> = emptyList(),
    /** A clock card's own face (null = the board's [Board.clockFace]). */
    val face: FaceId? = null,
    /** 앱 바로가기 icon colour (plan-r15 E6). */
    val iconStyle: IconStyle = IconStyle.ORIGINAL,
    val appSource: AppSource = AppSource.PICKED,
    /** Number of apps from usage history: 4, 6 or 8; ignored for [AppSource.PICKED]. */
    val appCount: Int = 4,
)

enum class AppSource { PICKED, RECENT, FREQUENT }

/** 앱 바로가기 icons: the app's own colours, or its monochrome layer in the theme accent (API 33+, else original). */
enum class IconStyle { ORIGINAL, THEMED }

/** plan-r15 E8: the unfold mood light's motion. */
enum class MoodEffect(@StringRes val label: Int) {
    STILL(R.string.model_mood_still), CYCLE(R.string.model_mood_cycle), BREATHE(R.string.model_mood_breathe), CANDLE(R.string.model_mood_candle),
}

/**
 * plan-r15 E8 mood light: [bright] = bar position 0..1 (perceptual, [kr.dot.sb.platform.Brightness.fromBar]) up to the
 * panel maximum; [speed] 0..1 = 천천히..빠르게 for the effects.
 */
data class Mood(val bright: Float = 0.6f, val color: Long = 0xFFFFB36B, val effect: MoodEffect = MoodEffect.STILL, val speed: Float = 0.5f)

/** Mood light colours: the glow colours + 분홍/보라/하늘 (E8). */
val MOOD_COLORS: List<Pair<Int, Long>> = listOf(
    R.string.model_moodcolor_orange to 0xFFFFB36BL, R.string.model_moodcolor_amber to 0xFFFFA81FL,
    R.string.model_moodcolor_red to 0xFFFF453AL, R.string.model_moodcolor_mint to 0xFF85D4BAL,
    R.string.model_moodcolor_white to 0xFFFFFFFFL, R.string.model_moodcolor_pink to 0xFFFF8FB8L,
    R.string.model_moodcolor_purple to 0xFFB48CFFL, R.string.model_moodcolor_sky to 0xFF7CC8FFL,
)

/** r11 theme editor: the glow's shape (무드등). */
enum class GlowShape(@StringRes val label: Int) { ROUND(R.string.model_glow_round), SUNSET(R.string.model_glow_sunset), TWIN(R.string.model_glow_twin) }

/** r13 사용자 지정 (plan-r13 A2): 배경 종류, 테두리, 질감, 카드 글꼴, 글자 두께. */
enum class BgKind { SOLID, GRADIENT, GLOW }
enum class Border { NONE, THIN, THICK }
/** [SCANLINE] is for theme tokens only (1 px dark line every 3 px); the editor never offers it. */
enum class Texture { NONE, PAPER, GRAIN, LINEN, METAL, FROST, SCANLINE }
enum class CardFont { GOTHIC, SERIF, ROUND, PEN }
enum class TextWeight { LIGHT, NORMAL, BOLD }

/**
 * r11 "테마 위에 내 색 입히기": one theme's edit; every field null = the theme's token. Applied in one place
 * (`ThemeTokens.with` through `AppConfig.drawnTheme`) and only on the theme background. Colours are ARGB Longs.
 */
data class ThemeEdit(
    /** 1..3 page stops (SKY: top / middle / bottom; GRADIENT needs 3, else the drawing fills them). */
    val bg: List<Long>? = null,
    /** 무드등: the glow colour (its alpha stays the theme's). */
    val glow: Long? = null,
    /** 0..1, 0.5 = the theme's glow (multiplier 2 × value). r12 NEON/TERMINAL used it as the halo: v11 moved that to [textGlow]. */
    val glowStrength: Float? = null,
    /** Glow centre as 0..1 of the page. */
    val glowAt: Pair<Float, Float>? = null,
    val glowShape: GlowShape? = null,
    /** Card colour (RADIO 판). */
    val plate: Long? = null,
    /** 구분선 색 (drawn when the card shape is RULE). */
    val rule: Long? = null,
    /** 카드 진하기: absolute alpha of both plates, [PLATE_ALPHA]. */
    val plateAlpha: Float? = null,
    /** 카드 모양: any style on any theme (r13). */
    val plateStyle: kr.dot.sb.ui.theme.PlateStyle? = null,
    /** Corner radius ratio 0..0.2. */
    val radius: Float? = null,
    val accent: Long? = null,
    val ink: Long? = null,
    /** 시간 따라 흐름: 2..3 stops morning → (noon) → evening; null = off. */
    val flow: List<Long>? = null,
    // r13 (plan-r13 A2)
    val bgKind: BgKind? = null,
    val border: Border? = null,
    val borderColor: Long? = null,
    val bgTexture: Texture? = null,
    val cardTexture: Texture? = null,
    /** 질감 정도 for both textures, [TEXTURE_AMT]; null = 0.5. */
    val textureAmt: Float? = null,
    /** 글자 빛 번짐 0..1 (0 = off, null = the theme's). */
    val textGlow: Float? = null,
) {
    val isEmpty: Boolean get() = this == ThemeEdit()

    /**
     * Within range for [theme] (codec decode/encode and every write): non-finite floats dropped, ranges clamped, lists of
     * the wrong length dropped, light-theme pages floored. Every field is allowed on every theme (r13). Never throws.
     */
    fun sanitized(theme: Theme): ThemeEdit {
        fun f(v: Float?, r: ClosedFloatingPointRange<Float>) = v?.takeIf { it.isFinite() }?.coerceIn(r.start, r.endInclusive)
        return ThemeEdit(
            // light themes stay light (night and the dark twins rely on it): page picks floored at HSL lightness 0.6
            bg = bg?.takeIf { it.size in 1..3 }?.let { s -> if (theme in LIGHT) s.map { kr.dot.sb.ui.theme.Hsl.floor(it, LIGHT_FLOOR) } else s },
            glow = glow,
            glowStrength = f(glowStrength, 0f..1f),
            glowAt = glowAt?.takeIf { it.first.isFinite() && it.second.isFinite() }?.let { it.first.coerceIn(0f, 1f) to it.second.coerceIn(0f, 1f) },
            glowShape = glowShape,
            plate = plate,
            rule = rule,
            plateAlpha = f(plateAlpha, PLATE_ALPHA),
            plateStyle = plateStyle,
            radius = f(radius, 0f..0.2f),
            accent = accent,
            ink = ink,
            flow = flow?.takeIf { it.size in 2..3 },
            bgKind = bgKind, border = border, borderColor = borderColor, bgTexture = bgTexture, cardTexture = cardTexture,
            textureAmt = f(textureAmt, TEXTURE_AMT), textGlow = f(textGlow, 0f..1f),
        )
    }

    companion object {
        /** 카드 진하기 range (plan-r11 round 4: 0.05 so 촛불's ≈ 0.06 plate is reachable). */
        val PLATE_ALPHA = 0.05f..1f

        /** Themes with a light page (ThemeTokens.light), and the lightness their page picks never go under. */
        val LIGHT = setOf(Theme.DAYPAPER, Theme.RADIO)
        const val LIGHT_FLOOR = 0.6f

        /** 질감 정도 range (capped at 0.8 so small text stays readable, plan-r13 A4). */
        val TEXTURE_AMT = 0.1f..0.8f
    }
}

/** 내 테마로 저장: a theme plus its edit under a name; listed first in the theme strip. */
data class MyTheme(val name: String, val base: Theme, val edit: ThemeEdit)

enum class ClockLayout(@StringRes val label: Int) { IPHONE(R.string.model_layout_default), CENTER(R.string.model_layout_center), TWO_LINES(R.string.model_layout_two_lines) }
enum class AnalogNumbers(@StringRes val label: Int) {
    FOUR(R.string.model_numbers_four), TWELVE(R.string.model_numbers_twelve), ROMAN(R.string.model_numbers_roman),
    NONE(R.string.model_numbers_none), DUO(R.string.model_numbers_duo),
}
enum class AnalogTicks(@StringRes val label: Int) {
    IPHONE(R.string.model_ticks_default), SHORT(R.string.model_ticks_short), HOURS(R.string.model_ticks_hours), NONE(R.string.model_ticks_none),
}

/** Relief faces' 보기 (r11 Part C): the day dial, the 야광 dial always, or 야광 only at night. */
enum class LumeView(@StringRes val label: Int) { DAY(R.string.model_lume_day), LUME(R.string.model_lume_lume), NIGHT(R.string.model_lume_night) }

/** 입체 네모 hour numerals (12/3/6/9). */
enum class SquareNumerals(@StringRes val label: Int) { THIN(R.string.model_sqnum_thin), SANDWICH(R.string.model_sqnum_sandwich), NONE(R.string.model_sqnum_none) }

/** Full-screen clock faces in vertical-swipe order (spec C1), plus the two other places a styled time appears. */
enum class FaceId(@StringRes val label: Int) {
    DIGITAL(R.string.model_face_digital), ANALOG(R.string.model_face_analog), WORLD(R.string.model_face_world),
    SOLAR(R.string.model_face_solar), FLOAT(R.string.model_face_float), DESK(R.string.model_face_desk),
    PHOTOS_TIME(R.string.model_face_photos_time),
    // r10 clock gallery (plan-r10 Tasks 6-9); until their renderer lands they draw as DIGITAL
    THIN(R.string.model_face_thin), SPLIT(R.string.model_face_split), COLOR_BLOCK(R.string.model_face_color_block),
    STICKER(R.string.model_face_sticker), BALLS(R.string.model_face_balls), FLIP(R.string.model_face_flip), LED(R.string.model_face_led),
    LCD(R.string.model_face_lcd), DOT_MATRIX(R.string.model_face_dot_matrix), WALL(R.string.model_face_wall),
    CALENDAR(R.string.model_face_calendar), HANGUL(R.string.model_face_hangul), DAY_BAR(R.string.model_face_day_bar),
    RIM(R.string.model_face_rim),
    // r11 Part C (spec-relief-clocks.md): watch-dial faces with applied lume capsules
    RELIEF(R.string.model_face_relief), RELIEF_SQUARE(R.string.model_face_relief_square), RELIEF_DIGITAL(R.string.model_face_relief_digital),
    // 11-30 (mockups/homeview-faces.src.html): faces on their own coloured dial
    BIG_ANALOG(R.string.model_face_big_analog), FADE(R.string.model_face_fade), MODULAR(R.string.model_face_modular),
    GLASS_PHOTO(R.string.model_face_glass_photo),
}

data class ClockStyle(
    val font: FontId,
    val weight: Int,
    val sizePct: Int = 100,
    val widthPct: Int = 100,
    val color: Long,
    val color2: Long = 0xFFAA88FE,
    val effect: Effect = Effect.SOLID,
    val background: Background = Background.BLACK,
    val bgColor: Long = 0xFF101828,
    val bgColor2: Long = 0xFF2A1846,
    val numerals: Numerals = Numerals.LATN,
    val layout: ClockLayout = ClockLayout.IPHONE,
    val showInfo: Boolean = true,
    // analog only
    val analogNumbers: AnalogNumbers = AnalogNumbers.FOUR,
    val analogTicks: AnalogTicks = AnalogTicks.IPHONE,
    val numeralColor: Long = 0xFFD8D8DA,
    val handColor: Long = 0xFFC5C0C4,
    val secondColor: Long = 0xFFE9893A,
    val weekdayColor: Long = 0xFFD04450,
    val tickColor: Long = 0xFF98989F,
    // world only
    val litDotColor: Long = 0xFF98989F,
    // r10 faces with their own look (plan-r10): null = `ui.clock.FaceDefaults`, set only when edited
    val hourColor: Long? = null,
    val minuteColor: Long? = null,
    /** 한글 시계 emphasis. */
    val accentColor: Long? = null,
    val wordLang: WordLang = WordLang.AUTO,
    val plateColor: Long? = null,
    val digitColor: Long? = null,
    val panelColor: Long? = null,
    val inkColor: Long? = null,
    val dotColor: Long? = null,
    val faceColor: Long? = null,
    val calendarColor: Long? = null,
    val barColor: Long? = null,
    val rimColor: Long? = null,
    val paperColor: Long? = null,
    val ledColor: Long? = null,
    /** Index into `FaceDefaults.PAIRS` (색 블록) / `FaceDefaults.TRIOS` (스티커, 공 숫자). */
    val pairPreset: Int? = null,
    val trioPreset: Int? = null,
    // r11 Part C (Relief faces)
    val lumeView: LumeView = LumeView.DAY,
    /** 기계식 스윕 (true) or 쿼츠 틱 second hand. */
    val sweep: Boolean = false,
    /** 캡슐 디지털: 24 h (true) / 12 h (false); null = the phone's setting. */
    val h24: Boolean? = null,
    /** 캡슐 디지털: the engraved off segments. */
    val ghost: Boolean = true,
    /** 입체 네모: how 12/3/6/9 are made. */
    val squareNumerals: SquareNumerals = SquareNumerals.THIN,
    // r14 디지털 (plan-r14 A2): digit index 1 in accDeep, digits as big as the box allows, overlapping tilted digits
    val accentMiddle: Boolean = false,
    val fill: Boolean = false,
    val overlap: Boolean = false,
    /** 배경 투명: a face with its own background draws on the card plate / page instead, in theme ink. */
    val clearBg: Boolean = false,
) {
    companion object {
        /** iPhone look per face (canon §2-3, design-system §2.1). */
        fun default(face: FaceId): ClockStyle = when (face) {
            FaceId.DIGITAL, FaceId.DESK, FaceId.THIN, FaceId.SPLIT, FaceId.COLOR_BLOCK, FaceId.STICKER, FaceId.BALLS, FaceId.FLIP,
            FaceId.LED, FaceId.LCD, FaceId.DOT_MATRIX, FaceId.WALL, FaceId.CALENDAR, FaceId.HANGUL, FaceId.DAY_BAR, FaceId.RIM,
            FaceId.RELIEF_DIGITAL, FaceId.BIG_ANALOG, FaceId.FADE, FaceId.MODULAR, FaceId.GLASS_PHOTO,
            -> ClockStyle(FontId.CONDENSED, 700, widthPct = 94, color = 0xFF76A6F3)
            // plan-r15 E9 #12: 입체 시계 / 입체 네모 날짜·요일 starts off
            FaceId.RELIEF, FaceId.RELIEF_SQUARE -> ClockStyle(FontId.CONDENSED, 700, widthPct = 94, color = 0xFF76A6F3, showInfo = false)
            FaceId.FLOAT -> ClockStyle(FontId.ROUNDED_HEAVY, 950, color = 0xFF4D9BEF)
            FaceId.SOLAR -> ClockStyle(
                FontId.THIN, 350, color = 0xFFDCCAF7, color2 = 0xFF9DF0F7, effect = Effect.TWO_COLOR,
                background = Background.GRADIENT, bgColor = 0xFFA396AE, bgColor2 = 0xFFB4E6E2,
            )
            FaceId.WORLD -> ClockStyle(FontId.LIGHT, 400, color = 0xFFFFAF3B)
            // iPhone Duo analog (mockup r5 A): 8 pale-blue rounded numerals, white hands, blue second hand
            FaceId.ANALOG -> ClockStyle(
                FontId.ROUNDED, 800, widthPct = 115, color = 0xFF76A6F3, analogNumbers = AnalogNumbers.DUO,
                numeralColor = 0xFFCFEAFF, handColor = 0xFFFFFFFF, secondColor = 0xFF76A6F3, weekdayColor = 0xFFFFFFFF, tickColor = 0xFFDDE6F0,
            )
            FaceId.PHOTOS_TIME -> ClockStyle(FontId.BOLD, 600, color = 0xFFFFFFFF)
        }

        /** Shared accent swatches (design-system §2.1). */
        val SWATCHES = listOf(
            0xFF76A6F3, 0xFF4D9BEF, 0xFFAA88FE, 0xFFFD6890, 0xFFE162B6, 0xFFFF453A, 0xFFFE7F7A,
            0xFFFF9C56, 0xFFFFD74B, 0xFF6FDC86, 0xFF30CEDA, 0xFFD5D9DF, 0xFFFFFFFF,
        )

        /** Solar palettes: bg start, bg end, digits start, digits end (mockup r3). */
        val SOLAR_SETS = listOf(
            listOf(0xFFA396AE, 0xFFB4E6E2, 0xFFDCCAF7, 0xFF9DF0F7),
            listOf(0xFFB07A86, 0xFFF2C49B, 0xFFFFD0DC, 0xFFFFE6B0),
            listOf(0xFF4F5DA8, 0xFF9C7FD8, 0xFFB9C8FF, 0xFFE2C9FF),
            listOf(0xFF5E8F6E, 0xFFD8E39A, 0xFFCFF5D0, 0xFFFFF7B8),
            listOf(0xFF9B4F4F, 0xFFF59B6B, 0xFFFFC2B0, 0xFFFFE0A6),
            listOf(0xFF3D7F8F, 0xFF7FD3E6, 0xFFB6F1FF, 0xFFD8FFF4),
            listOf(0xFF6B6B70, 0xFFB5B5BA, 0xFFE6E6EA, 0xFFFFFFFF),
        )
    }
}

enum class Layout(@StringRes val label: Int, val slots: Int) {
    ONE(R.string.model_slots_one, 1), TWO(R.string.model_slots_two, 2), BIG2(R.string.model_slots_big2, 3),
    TWO2(R.string.model_slots_two2, 3), FOUR(R.string.model_slots_four, 4), THREE(R.string.model_slots_three, 3)
}

/** 달력 card looks (11-30): the theme's month / events card, or the paper month over a huge day number. Card arrows switch them. */
enum class CalendarStyle(@StringRes val label: Int) { BASIC(R.string.model_calstyle_basic), BIG_DATE(R.string.model_calstyle_big_date) }

enum class CardType(@StringRes val label: Int) {
    /** Any of 내 시계: every clock card uses [AppConfig.clockCardFace]. */
    CLOCK(R.string.model_card_clock), MUSIC(R.string.model_card_music), TIMER(R.string.model_card_timer), SLEEP(R.string.model_card_sleep),
    DDAY(R.string.model_card_dday), AGENDA(R.string.model_card_agenda), USAGE(R.string.model_card_usage),
    WEATHER(R.string.model_card_weather), CALENDAR(R.string.model_card_calendar), MEMORIES(R.string.model_card_memories),
    /** Launcher shortcuts (plan-r14 C1, replaced the r9 phone widget); the packages live in [SlotOptions.apps]. Boards only. */
    APPS(R.string.model_card_apps),
    /** The phone's notifications (r9: the old stack and list cards decode to this, D3). */
    NOTIF(R.string.model_card_notif),
    /** 다음 알람 + [빠른 알람] [알람 앱 열기] (11-14 #8). */
    ALARM(R.string.model_card_alarm),
    /** Charge %, time to full, charge curve; the big slots add sound mode, ring volume, brightness, 방해 금지. */
    BATTERY(R.string.model_card_battery);

    val isNotif: Boolean get() = this == NOTIF
}

/**
 * One swipeable screen of slots. In a slot, a list of more than one card is a vertical stack (iPhone widget stack).
 * [accent] null = follow the hero clock (design-system §5.1).
 */
data class Board(
    val id: String,
    val name: String,
    val layout: Layout,
    val slots: List<List<CardType>>,
    val accent: Long? = null,
    /** Which clock style the board's clock-like cards use. */
    val clockFace: FaceId = FaceId.DIGITAL,
    /** Decode-only pre-v17 options by "slotIdx:stackIdx". */
    val options: Map<String, SlotOptions> = emptyMap(),
    /** Off = stays in 페이지 구성 (dimmed) but leaves the pager (r10). */
    val on: Boolean = true,
)

enum class NightMode(@StringRes val label: Int) { AUTO(R.string.model_night_auto), SCHEDULE(R.string.model_night_schedule), OFF(R.string.model_off) }
enum class DisplayOff(@StringRes val label: Int) { AUTO(R.string.model_displayoff_auto), AFTER_20S(R.string.model_displayoff_20s), NEVER(R.string.model_displayoff_never) }
enum class UnfoldAction(@StringRes val label: Int) { BOOK_BOARD(R.string.model_unfold_board), MOOD_LIGHT(R.string.model_unfold_mood) }
/** r10: one "백색소음" (the old brown-noise generator); stored PINK/BROWN read as WHITE. */
enum class SleepSound(@StringRes val label: Int) {
    RAIN(R.string.model_sound_rain), WAVES(R.string.model_sound_waves), FIRE(R.string.model_sound_fire), WHITE(R.string.model_sound_white),
}

/** Timer end alert (r15 §5): played 3 times when a countdown ends; tones in platform/TimerSound. */
enum class TimerAlert(@StringRes val label: Int) {
    TWO_TONE(R.string.model_alert_two_tone), BELL(R.string.model_alert_bell), RISING(R.string.model_alert_rising),
    VIBRATE(R.string.model_alert_vibrate), OFF(R.string.model_off),
}

/** Sleep timer choices (settings chips, the sleep card's minutes chip). */
val SLEEP_MINUTES = listOf(15, 30, 45, 60, 90)

data class DDay(val name: String, val date: LocalDate)
/** [zone] = IANA zone ("Europe/London") for the world clock; null = saved before zones were stored (see Cities.zoneOf). */
data class City(val name: String, val lat: Double, val lon: Double, val zone: String? = null)

data class AppConfig(
    /**
     * Clock styles the user **edited** (r9 D4). A face missing here is drawn with the theme's default
     * (`AppConfig.clockStyle`), so switching theme restyles every untouched clock.
     */
    val styles: Map<FaceId, ClockStyle> = emptyMap(),
    val boards: List<Board> = Presets.boards(),
    /** Horizontal page order: widgets, photos, clocks are fixed first three pages (iPhone), then [boards]. */
    val startPage: Int = 2,
    /** The user picked [startPage] (처음 보이는 페이지): the stand opens on it every time. false = it follows the last page seen. */
    val startFixed: Boolean = false,
    val use24h: Boolean? = null, // null = follow system
    val nightMode: NightMode = NightMode.AUTO,
    val nightStartHour: Int = 22,
    val nightEndHour: Int = 7,
    val nightEnterLux: Float = 3f,
    val nightExitLux: Float = 8f,
    val nightMaxBrightness: Float = 0.3f,
    /** Day brightness 0..1 set from the on-screen bar or settings; null = follow the system auto brightness. */
    val dayBrightness: Float? = null,
    /** Plug in with the screen off/locked and StandBy comes up (job + full-screen intent, no service). */
    val startOnCharge: Boolean = true,
    /** Only a wireless charger starts StandBy (a cable does not). */
    val chargeWirelessOnly: Boolean = false,
    /** plan-r15 C2: with [chargeWirelessOnly], only a phone lying in landscape starts StandBy (가로로 놓였을 때만 켜기). */
    val startLandscapeOnly: Boolean = false,
    val displayOff: DisplayOff = DisplayOff.AUTO,
    val motionToWake: Boolean = true,
    val showNotifications: Boolean = true,
    val previewOnTapOnly: Boolean = false,
    val burnInShift: Boolean = true,
    val widgetLeft: List<CardType> = listOf(CardType.CLOCK, CardType.CALENDAR, CardType.WEATHER),
    val widgetRight: List<CardType> = listOf(CardType.CALENDAR, CardType.WEATHER, CardType.AGENDA),
    /** Decode-only pre-v17 options by "side:index". */
    val widgetOptions: Map<String, SlotOptions> = emptyMap(),
    val appsCard: SlotOptions = SlotOptions(),
    /** null keeps the legacy DIGITAL fallback; fresh installs start with the analog card. */
    val clockCardFace: FaceId? = FaceId.ANALOG,
    /** Every 달력 card's look (the card's arrows and its settings row write it). */
    val calendarStyle: CalendarStyle = CalendarStyle.BASIC,
    /** 큰 날짜 only: the big number's tint and today's disc (null = sky blue number, red disc). */
    val calendarAccent: Long? = null,
    /** 큰 날짜 only: draw on its own pale paper instead of the card's plate. */
    val calendarPaper: Boolean = false,
    /** A ringing alarm shows StandBy's own alarm screen (off = only the clock app's screen). */
    val alarmScreen: Boolean = true,
    /** A ringing alarm lights the fold's inner screen (foldables only). */
    val alarmGlow: Boolean = true,
    val glowColor: Long = 0xFFFFB36B,
    val glowStartMinBefore: Int = 0,
    val glowRampSec: Int = 6,
    val onUnfold: UnfoldAction = UnfoldAction.BOOK_BOARD,
    val ddays: List<DDay> = emptyList(),
    val city: City = City("서울", 37.5665, 126.9780),
    val worldCities: List<City> = listOf(City("서울", 37.5665, 126.9780)),
    val usageEnabled: Boolean = true,
    val sleepSound: SleepSound = SleepSound.RAIN,
    val sleepMinutes: Int = 45,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val timerAlert: TimerAlert = TimerAlert.TWO_TONE,
    /** Look of every StandBy surface; clock styles stay per clock on top of it. Change it with `withTheme`. */
    val theme: Theme = Theme.IPHONE,
    val boardBg: BoardBg = BoardBg.THEME,
    /** Colour of [BoardBg.SOLID]. */
    val boardBgColor: Long = 0xFF1A1430,
    val analogStyle: AnalogStyle = AnalogStyle.ROUND,
    /** Faces of the clocks page, in swipe order (r10). A save without it (r9 and older) gets the old five. */
    val myClocks: List<FaceId> = listOf(FaceId.DIGITAL, FaceId.FLIP, FaceId.HANGUL, FaceId.ANALOG),
    /** plan-r15 E5 여러 시계 돌려 보기: off = the clocks page shows only `myClocks[0]` (clock cards keep the whole list). */
    val rotateClocks: Boolean = true,
    /** Calendars hidden from agenda/calendar cards, keyed "accountType|accountName|calendarName" (ids get reused). */
    val excludedCalendars: Set<String> = emptySet(),
    /** Dim to 35 % while the battery is hot (r10). */
    val heatProtect: Boolean = true,
    /** Unfold mood light turns itself off after this many minutes; 0 = never. One of [MOOD_AUTO_OFF_MIN]. */
    val moodAutoOffMin: Int = 30,
    /** plan-r15 E8: brightness, colour, effect and speed of the unfold mood light. */
    val mood: Mood = Mood(),
    /** plan-r15 E7: while the mood light is on, the outer screen shows the clock (dual-screen, where the phone allows it). */
    val tentClock: Boolean = true,
    /** plan-r15 F10: tips already shown or tried ([kr.dot.sb.settings.Tip] names); a tip in here never pops up again. */
    val tipsSeen: Set<String> = emptySet(),
    /** At night a notification never wakes a screen that is off (the alarm always does). */
    val nightNotifQuiet: Boolean = true,
    /** Seconds per photo on the photos page. One of [PHOTO_INTERVAL_SEC]. */
    val photoIntervalSec: Int = 15,
    /** Fixed pages switched off in 페이지 구성: [PAGE_WIDGETS] / [PAGE_PHOTOS] (the clock page is always on). */
    val pagesOff: Set<String> = emptySet(),
    /**
     * Pages ([kr.dot.sb.settings.PageRef.id]) a new install starts without because they would be empty: they come on by
     * themselves once their grant or folder is there ([kr.dot.sb.settings.Pages.openWaiting]). Empty in every older save.
     */
    val pagesWaiting: Set<String> = emptySet(),
    /** plan-r15 B1: SAF tree URIs the user picked (photos page, 추억, 사진 흐림); write with [withPhotoFolders]. */
    val photoFolders: List<String> = emptyList(),
    /** Photos-page chip: one of [photoFolders], null = every folder. A view filter only, never rewrites the list. */
    val photoFilter: String? = null,
    /** r11 per-theme edits (never empty edits). Write with `withThemeEdit`; drawn only on [BoardBg.THEME]. */
    val themeEdits: Map<Theme, ThemeEdit> = emptyMap(),
    /** r11 내 테마. Write with `withMyThemes` / `saveMyTheme` / `renameMyTheme` / `deleteMyTheme`. */
    val myThemes: List<MyTheme> = emptyList(),
    /** r13: the 내 테마 the current look came from (저장 prefills it); null = a built-in or never saved. */
    val customFrom: String? = null,
) {
    /** The picked folders; a [photoFilter] no longer among them goes back to every folder. */
    fun withPhotoFolders(list: List<String>) = copy(photoFolders = list.distinct(), photoFilter = photoFilter?.takeIf { it in list })
}

const val PAGE_WIDGETS = "widgets"
const val PAGE_PHOTOS = "photos"

val MOOD_AUTO_OFF_MIN = listOf(0, 3, 10, 15, 30)
val PHOTO_INTERVAL_SEC = listOf(10, 15, 30, 60, 300)

object Presets {
    private fun b(id: String, name: String, layout: Layout, vararg cards: CardType, face: FaceId = FaceId.DIGITAL) =
        Board(id, name, layout, cards.map { listOf(it) }, clockFace = face)

    /** Mockup r4 presets (desk = iPhone-less "책상" face kept as a board). */
    fun boards(): List<Board> = listOf(
        b("modular", "한눈에", Layout.TWO2, CardType.WEATHER, CardType.AGENDA, CardType.MUSIC),
        // the usage card exists only in the personal build
        b("desk", "작업 책상", Layout.BIG2, CardType.CLOCK, CardType.TIMER, if (kr.dot.sb.data.UsageFeature.enabled) CardType.USAGE else CardType.DDAY),
        b("music", "음악", Layout.TWO, CardType.CLOCK, CardType.MUSIC),
        b("bed", "잠자리", Layout.TWO, CardType.CLOCK, CardType.SLEEP),
        b("book", "펼친 화면", Layout.BIG2,
 CardType.MEMORIES, CardType.WEATHER, CardType.CALENDAR),
    )

    /** Pages of [fresh] that stay off until their grant or folder is there. */
    val WAITING = setOf(PAGE_PHOTOS, "modular", "music", "book")

    /**
     * A new install: 기본 페이지 (시계와 달력), 시계, 작업 책상, 잠자리, all full without a single grant. [AppConfig]'s own
     * defaults keep every page on: they are what an older save's missing fields read as. The weather city follows the
     * phone's time [zone] (Seoul in Korea).
     */
    fun fresh(zone: String = java.time.ZoneId.systemDefault().id): AppConfig = AppConfig(
        boards = boards().map { if (it.id in WAITING) it.copy(on = false) else it }, pagesOff = setOf(PAGE_PHOTOS), pagesWaiting = WAITING,
    ).let { c -> kr.dot.sb.settings.Cities.forZone(zone)?.let { c.copy(city = it) } ?: c }
}

/** A [빠른 알람] choice: [minutes] from now, or the next [at] (the "직접 정하기" time). */
data class QuickAlarm(val minutes: Int? = null, val at: java.time.LocalTime? = null) {
    fun label(ctx: android.content.Context): String = when {
        minutes != null -> "+" + listOfNotNull(
            (minutes / 60).takeIf { it > 0 }?.let { ctx.getString(R.string.model_quick_hours, it) },
            (minutes % 60).takeIf { it > 0 }?.let { ctx.getString(R.string.model_quick_minutes, it) },
        ).joinToString(" ")
        else -> ctx.getString(R.string.model_quick_tomorrow, at!!.hour, at.minute)
    }

    /** When it rings, from [now] (seconds dropped): a clock time is its next occurrence. */
    fun target(now: java.time.LocalDateTime): java.time.LocalDateTime {
        val n = now.withSecond(0).withNano(0)
        if (minutes != null) return n.plusMinutes(minutes.toLong())
        val today = n.toLocalDate().atTime(at!!)
        return if (today.isAfter(n)) today else today.plusDays(1)
    }

    companion object {
        /** The sheet's fixed choices (operator 11-14: +5분 · +30분 · +1시간, then 직접 정하기). */
        val PRESETS = listOf(QuickAlarm(minutes = 5), QuickAlarm(minutes = 30), QuickAlarm(minutes = 60))

        /** 직접 정하기 starts on the next round half hour after [now] (21:41 → 22:00, 22:00 → 22:30). */
        fun nextHalfHour(now: java.time.LocalDateTime): java.time.LocalTime {
            val t = now.toLocalTime().withSecond(0).withNano(0)
            val m = (t.minute / 30 + 1) * 30
            return t.withMinute(0).plusMinutes(m.toLong())
        }
    }
}
