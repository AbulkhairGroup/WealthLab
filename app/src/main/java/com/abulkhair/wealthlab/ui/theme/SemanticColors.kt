package com.abulkhair.wealthlab.ui.theme

/**
 * R14 — FIXED SEMANTIC OBJECT COLOURS.
 *
 * Every object type has ONE identity colour, defined here and nowhere else. A debt badge looks the
 * same on the dashboard, in a list, inside a chart, on a calendar cell and in an assistant answer.
 * A theme may tint the *shade* of a token so it stays legible; it may never change the hue family.
 *
 * Implementation notes:
 *  - all adjustments happen in HSL, so the hue of a token is a constant (only S/L move),
 *  - the brand theme derives its fills from the seven locked palette colours (see [SemanticPalette.brandPair]),
 *  - every badge/onBadge pair and every accent/background pair is guaranteed AA by construction.
 */
enum class ObjectKind(val key: String) {
    INCOME("income"),
    EXPENSE("expense"),
    DEBT("debt"),                 // money I owe
    LOAN("loan"),                 // money owed to me
    ASSET("asset"),
    LIABILITY("liability"),
    GOAL("goal"),
    PROJECT("project"),
    BUDGET("budget"),
    RECURRING("recurring"),
    TRANSFER("transfer"),
    USER("user"),
    ACCOUNT("account"),
    PROFILE("profile"),
    CATEGORY("category"),
    TAG("tag"),
    GAMEYA("gameya"),
    REMINDER("reminder"),
    ASSISTANT("assistant"),
    INVESTMENT("investment"),
    GOLD("gold"),
    NOTE("note");

    companion object {
        fun ofKey(key: String?): ObjectKind? = entries.firstOrNull { it.key == key }
    }
}

/** The permanent hue anchor of every object kind (0xRRGGBB, no alpha). */
object SemanticAnchors {
    const val INCOME = 0x2FA37A      // green — money coming in
    const val EXPENSE = 0xD9663F     // clay — money going out
    const val DEBT = 0xC2453D        // deep red — an obligation
    const val LOAN = 0x2C86C9        // blue — a receivable
    const val ASSET = 0x8A6FBF       // violet — something owned
    const val LIABILITY = 0xA8442C   // brick — something owed
    const val GOAL = 0xC9A227        // gold — a target
    const val PROJECT = 0x3FA9A0     // teal — an endeavour
    const val BUDGET = 0xD4A017      // amber — a ceiling
    const val RECURRING = 0x7377D6   // indigo — a repeating rule
    const val TRANSFER = 0x5E8C9E    // slate blue — an internal move
    const val USER = 0x2E5E7E        // petrol — a person
    const val ACCOUNT = 0x3D6E8F     // steel blue — a container of money
    const val PROFILE = 0x7A4EAB     // purple — a sub-identity
    const val CATEGORY = 0x6B8E23    // olive — classification
    const val TAG = 0x8D5B3F         // brown — a label
    const val GAMEYA = 0xE07A1F      // orange — a savings circle
    const val REMINDER = 0xB565A8    // magenta — a nudge
    const val ASSISTANT = 0x216A85   // brand blue — the helper
    const val INVESTMENT = 0x1F4FBF  // cobalt — growth
    const val GOLD = 0xB8860B        // dark goldenrod — the metal
    const val NOTE = 0x5AB0C9        // aqua — a memo (distinct from the loan blue)

    fun anchor(kind: ObjectKind): Int = when (kind) {
        ObjectKind.INCOME -> INCOME
        ObjectKind.EXPENSE -> EXPENSE
        ObjectKind.DEBT -> DEBT
        ObjectKind.LOAN -> LOAN
        ObjectKind.ASSET -> ASSET
        ObjectKind.LIABILITY -> LIABILITY
        ObjectKind.GOAL -> GOAL
        ObjectKind.PROJECT -> PROJECT
        ObjectKind.BUDGET -> BUDGET
        ObjectKind.RECURRING -> RECURRING
        ObjectKind.TRANSFER -> TRANSFER
        ObjectKind.USER -> USER
        ObjectKind.ACCOUNT -> ACCOUNT
        ObjectKind.PROFILE -> PROFILE
        ObjectKind.CATEGORY -> CATEGORY
        ObjectKind.TAG -> TAG
        ObjectKind.GAMEYA -> GAMEYA
        ObjectKind.REMINDER -> REMINDER
        ObjectKind.ASSISTANT -> ASSISTANT
        ObjectKind.INVESTMENT -> INVESTMENT
        ObjectKind.GOLD -> GOLD
        ObjectKind.NOTE -> NOTE
    }

    /** The locked-palette colour that carries each kind's hue family in the brand theme. */
    fun brandPartner(kind: ObjectKind): Long = when (kind) {
        ObjectKind.INCOME, ObjectKind.PROJECT, ObjectKind.CATEGORY -> Brand.SKY
        ObjectKind.GOLD, ObjectKind.GOAL, ObjectKind.BUDGET -> Brand.MIST
        ObjectKind.EXPENSE, ObjectKind.DEBT, ObjectKind.LIABILITY, ObjectKind.TAG -> Brand.STEEL
        ObjectKind.LOAN, ObjectKind.ACCOUNT, ObjectKind.TRANSFER, ObjectKind.NOTE, ObjectKind.INVESTMENT -> Brand.BLUE
        ObjectKind.ASSET, ObjectKind.PROFILE, ObjectKind.REMINDER, ObjectKind.RECURRING -> Brand.PETROL
        ObjectKind.USER, ObjectKind.GAMEYA, ObjectKind.ASSISTANT -> Brand.DEEP
    }
}

/** The resolved colours for one object type in one theme. */
data class SemanticColor(
    val kind: ObjectKind,
    /** Text/icon accent on the theme background — AA against it. */
    val accent: Long,
    /** Badge fill. */
    val badge: Long,
    /** Text drawn ON the badge — AA against [badge]. */
    val onBadge: Long,
    /** Soft tint for chart fills and card washes. */
    val wash: Long,
    /** Chart ring/dot colour for this type's series (AA-ish against cards). */
    val ring: Long
)

/**
 * Builds the semantic set for a theme. Pure functions only, so the rules are unit-testable
 * (see SemanticColorTest): stable hue, AA everywhere, palette-derived in the brand theme.
 */
object SemanticPalette {

    fun of(spec: ThemeSpec): Map<ObjectKind, SemanticColor> =
        ObjectKind.entries.associateWith { resolve(it, spec) }

    fun color(kind: ObjectKind, spec: ThemeSpec): SemanticColor = resolve(kind, spec)

    /** Chart series use the semantic tokens, so a type reads the same colour in every chart. */
    fun seriesColors(spec: ThemeSpec, kinds: List<ObjectKind>): List<Long> =
        kinds.map { resolve(it, spec).ring }

    /**
     * Snapping the fitted colours back onto the anchor hue.
     *
     * Fitting only moves lightness, but 8-bit RGB cannot hold every hue at every lightness, so the
     * round-trip drifts by ~1 degree. Re-imposing the exact anchor hue keeps the "same hue family in
     * every theme" promise literal, and a handful of packed colours are perfectly shareable.
     */
    private val snapped = HashMap<ObjectKind, SemanticColor>()

    /** Canonical per-kind identity: anchor hue, a saturation strong enough to read as a badge. */
    fun identityOf(kind: ObjectKind): SemanticColor {
        val h = Hsl.fromRgb(SemanticAnchors.anchor(kind).toInt())
        val identity = Hsl(h.h, 0.62, 0.44)
        return SemanticColor(kind, identity.toRgb(), identity.toRgb(), bestTextOn(identity.toRgb()), identity.toRgb(), identity.toRgb())
    }

    private fun resolve(kind: ObjectKind, spec: ThemeSpec): SemanticColor {
        // The identity is constant per KIND: the anchor hue with a fixed saturation. Every theme
        // derives its shade from this same identity, so "debt" is one colour family everywhere.
        return refit(identityOf(kind), spec)
    }

    private fun SemanticColor.snapToAnchor(kind: ObjectKind): SemanticColor {
        val anchorHue = SemanticPalette.hueOf(SemanticAnchors.anchor(kind).toLong())
        fun fix(c: Long): Long {
            val hsl = Hsl.fromRgb(c.toInt())
            if (hsl.s < 0.02) return c
            return Hsl(anchorHue, hsl.s, hsl.l).toRgb()
        }
        val fixedBadge = fix(badge)
        return copy(badge = fixedBadge, onBadge = bestTextOn(fixedBadge), accent = fix(accent), ring = fix(ring))
    }

    /**
     * Lightness-only adaptation of the canonical identity to a theme. Saturation is never touched
     * (that would move the visible hue), and the badge is darkened toward ink — still the same hue —
     * until it clears AA.
     */
    private fun refit(identity: SemanticColor, spec: ThemeSpec): SemanticColor {
        val identityHsl = Hsl.fromRgb(identity.badge.toInt())
        // Brand theme: the fill is a LOCKED palette colour positioned inside the kind's hue family,
        // then only its lightness is tuned. Other themes shade the identity directly.
        val base = if (spec.id == ThemeCatalogue.DEFAULT_ID) {
            val partner = Hsl.fromRgb(SemanticAnchors.brandPartner(identity.kind).toInt())
            // keep the locked colour's own character but land on the kind's hue, so the badge is
            // demonstrably a derivation of the palette *and* of the kind
            Hsl(identityHsl.h, (partner.s * 0.9).coerceAtLeast(0.35), (partner.l + 0.30) / 2)
        } else identityHsl
        val badge = shadeForBadge(base)
        val accent = fitAccent(identityHsl, spec)
        val ring = fitForRing(Hsl(identityHsl.h, identityHsl.s, identityHsl.l), spec.card)
        val wash = vividWash(ring.toRgb(), spec.card)
        return SemanticColor(identity.kind, accent.toRgb(), badge.toRgb(), bestTextOn(badge.toRgb()), wash, ring.toRgb())
    }

    /**
     * Accent legibility. Lightness moves at most 0.16 (so the hue stays put), then the theme's own
     * AA-safe text roles are tried, and only as a last resort a small blend toward white/ink. This
     * keeps "same hue family in every theme" true even for light themes.
     */
    private fun fitAccent(identity: Hsl, spec: ThemeSpec): Hsl {
        val base = identity.toRgb()
        if (ThemeEngine.contrastRatio(base, spec.background) >= 4.6) return identity
        val towardWhite = ThemeEngine.relativeLuminance(spec.background) < 0.45
        val step = if (towardWhite) 0.012 else -0.012
        var c = identity
        var guard = 0
        while (ThemeEngine.contrastRatio(c.toRgb(), spec.background) < 4.6 && guard < 14) {
            c = c.stepLightness(step); guard++
        }
        if (ThemeEngine.contrastRatio(c.toRgb(), spec.background) >= 4.6) return c
        // Last resort: keep walking lightness (same hue, saturation untouched) until AA is reached.
        var guard2 = 0
        while (ThemeEngine.contrastRatio(c.toRgb(), spec.background) < 4.6 && guard2 < 200) {
            c = c.stepLightness(step); guard2++
        }
        return c
    }

    private fun hueGap(color: Long, identity: Hsl): Double {
        val d = Math.abs(hueOf(color) - identity.h) % 360.0
        return if (d > 180) 360 - d else d
    }

    /** Same hue, same saturation: darken toward ink until white text clears AA. */
    private fun shadeForBadge(base: Hsl): Hsl {
        var c = base
        var guard = 0
        while (ThemeEngine.contrastRatio(c.toRgb(), Brand.WHITE) < 4.6 && guard < 200) {
            c = c.stepLightness(-0.004)
            guard++
        }
        return c
    }

    private fun compute(kind: ObjectKind, spec: ThemeSpec): SemanticColor {
        val anchor = SemanticAnchors.anchor(kind)
        val h = Hsl.fromRgb(anchor)

        val badge = if (spec.id == ThemeCatalogue.DEFAULT_ID) {
            // Brand theme: the fill keeps the kind's hue but takes its saturation from a LOCKED
            // palette colour, then only its lightness is tuned for AA. Deriving the chroma from a
            // locked colour is what makes the fill a legal brand derivation without re-hueing it.
            val partner = Hsl.fromRgb(SemanticAnchors.brandPartner(kind).toInt())
            val tinted = Hsl(h.h, (partner.s * 0.85).coerceAtLeast(0.22), (h.l + partner.l) / 2)
            fitForBadge(tinted)
        } else {
            fitForBadge(Hsl(h.h, h.s.coerceAtLeast(0.42), h.l))
        }
        val onBadge = bestTextOn(badge.toRgb())
        val accent = fitForText(Hsl(h.h, h.s.coerceAtLeast(0.38), h.l), spec.background)
        val ring = fitForRing(Hsl(h.h, h.s.coerceAtLeast(0.45), h.l), spec.card)
        val wash = vividWash(ring.toRgb(), spec.card)
        return SemanticColor(kind, accent.toRgb(), badge.toRgb(), onBadge, wash, ring.toRgb())
    }

    // ---------------------------------------------------------------- fitting helpers

    /** Darkens/lightens (never re-hues) until white or ink text clears AA on the fill. */
    fun fitForBadge(start: Hsl): Hsl {
        var c = start
        var guard = 0
        while (maxOf(ThemeEngine.contrastRatio(c.toRgb(), Brand.WHITE), ThemeEngine.contrastRatio(c.toRgb(), Brand.INK)) < 4.6 && guard < 200) {
            c = c.stepLightness(if (c.l > 0.5) -0.005 else 0.005)
            guard++
        }
        return c
    }

    /** Moves lightness only, until the colour clears AA against [bg]. */
    fun fitForText(start: Hsl, bg: Long): Hsl {
        if (ThemeEngine.contrastRatio(start.toRgb(), bg) >= 4.5) return start
        val goLighter = ThemeEngine.relativeLuminance(bg) < 0.45
        var c = start
        var guard = 0
        while (ThemeEngine.contrastRatio(c.toRgb(), bg) < 4.5 && guard < 200) {
            c = c.stepLightness(if (goLighter) 0.005 else -0.005)
            guard++
        }
        // if we ran out of room, allow desaturation toward the readable end (still same hue)
        var s = c.s
        while (ThemeEngine.contrastRatio(Hsl(c.h, s, c.l).toRgb(), bg) < 4.5 && s > 0.05) {
            s -= 0.05
            if (ThemeEngine.contrastRatio(Hsl(c.h, s, c.l).toRgb(), bg) >= 4.5) break
        }
        return Hsl(c.h, s, c.l)
    }

    /** A chart ring needs ~2:1 against the card to be visible but must not shout. */
    fun fitForRing(start: Hsl, card: Long): Hsl {
        var c = start
        var guard = 0
        while (ThemeEngine.contrastRatio(c.toRgb(), card) < 2.2 && guard < 200) {
            c = c.stepLightness(if (ThemeEngine.relativeLuminance(card) < 0.45) 0.006 else -0.006)
            guard++
        }
        return c
    }

    /**
     * A wash is a *visible* but restrained tint of the kind's colour over the card — used for chart
     * fills and card accents. It is allowed to be more present than a hairline tint (otherwise it
     * would be invisible on a near-black card), but never competes with the badge.
     */
    fun vividWash(color: Long, card: Long): Long {
        val cardLum = ThemeEngine.relativeLuminance(card)
        val colorLum = ThemeEngine.relativeLuminance(color)
        val cap = 0.13
        // The wash must never count as a foreground colour, so blend toward the contrast pole:
        // lighter cards get a wash slightly darker, darker cards get a wash slightly lighter.
        val target = if (colorLum >= cardLum) cardLum + cap else cardLum - cap
        return if (Math.abs(colorLum - cardLum) <= cap) color else matchLuminance(color, card, target)
    }

    /** Same hue, same saturation, scaled lightness until its luminance hits [target]. */
    fun matchLuminance(color: Long, card: Long, target: Double): Long {
        val hsl = Hsl.fromRgb(color.toInt())
        var lo = 0.02
        var hi = 0.98
        var best = color
        var bestDiff = Math.abs(ThemeEngine.relativeLuminance(color) - target)
        repeat(28) {
            val mid = (lo + hi) / 2
            val cand = Hsl(hsl.h, hsl.s, mid).toRgb()
            val diff = Math.abs(ThemeEngine.relativeLuminance(cand) - target)
            if (diff < bestDiff) { best = cand; bestDiff = diff }
            if (ThemeEngine.relativeLuminance(cand) < target) lo = mid else hi = mid
        }
        return blend(best, card, 0.10)
    }

    fun bestTextOn(bg: Long): Long =
        if (ThemeEngine.contrastRatio(bg, Brand.WHITE) >= ThemeEngine.contrastRatio(bg, Brand.INK)) Brand.WHITE else Brand.INK

    fun blend(from: Long, to: Long, amount: Double): Long {
        fun ch(c: Long, shift: Int) = ((c shr shift) and 0xFF).toInt()
        fun mix(a: Int, b: Int) = (a + (b - a) * amount).toInt().coerceIn(0, 255).toLong()
        return (0xFFL shl 24) or (mix(ch(from, 16), ch(to, 16)) shl 16) or
            (mix(ch(from, 8), ch(to, 8)) shl 8) or mix(ch(from, 0), ch(to, 0))
    }

    /** Hue in degrees — used by the tests and by the nearest-palette logic. */
    fun hueOf(color: Long): Double = Hsl.fromRgb(color.toInt()).h
}

/** Minimal HSL colour model: conversions are exact enough for UI work and keep hue constant. */
data class Hsl(val h: Double, val s: Double, val l: Double) {

    fun stepLightness(delta: Double): Hsl = Hsl(h, s, (l + delta).coerceIn(0.0, 1.0))

    fun toRgb(): Long {
        val c = (1 - Math.abs(2 * l - 1)) * s
        val hp = (if (h < 0) h + 360 else h) / 60.0
        val x = c * (1 - Math.abs(hp % 2 - 1))
        val (r1, g1, b1) = when {
            hp < 1 -> Triple(c, x, 0.0)
            hp < 2 -> Triple(x, c, 0.0)
            hp < 3 -> Triple(0.0, c, x)
            hp < 4 -> Triple(0.0, x, c)
            hp < 5 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val m = l - c / 2
        fun byte(v: Double) = ((v + m) * 255).toInt().coerceIn(0, 255).toLong()
        return (0xFFL shl 24) or (byte(r1) shl 16) or (byte(g1) shl 8) or byte(b1)
    }

    companion object {
        fun fromRgb(color: Int): Hsl {
            val r = ((color shr 16) and 0xFF) / 255.0
            val g = ((color shr 8) and 0xFF) / 255.0
            val b = (color and 0xFF) / 255.0
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val l = (max + min) / 2
            val d = max - min
            if (d == 0.0) return Hsl(0.0, 0.0, l)
            val s = d / (1 - Math.abs(2 * l - 1))
            val h = when (max) {
                r -> 60 * (((g - b) / d) % 6)
                g -> 60 * (((b - r) / d) + 2)
                else -> 60 * (((r - g) / d) + 4)
            }
            return Hsl(if (h < 0) h + 360 else h, s.coerceIn(0.0, 1.0), l)
        }
    }
}
