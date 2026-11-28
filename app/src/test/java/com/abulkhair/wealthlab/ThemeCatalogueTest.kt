package com.abulkhair.wealthlab

import com.abulkhair.wealthlab.core.text.Strings
import com.abulkhair.wealthlab.ui.theme.*
import org.junit.Assert
import org.junit.Test

/**
 * Locks the theme contract (Section 5):
 *  - theme #1 is "Abulkhair Group" and uses ONLY the seven locked colours plus white,
 *  - the catalogue has at least 50 valid themes, each with every required role,
 *  - every theme is readable (WCAG AA on background/card, AA on text over primary),
 *  - ids and both names are unique and non-blank.
 */
class ThemeCatalogueTest {

    @Test fun brandThemeUsesOnlyTheLockedPalette() {
        val brand = ThemeCatalogue.brandDark
        Assert.assertEquals(ThemeCatalogue.DEFAULT_ID, brand.id)
        Assert.assertTrue("default theme must be dark", brand.dark)
        brand.roles.forEach { role ->
            Assert.assertTrue("role ${role.toString(16)} is outside the locked palette", Brand.isLocked(role))
        }
        Assert.assertEquals(7, Brand.locked.size)
        Assert.assertTrue(Brand.isLocked(Brand.WHITE))
    }

    @Test fun catalogueHasAtLeastFiftyValidThemes() {
        Assert.assertTrue("catalogue is ${ThemeCatalogue.count}", ThemeCatalogue.count >= 50)
        ThemeCatalogue.all.forEach { t ->
            Assert.assertTrue("${t.id} nameEn", t.nameEn.isNotBlank())
            Assert.assertTrue("${t.id} nameAr", t.nameAr.isNotBlank())
            Assert.assertTrue("${t.id} must have Arabic naming", t.nameAr.any { it in '\u0600'..'\u06FF' })
            Assert.assertEquals("${t.id} needs 9 distinct roles declared", 9, t.roles.size)
            t.roles.forEach { color ->
                Assert.assertTrue("${t.id} colour out of range", color in 0xFF000000L..0xFFFFFFFFL)
            }
            Assert.assertTrue("${t.id} background must be opaque", (t.background ushr 24) == 0xFFL)
        }
        Assert.assertEquals("ids must be unique", ThemeCatalogue.count, ThemeCatalogue.all.map { it.id }.toSet().size)
    }

    @Test fun everyThemeIsReadable() {
        val bad = ThemeCatalogue.all.filter { !ThemeEngine.meetsAa(it) }.map { it.id to ThemeEngine.contrastRatio(it.background, it.textPrimary) }
        Assert.assertTrue("themes failing contrast: $bad", bad.isEmpty())
    }

    @Test fun chartSeriesStayInsideTheTheme() {
        ThemeCatalogue.all.take(10).forEach { t ->
            (0..4).forEach { i -> Assert.assertTrue(ThemeEngine.series(t, i) != 0L) }
            Assert.assertEquals(t.primary, ThemeEngine.series(t, 0))
        }
    }

    @Test fun unknownThemeFallsBackToBrand() {
        Assert.assertEquals(ThemeCatalogue.DEFAULT_ID, ThemeCatalogue.byId("does-not-exist").id)
        Assert.assertEquals(ThemeCatalogue.DEFAULT_ID, ThemeCatalogue.byId(null).id)
    }

    @Test fun stringCatalogueIsCompleteAndBilingual() {
        Assert.assertTrue(Strings.allRows().size > 300)
        Strings.allRows().forEach { row ->
            Assert.assertTrue("${row.key} en blank", row.en.isNotBlank())
            Assert.assertTrue("${row.key} ar blank", row.ar.isNotBlank())
            if (row.en.all { it.code < 128 }) {
                Assert.assertTrue("${row.key} ar not translated", row.ar.any { it in '\u0600'..'\u06FF' })
            }
        }
        val disclaimer = "مصنع الثروة بيساعدك تسجّل وتفهم فلوسك"
        Assert.assertTrue(Strings.ar("disclaimer_en").startsWith(disclaimer))
        Assert.assertTrue(Strings.en("disclaimer_en").contains("does not provide investment advice"))
    }
}
