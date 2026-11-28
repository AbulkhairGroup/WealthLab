package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.domain.model.*

/**
 * The default category tree seeded into every new profile (Section 6 expense/income mains, M4).
 * Names are display names; `key` is stable so rules/reports/assistant can find a category by meaning
 * and not by a translated string. Arabic names come from Strings (seed_* keys) in the UI layer.
 */
object SeedCatalogue {

    data class Def(val key: String, val name: String, val ar: String, val kind: CategoryKind, val color: Long, val icon: String, val subs: List<Pair<String, String>> = emptyList(), val parentKey: String? = null)

    /** [ar] for a subcategory; pair = (name, arabic) */
    val mains: List<Def> = listOf(
        Def("seed_health", "Health Care", "رعاية صحية", CategoryKind.EXPENSE, 0xFF216A85, "health", listOf("Doctor" to "دكتور", "Pharmacy" to "صيدلية", "Dentist" to "أسنان")),
        Def("seed_cosmetics", "Cosmetics", "مستحضرات تجميل", CategoryKind.EXPENSE, 0xFF65A7C2, "sparkle", listOf("Skincare" to "عناية بالبشرة", "Haircut" to "حلاقة")),
        Def("seed_food", "Food & Drink", "أكل وشرب", CategoryKind.EXPENSE, 0xFF093F52, "food", listOf("Groceries" to "بقالة", "Vegetables" to "خضروات", "Meat & Chicken" to "لحمة وفراخ", "Restaurants" to "مطاعم", "Coffee" to "قهوة")),
        Def("seed_fun", "Entertainment & Games", "ترفيه وألعاب", CategoryKind.EXPENSE, 0xFF063442, "fun", listOf("Cinema" to "سينما", "Subscriptions" to "اشتراكات")),
        Def("seed_transport", "Transport", "مواصلات", CategoryKind.EXPENSE, 0xFF042933, "transport", listOf("Fuel" to "بنزين", "Taxi / Uber" to "تاكسي", "Metro" to "مترو", "Car service" to "صيانة عربية")),
        Def("seed_projects", "Projects", "مشاريع", CategoryKind.EXPENSE, 0xFF216A85, "briefcase", listOf("Materials" to "مستلزمات", "Labour" to "عمالة")),
        Def("seed_goals", "Goals", "أهداف", CategoryKind.EXPENSE, 0xFF65A7C2, "target"),
        Def("seed_debt", "Debt repayment", "سداد الديون", CategoryKind.EXPENSE, 0xFF021D24, "debt"),
        Def("seed_rent", "Rent", "إيجار", CategoryKind.EXPENSE, 0xFF093F52, "home"),
        Def("seed_bills", "Bills & utilities", "فواتير ومرافق", CategoryKind.EXPENSE, 0xFF063442, "bolt", listOf("Electricity" to "كهربا", "Water" to "مياه", "Gas" to "غاز", "Internet" to "إنترنت", "Mobile" to "موبايل")),
        Def("seed_education", "Education", "تعليم", CategoryKind.EXPENSE, 0xFF216A85, "book", listOf("School fees" to "مصاريف مدرسة", "Books" to "كتب", "Courses" to "كورسات")),
        Def("seed_family", "Family & social", "عائلة ومناسبات", CategoryKind.EXPENSE, 0xFF65A7C2, "family", listOf("Weddings" to "أفراح", "Gifts" to "هدايا", "Charity" to "صدقة")),
        Def("seed_savings", "Savings & goals", "توفير وأهداف", CategoryKind.EXPENSE, 0xFF093F52, "vault"),
        Def("seed_other_expense", "Other expenses", "مصروفات أخرى", CategoryKind.EXPENSE, 0xFF042933, "dots"),
        // income side
        Def("seed_salary", "Salary", "مرتب", CategoryKind.INCOME, 0xFF65A7C2, "wallet"),
        Def("seed_freelance", "Freelance / side work", "شغل حر", CategoryKind.INCOME, 0xFF216A85, "briefcase"),
        Def("seed_loans_in", "Loans received", "قروض مستلمة", CategoryKind.INCOME, 0xFF021D24, "debt"),
        Def("seed_asset_sale", "Asset sale proceeds", "حصيلة بيع أصول", CategoryKind.INCOME, 0xFF093F52, "sell"),
        Def("seed_other_income", "Other income", "إيرادات أخرى", CategoryKind.INCOME, 0xFF65A7C2, "dots")
    )

    /** Seeds the tree for [profileId]; returns created main categories keyed by seed key. */
    fun seed(store: AccountingStore, profileId: Id): Map<String, Category> {
        val created = linkedMapOf<String, Category>()
        var order = 0
        mains.forEach { d ->
            val mainId = store.insertCategory(
                Category(profileId = profileId, name = d.name, nameAr = d.ar, kind = d.kind, iconKey = d.icon,
                    color = d.color, sortOrder = order++, parentId = null, key = d.key)
            )
            created[d.key] = store.category(mainId)!!
            d.subs.forEachIndexed { i, (name, ar) ->
                val subId = store.insertCategory(
                    Category(profileId = profileId, parentId = mainId, name = name, nameAr = ar, kind = d.kind,
                        iconKey = d.icon, color = d.color, sortOrder = i, key = "${d.key}_sub_$i")
                )
                created["${d.key}_sub_$i"] = store.category(subId)!!
            }
        }
        return created
    }

    fun subKey(mainKey: String, index: Int): String = "${mainKey}_sub_$index"
    fun subKeyName(mainKey: String, name: String): String =
        mains.firstOrNull { it.key == mainKey }?.subs?.indexOfFirst { it.first == name }?.takeIf { it >= 0 }?.let { subKey(mainKey, it) } ?: mainKey

    /** Tags seeded per profile (free tags are user data, but a beginner benefits from starters). */
    val starterTags = listOf("work", "family", "urgent", "monthly", "cash")
}
