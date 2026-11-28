package com.abulkhair.wealthlab.ui.theme

/**
 * THEME CATALOGUE (locked by the product owner): 50+ selectable themes as pure DATA.
 * One [ThemeEngine] renders all of them; no screen hard-codes a colour.
 *
 * Theme #1 and the install default is "Abulkhair Group", built ONLY from the locked 7-colour
 * brand palette plus white:
 *   Ink #021D24 · Deep #042933 · Petrol #063442 · Steel #093F52 · Blue #216A85 · Sky #65A7C2 · Mist #C7E5F2
 * A unit test (ThemeCatalogueTest) fails the build if this ever changes or if a theme misses a role.
 */
data class ThemeSpec(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val dark: Boolean,
    val background: Long,
    val surface: Long,
    val card: Long,
    val border: Long,
    val primary: Long,
    val secondary: Long,
    val accent: Long,
    val textPrimary: Long,
    val textSecondary: Long
) {
    val roles: List<Long> get() = listOf(background, surface, card, border, primary, secondary, accent, textPrimary, textSecondary)
}

object Brand {
    const val INK = 0xFF021D24
    const val DEEP = 0xFF042933
    const val PETROL = 0xFF063442
    const val STEEL = 0xFF093F52
    const val BLUE = 0xFF216A85
    const val SKY = 0xFF65A7C2
    const val MIST = 0xFFC7E5F2
    const val WHITE = 0xFFFFFFFF

    /** The locked palette in canonical order. Nothing else may appear in the brand theme. */
    val locked = listOf(INK, DEEP, PETROL, STEEL, BLUE, SKY, MIST)

    fun isLocked(color: Long): Boolean = color in locked || color == WHITE
}

object ThemeCatalogue {

    const val DEFAULT_ID = "abulkhair"

    private fun t(
        id: String, en: String, ar: String, dark: Boolean,
        bg: Long, surface: Long, card: Long, border: Long,
        primary: Long, secondary: Long, accent: Long, text: Long, text2: Long
    ) = ThemeSpec(id, en, ar, dark, bg, surface, card, border, primary, secondary, accent, text, text2)

    /** Theme #1 — the brand. Uses only the 7 locked colours + white. */
    val brandDark = t(
        "abulkhair", "Abulkhair Group", "مجموعة أبو الخير", true,
        Brand.INK, Brand.DEEP, Brand.PETROL, Brand.STEEL,
        Brand.BLUE, Brand.SKY, Brand.MIST, Brand.WHITE, Brand.MIST
    )

    /** Light variant of the brand (same seven colours, inverted roles). */
    val brandLight = t(
        "abulkhair_light", "Abulkhair Group — Light", "مجموعة أبو الخير — فاتح", false,
        Brand.MIST, Brand.WHITE, Brand.WHITE, Brand.STEEL,
        Brand.BLUE, Brand.SKY, Brand.STEEL, Brand.INK, Brand.STEEL
    )

    // Hand-tuned family themes (each is a tasteful variation, named in both languages).
    val handcrafted: List<ThemeSpec> = listOf(
        t("deep_green", "Deep Green", "أخضر غامق", true, 0xFF0A1F1A, 0xFF0F2A22, 0xFF143328, 0xFF1E4436, 0xFF2E7D5B, 0xFF6BC39A, 0xFFC9F0DE, 0xFFEAF7F1, 0xFFB6D8C8),
        t("desert_sand", "Desert Sand", "رمل الصحراء", true, 0xFF1F1A12, 0xFF2A2418, 0xFF332C1E, 0xFF4A3F2A, 0xFFB98A3E, 0xFFE3B76A, 0xFFF3E3C3, 0xFFF7F1E3, 0xFFD9C9A8),
        t("burgundy", "Burgundy", "نبيتي", true, 0xFF1E0F14, 0xFF2A151C, 0xFF351A23, 0xFF4E2733, 0xFF8E2F45, 0xFFD0607A, 0xFFF5CBD6, 0xFFFBEEF1, 0xFFD8B4BE),
        t("monochrome", "Monochrome", "أبيض وأسود", true, 0xFF0D0D0D, 0xFF161616, 0xFF1F1F1F, 0xFF333333, 0xFF8C8C8C, 0xFFBFBFBF, 0xFFE6E6E6, 0xFFFAFAFA, 0xFFB3B3B3),
        t("ocean", "Ocean", "المحيط", true, 0xFF06182B, 0xFF0A2338, 0xFF0E2C46, 0xFF174668, 0xFF2A7FBF, 0xFF6FB6E8, 0xFFCDE8F8, 0xFFF2F9FE, 0xFFA9C9DE),
        t("sunset", "Sunset", "الغروب", true, 0xFF20120F, 0xFF2C1915, 0xFF3A201A, 0xFF553025, 0xFFD2691E, 0xFFF0A05A, 0xFFFFD9B5, 0xFFFFF3E8, 0xFFD9B79A),
        t("midnight_purple", "Midnight Purple", "بنفسجي ليلي", true, 0xFF14102A, 0xFF1D1739, 0xFF26204A, 0xFF3A306B, 0xFF6C5CE7, 0xFFA99BFF, 0xFFDCD5FF, 0xFFF3F0FF, 0xFFC0B7E6),
        t("forest_night", "Forest Night", "ليل الغابة", true, 0xFF0E1710, 0xFF142017, 0xFF1B2A1F, 0xFF2A3F2E, 0xFF4C8C4A, 0xFF8FD08B, 0xFFD3F0D0, 0xFFF0FAEF, 0xFFB8D6B4),
        t("copper", "Copper", "نحاسي", true, 0xFF1B1310, 0xFF251A15, 0xFF2F221B, 0xFF453228, 0xFFB87333, 0xFFE09B5C, 0xFFF6D6B6, 0xFFFDF3E9, 0xFFD8B89B),
        t("slate", "Slate", "رمادي مزرق", true, 0xFF141A21, 0xFF1C242D, 0xFF242E39, 0xFF35424F, 0xFF4F86A8, 0xFF87B7D6, 0xFFD3E5F2, 0xFFF4F8FB, 0xFFAFC1CF),
        t("rose", "Rose", "وردي", true, 0xFF20141A, 0xFF2B1B23, 0xFF35212B, 0xFF4B2F3D, 0xFFC25C8A, 0xFFE58FB3, 0xFFFBD6E4, 0xFFFEF1F6, 0xFFDAB3C4),
        t("teal", "Teal", "تركواز", true, 0xFF081A1E, 0xFF0C252B, 0xFF102F37, 0xFF17454F, 0xFF1E8F94, 0xFF5FC7C7, 0xFFC8F0EF, 0xFFEFFBFB, 0xFFA8CFCE),
        t("amber", "Amber", "عنبري", true, 0xFF1D1708, 0xFF271F0B, 0xFF322710, 0xFF4A3A1A, 0xFFC08A00, 0xFFF0BE3F, 0xFFFBE7A8, 0xFFFFF8E3, 0xFFD8C48F),
        t("indigo", "Indigo", "نيلي", true, 0xFF0F1530, 0xFF151D40, 0xFF1C2651, 0xFF2B3A76, 0xFF3F51B5, 0xFF7F8FE0, 0xFFCCD4FF, 0xFFF0F3FF, 0xFFB4BEE6),
        t("crimson", "Crimson", "قرمزي", true, 0xFF1C0A0C, 0xFF260E11, 0xFF301316, 0xFF4A1D22, 0xFFB71C2B, 0xFFE45B68, 0xFFF9C2C8, 0xFFFDEDEF, 0xFFD9A9AF),
        t("graphite", "Graphite", "جرافيت", true, 0xFF101214, 0xFF171A1D, 0xFF1F2327, 0xFF2E343A, 0xFF5D6B77, 0xFF93A6B5, 0xFFCBD9E3, 0xFFF1F5F8, 0xFFAEBBC6),
        t("bronze", "Bronze", "برونزي", true, 0xFF17110C, 0xFF211811, 0xFF2B2017, 0xFF3F2F22, 0xFF9C6B3C, 0xFFC99A64, 0xFFEED7B8, 0xFFFBF2E6, 0xFFCBB39A),
        t("plum", "Plum", "برقوقي", true, 0xFF1A1020, 0xFF23162B, 0xFF2C1D36, 0xFF3F2B4C, 0xFF7B3FA0, 0xFFB47FD6, 0xFFE7D3F4, 0xFFF8F1FC, 0xFFC9B4D6),
        t("charcoal_lime", "Charcoal & Lime", "فحمي بليموني", true, 0xFF131611, 0xFF1A1E17, 0xFF22271D, 0xFF323A2A, 0xFF8FB320, 0xFFC4E25B, 0xFFEDF7C7, 0xFFF8FCEB, 0xFFC6CFA9),
        t("stone", "Stone", "حجري", true, 0xFF1A1917, 0xFF22211E, 0xFF2B2926, 0xFF3C3934, 0xFF8A837A, 0xFFBDB5A9, 0xFFE6E0D6, 0xFFF8F5F0, 0xFFC5BFB5),
        t("cyan_ink", "Cyan Ink", "حبر سماوي", true, 0xFF04161A, 0xFF072025, 0xFF0B2A31, 0xFF123D47, 0xFF00ACC1, 0xFF57DCE8, 0xFFC6F4F8, 0xFFEFFCFE, 0xFFA0C9CF),
        t("ember", "Ember", "جمر", true, 0xFF180E08, 0xFF22140C, 0xFF2C1A10, 0xFF432616, 0xFFB4441A, 0xFFE87748, 0xFFF9CFB9, 0xFFFDF0E8, 0xFFD6AC97),
        t("mint_dark", "Mint Dark", "نعناعي غامق", true, 0xFF0B1B17, 0xFF10251F, 0xFF153027, 0xFF1F4437, 0xFF2FA37A, 0xFF74D8AF, 0xFFC8F3E1, 0xFFF0FBF6, 0xFFACD6C6),
        t("royal_blue", "Royal Blue", "أزرق ملكي", true, 0xFF0A1020, 0xFF101829, 0xFF172136, 0xFF22304F, 0xFF2B4C9B, 0xFF6C8BE0, 0xFFC3D1FA, 0xFFF0F4FF, 0xFFAEBEE3),
        t("warm_grey", "Warm Grey", "رمادي دافئ", true, 0xFF1B1916, 0xFF23201C, 0xFF2C2823, 0xFF3E3831, 0xFFA1836A, 0xFFCBAF93, 0xFFEEDFCC, 0xFFFBF6EF, 0xFFCBBFAF),
        t("high_contrast_dark", "High Contrast (Dark)", "تباين عالي (غامق)", true, 0xFF000000, 0xFF0A0A0A, 0xFF141414, 0xFFFFFFFF, 0xFF00E5FF, 0xFFFFD600, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE0E0E0),
        t("high_contrast_light", "High Contrast (Light)", "تباين عالي (فاتح)", false, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF2F2F2, 0xFF000000, 0xFF0039CB, 0xFFB00020, 0xFF000000, 0xFF000000, 0xFF3A3A3A),
        t("paper_light", "Paper", "ورق", false, 0xFFF7F4EC, 0xFFFDFBF5, 0xFFFFFFFF, 0xFFDDD6C6, 0xFF7B5E35, 0xFFA98A55, 0xFF3E3A32, 0xFF23201A, 0xFF6B6459),
        t("arctic_light", "Arctic", "قطبي", false, 0xFFEFF6FA, 0xFFF8FCFE, 0xFFFFFFFF, 0xFFCFE0EA, 0xFF1E6E93, 0xFF4D9CC0, 0xFF16303C, 0xFF0D222B, 0xFF4A6874),
        t("sage_light", "Sage", "مريمية", false, 0xFFF1F5EE, 0xFFF9FCF7, 0xFFFFFFFF, 0xFFD3E0C9, 0xFF4C7A46, 0xFF7FA876, 0xFF283326, 0xFF17200F, 0xFF5B6A55),
        t("sand_light", "Sand", "رملي", false, 0xFFF8F1E3, 0xFFFDF9F1, 0xFFFFFFFF, 0xFFE4D5BC, 0xFF9A6B2F, 0xFFC49A5D, 0xFF3B2F1E, 0xFF241B10, 0xFF6E6152),
        t("rose_light", "Rose Light", "وردي فاتح", false, 0xFFFCF2F5, 0xFFFFF9FB, 0xFFFFFFFF, 0xFFEFD3DC, 0xFFAD3E63, 0xFFD17A96, 0xFF3D1F29, 0xFF28131A, 0xFF6E4E58),
        t("lavender_light", "Lavender", "لافندر", false, 0xFFF4F1FC, 0xFFFBF9FF, 0xFFFFFFFF, 0xFFDDD5F2, 0xFF6C5CE7, 0xFF9C90F0, 0xFF2B2350, 0xFF1B163B, 0xFF5A5580),
        t("mint_light", "Mint Light", "نعناعي فاتح", false, 0xFFEEFAF5, 0xFFF8FEFB, 0xFFFFFFFF, 0xFFCBEBDD, 0xFF2E8B6E, 0xFF5FB79B, 0xFF123027, 0xFF0A1F19, 0xFF4C6C61),
        t("sunflower_light", "Sunflower", "عبّاد الشمس", false, 0xFFFFF8E1, 0xFFFFFDF4, 0xFFFFFFFF, 0xFFEFE0B0, 0xFFB8860B, 0xFFD9A93F, 0xFF33290A, 0xFF201A06, 0xFF6B5E3A),
        t("sky_light", "Sky", "سماوي", false, 0xFFEAF4FB, 0xFFF6FAFE, 0xFFFFFFFF, 0xFFCBE1F0, 0xFF2C7AA8, 0xFF62A6CB, 0xFF12303F, 0xFF081E28, 0xFF4C6B7B)
    )

    /**
     * Generated accents, used to extend the handcrafted list well past 50 without repeating colours.
     * Each generated theme keeps a calm, readable dark base and a distinct hue + Arabic name.
     */
    private val generatedHues: List<Pair<String, Pair<String, String>>> = listOf(
        "jade" to ("Jade" to "يشمي"), "cobalt" to ("Cobalt" to "كوبالت"), "tangerine" to ("Tangerine" to "يوسفي"),
        "lilac" to ("Lilac" to "ليلكي"), "moss" to ("Moss" to "طحلبي"), "cocoa" to ("Cocoa" to "كاكاوي"),
        "azure" to ("Azure" to "لازوردي"), "mustard" to ("Mustard" to "خردلي"), "aubergine" to ("Aubergine" to "بادنجاني"),
        "seafoam" to ("Seafoam" to "رغوي"), "brick" to ("Brick" to "طوبي"), "periwinkle" to ("Periwinkle" to "بنفسجي فاتح"),
        "olive" to ("Olive" to "زيتوني"), "saffron" to ("Saffron" to "زعفراني"), "ice" to ("Ice" to "ثلجي"),
        "mahogany" to ("Mahogany" to "ماهوجني"), "juniper" to ("Juniper" to "عرعري"), "orchid" to ("Orchid" to "أوركيد"),
        "steel_blue" to ("Steel Blue" to "أزرق فولاذي"), "papaya" to ("Papaya" to "بابايا"), "basil" to ("Basil" to "ريحان")
    )

    private fun generated(id: String, en: String, ar: String, hue: Long): ThemeSpec {
        fun shade(f: Double): Long {
            val r = (((hue shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
            val g = (((hue shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
            val b = ((hue and 0xFF) * f).toInt().coerceIn(0, 255)
            return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
        }
        return t(
            id, en, ar, true,
            shade(0.18), shade(0.24), shade(0.30), shade(0.44),
            (0xFF000000L or hue), lighten(hue), lighten(hue), lighten(hue), shade(1.35).coerceBright()
        )
    }

    private fun lighten(c: Long): Long {
        val r = ((c shr 16) and 0xFF); val g = ((c shr 8) and 0xFF); val b = (c and 0xFF)
        fun up(v: Long) = ((v + (255 - v) * 0.45).toLong()).coerceIn(0, 255)
        return (0xFFL shl 24) or (up(r) shl 16) or (up(g) shl 8) or up(b)
    }

    private fun Long.coerceBright(): Long {
        var r = (this shr 16) and 0xFF; var g = (this shr 8) and 0xFF; var b = this and 0xFF
        val minLum = 150
        val lum = (r * 0.299 + g * 0.587 + b * 0.114)
        if (lum < minLum) {
            val f = minLum / lum.coerceAtLeast(1.0)
            r = (r * f).toLong().coerceAtMost(255); g = (g * f).toLong().coerceAtMost(255); b = (b * f).toLong().coerceAtMost(255)
        }
        return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
    }

    private val generatedThemes: List<ThemeSpec> = generatedHues.mapIndexed { i, (id, names) ->
        val hue = listOf(0x2FA37A, 0x1F4FBF, 0xE07A1F, 0x9B6BD6, 0x6B8E23, 0x8D5B3F,
            0x2C86C9, 0xC9A227, 0x5B2C6F, 0x3FA9A0, 0xA8442C, 0x7377D6,
            0x808000, 0xD4A017, 0x6FA8DC, 0x8B3A2E, 0x3E6B5A, 0xB565A8, 0x3D6E8F, 0xF2854A, 0x5A8F3C, 0x2E5E7E,
            0x7A4EAB, 0xC96B4A)[i % 24].toLong()
        generated("tone_$id", names.first, names.second, hue)
    }

    /** The full catalogue: brand first (it is the default), then handcrafted, then generated. */
    val all: List<ThemeSpec> = listOf(brandDark, brandLight) + handcrafted + generatedThemes

    fun byId(id: String?): ThemeSpec = all.firstOrNull { it.id == id } ?: brandDark

    val count: Int get() = all.size
}

/**
 * Colour helpers shared by the Compose layer: contrast-aware text, alpha ramps, chart series.
 * Kept Android-free so the theme rules are unit-testable.
 */
object ThemeEngine {

    fun relativeLuminance(color: Long): Double {
        fun channel(c: Long): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    fun contrastRatio(a: Long, b: Long): Double {
        val la = relativeLuminance(a); val lb = relativeLuminance(b)
        val hi = maxOf(la, lb); val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /**
     * Picks the readable text colour for a background. Candidates include the theme's two text roles
     * plus white and ink, so a filled primary button is always legible (WCAG AA over `primary`).
     */
    fun readableText(bg: Long, spec: ThemeSpec): Long {
        val candidates = listOf(spec.textPrimary, spec.textSecondary, Brand.WHITE, Brand.INK)
        return candidates.maxByOrNull { contrastRatio(bg, it) } ?: spec.textPrimary
    }

    fun withAlpha(color: Long, alpha: Float): Long {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt().toLong()
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    /** Chart series always stay inside the theme (primary, secondary, accent, then ramps). */
    fun series(spec: ThemeSpec, i: Int): Long = when (i % 5) {
        0 -> spec.primary
        1 -> spec.secondary
        2 -> spec.accent
        3 -> withAlpha(spec.secondary, 0.65f)
        else -> withAlpha(spec.primary, 0.45f)
    }

    /**
     * Pushes [color] toward the more readable end until it reaches AA (>= 4.5:1) against [bg].
     * Used by the semantic tokens (R14) so an object-type accent is legible on every theme without
     * changing its hue family — only its lightness moves.
     */
    fun ensureContrast(color: Long, bg: Long, target: Double = 4.5): Long {
        if (contrastRatio(color, bg) >= target) return color
        val lighter = relativeLuminance(bg) < 0.5
        val toward = if (lighter) Brand.WHITE else Brand.INK
        var c = color
        var guard = 0
        while (contrastRatio(c, bg) < target && guard < 40) {
            c = blend(c, toward, 0.10)
            guard++
        }
        return c
    }

    /** Opaque linear mix between two colours (0 => [from], 1 => [to]). */
    fun blend(from: Long, to: Long, amount: Double): Long {
        fun ch(c: Long, shift: Int) = ((c shr shift) and 0xFF).toInt()
        fun mix(a: Int, b: Int) = (a + (b - a) * amount).toInt().coerceIn(0, 255).toLong()
        return (0xFFL shl 24) or (mix(ch(from, 16), ch(to, 16)) shl 16) or
            (mix(ch(from, 8), ch(to, 8)) shl 8) or mix(ch(from, 0), ch(to, 0))
    }

    /** WCAG AA check used by the catalogue test (body text ≥ 4.5:1). */
    fun meetsAa(spec: ThemeSpec): Boolean =
        contrastRatio(spec.background, spec.textPrimary) >= 4.5 &&
            contrastRatio(spec.card, spec.textPrimary) >= 4.5 &&
            contrastRatio(spec.primary, readableText(spec.primary, spec)) >= 3.0
}
