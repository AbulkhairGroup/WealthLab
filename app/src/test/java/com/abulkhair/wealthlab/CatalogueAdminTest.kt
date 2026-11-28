package com.abulkhair.wealthlab

import com.abulkhair.wealthlab.domain.engine.InMemoryAccountingStore
import com.abulkhair.wealthlab.domain.model.Category
import com.abulkhair.wealthlab.domain.model.AliasRule
import com.abulkhair.wealthlab.domain.model.ExchangeRate
import com.abulkhair.wealthlab.domain.model.NO_ID
import com.abulkhair.wealthlab.domain.model.Profile
import com.abulkhair.wealthlab.domain.model.Tag
import com.abulkhair.wealthlab.domain.model.User
import org.junit.Assert
import org.junit.Test
import java.math.BigDecimal

/**
 * M20 — Settings owns full CRUD for tags, learned labels and exchange rates.
 *
 * What is asserted here is the part a UI cannot fake: deletes really remove the row (so a deleted tag
 * stops being offered), a delete in one profile cannot touch another profile's row (F7), and editing a
 * rate replaces the number while keeping the row identity so an as-of lookup still resolves it.
 */
class CatalogueAdminTest {

    @Test
    fun tagsAreScopedToTheirProfileAndReallyDeleted() {
        val store = InMemoryAccountingStore()
        val uid = store.insertUser(User(name = "Ahmed", avatarColor = 0xFF65A7C2))
        val a = store.insertProfile(Profile(userId = uid, name = "Home", color = 0xFF65A7C2))
        val b = store.insertProfile(Profile(userId = uid, name = "Work", color = 0xFF65A7C2))

        val travel = store.insertTag(Tag(profileId = a, name = "سفر"))
        val work = store.insertTag(Tag(profileId = b, name = "شغل"))

        Assert.assertEquals(1, store.tags(a).size)
        Assert.assertEquals(1, store.tags(b).size)

        store.deleteTag(travel)
        Assert.assertTrue("deleted tag is gone", store.tags(a).isEmpty())
        Assert.assertEquals("other profile untouched", 1, store.tags(b).size)

        // deleting something that no longer exists is a no-op, never a crash
        store.deleteTag(travel)
        store.deleteTag(NO_ID)
        Assert.assertEquals(1, store.tags(b).size)
        Assert.assertEquals(work, store.tags(b).first().id)
    }

    @Test
    fun renamingATagKeepsItsIdentity() {
        val store = InMemoryAccountingStore()
        val uid = store.insertUser(User(name = "Mona", avatarColor = 0xFF65A7C2))
        val pid = store.insertProfile(Profile(userId = uid, name = "Home", color = 0xFF65A7C2))
        val id = store.insertTag(Tag(profileId = pid, name = "travel"))

        store.updateTag(Tag(id = id, profileId = pid, name = "سفر"))

        val rows = store.tags(pid)
        Assert.assertEquals(1, rows.size)
        Assert.assertEquals(id, rows.first().id)
        Assert.assertEquals("سفر", rows.first().name)
    }

    @Test
    fun rateEditReplacesTheNumberWithoutDuplicatingTheRow() {
        val store = InMemoryAccountingStore()
        val uid = store.insertUser(User(name = "Sara", avatarColor = 0xFF65A7C2))
        val pid = store.insertProfile(Profile(userId = uid, name = "Home", color = 0xFF65A7C2))
        val id = store.insertExchangeRate(
            ExchangeRate(profileId = pid, fromCode = "USD", toCode = "EGP", rate = BigDecimal("48.5"), updatedAt = 1_700_000_000_000L)
        )

        store.updateExchangeRate(
            ExchangeRate(id = id, profileId = pid, fromCode = "USD", toCode = "EGP",
                rate = BigDecimal("50.25"), updatedAt = 1_800_000_000_000L)
        )

        val rows = store.exchangeRates(pid)
        Assert.assertEquals(1, rows.size)
        Assert.assertEquals(0, BigDecimal("50.25").compareTo(rows.first().rate))
        Assert.assertEquals("update timestamp is kept for as-of conversion", 1_800_000_000_000L, rows.first().updatedAt)

        store.deleteExchangeRate(id)
        Assert.assertTrue("deleted rate stops being offered", store.exchangeRates(pid).isEmpty())
    }

    @Test
    fun forgettingALearnedLabelStopsItFromBeingApplied() {
        val store = InMemoryAccountingStore()
        val uid = store.insertUser(User(name = "Yara", avatarColor = 0xFF65A7C2))
        val pid = store.insertProfile(Profile(userId = uid, name = "Home", color = 0xFF65A7C2))
        val cat = store.insertCategory(Category(profileId = pid, name = "مواصلات", nameAr = "مواصلات"))
        val id = store.insertAlias(AliasRule(profileId = pid, phrase = "تاكسي", categoryId = cat, hits = 3))

        Assert.assertEquals(1, store.aliases(pid).size)
        store.deleteAlias(id)
        Assert.assertTrue("forgotten label is gone", store.aliases(pid).isEmpty())
        // the category it pointed at is NOT deleted by forgetting the label
        Assert.assertEquals(1, store.categories(pid).size)
    }
}
