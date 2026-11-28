package com.abulkhair.wealthlab.domain.assistant

import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.domain.engine.AccountingStore
import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal

/**
 * M21 Quick Entry / F9. A bilingual, rule-based parser: no internet, no model.
 *
 * «دخلي 500 جنيه من الشغل في العيادة»  → INCOME  500 EGP + income category + tags
 * «صرفت 50 جنيه خضروات»               → EXPENSE  50 EGP + Food & Drink > Vegetables + tags
 *
 * The result is always a DRAFT shown in an editable confirmation card; nothing is saved here.
 * Corrections are remembered as [AliasRule]s so the next similar sentence parses correctly (F9).
 */
object QuickEntry {

    private val expenseVerbs = listOf(
        "صرفت", "صرف", "دفعت", "اشتريت", "شريت", "خرجت", "مصروف", "فاتوره", "حولت",
        "spent", "spend", "paid", "pay", "bought", "buy", "expense", "cost"
    )
    private val incomeVerbs = listOf(
        "دخلي", "دخل", "قبضت", "قبض", "اتقبض", "كسبت", "استلمت", "مرتب", "راتب", "ايراد", "جالي",
        "income", "earned", "earn", "received", "salary", "got paid", "revenue"
    )
    private val transferVerbs = listOf("حولت", "تحويل", "نقلت", "transferred", "transfer", "moved")
    private val goldWords = listOf("دهب", "ذهب", "سبيكه", "سبيكة", "جنيه دهب", "عيار", "جرام دهب", "gold", "bar", "karat")
    private val borrowWords = listOf("استلفت", "قرض", "سلفت من", "borrowed", "loan from")
    private val lendWords = listOf("سلفت", "اديت سلفه", "lent", "lent to")
    private val repayWords = listOf("سددت", "سدّد", "قسط", "سداد دين", "repayment", "installment")
    private val goalWords = listOf("هدف", "للهدف", "توفير", "حجزت", "goal", "saving for", "allocate")

    private val currencyWords: Map<String, String> = mapOf(
        "جنيه" to "EGP", "ج.م" to "EGP", "جنية" to "EGP", "egp" to "EGP", "le" to "EGP",
        "دولار" to "USD", "usd" to "USD", "dollar" to "USD",
        "يورو" to "EUR", "eur" to "EUR", "euro" to "EUR",
        "ريال" to "SAR", "sar" to "SAR", "درهم" to "AED", "aed" to "AED", "دينار" to "KWD", "kwd" to "KWD",
        "ج.س" to "SDG", "sde" to "SDG"
    )

    /** Subcategory/merchant vocabulary: maps a phrase to (main seed key, sub index, extra tags). */
    private data class Vocab(val words: List<String>, val mainKey: String, val subIndex: Int?, val tags: List<String>)

    private val vocabulary: List<Vocab> = listOf(
        Vocab(listOf("خضروات", "خضار", "vegetables", "veg", "vegtable"), "seed_food", 1, listOf("vegetables", "food")),
        Vocab(listOf("بقاله", "بقالة", "سوبر ماركت", "groceries", "grocery", "supermarket"), "seed_food", 0, listOf("food")),
        Vocab(listOf("اكل", "أكل", "طعام", "food", "eating"), "seed_food", null, listOf("food")),
        Vocab(listOf("لحمه", "لحمة", "فراخ", "meat", "chicken", "beef"), "seed_food", 2, listOf("food")),
        Vocab(listOf("مطعم", "مطاعم", "اكل بره", "restaurant", "dinner", "lunch"), "seed_food", 3, listOf("food")),
        Vocab(listOf("قهوه", "قهوة", "كافيه", "coffee", "cafe"), "seed_food", 4, listOf("food")),
        Vocab(listOf("بنزين", "وقود", "fuel", "petrol", "gas station"), "seed_transport", 0, listOf("transport")),
        Vocab(listOf("تاكسي", "اوبر", "أوبر", "taxi", "uber", "careem"), "seed_transport", 1, listOf("transport")),
        Vocab(listOf("مترو", "اتوبيس", "metro", "bus"), "seed_transport", 2, listOf("transport")),
        Vocab(listOf("صيانه عربيه", "صيانة", "car service", "mechanic"), "seed_transport", 3, listOf("transport")),
        Vocab(listOf("كهربا", "كهرباء", "electricity"), "seed_bills", 0, listOf("bills")),
        Vocab(listOf("مايه", "مياه", "water"), "seed_bills", 1, listOf("bills")),
        Vocab(listOf("غاز", "gas bill", "butane"), "seed_bills", 2, listOf("bills")),
        Vocab(listOf("انترنت", "internet", "wifi", "dsl"), "seed_bills", 3, listOf("bills")),
        Vocab(listOf("موبايل", "رصيد", "mobile", "phone bill"), "seed_bills", 4, listOf("bills")),
        Vocab(listOf("ايجار", "إيجار", "rent"), "seed_rent", null, listOf("monthly")),
        Vocab(listOf("دكتور", "طبيب", "عياده", "doctor", "clinic"), "seed_health", 0, listOf("health")),
        Vocab(listOf("صيدليه", "دوا", "pharmacy", "medicine"), "seed_health", 1, listOf("health")),
        Vocab(listOf("اسنان", "dentist"), "seed_health", 2, listOf("health")),
        Vocab(listOf("حلاق", "كوافير", "haircut", "barber"), "seed_cosmetics", 1, listOf("personal")),
        Vocab(listOf("سينما", "cinema", "movie"), "seed_fun", 0, listOf("fun")),
        Vocab(listOf("اشتراك", "نتفليكس", "subscription", "netflix", "spotify"), "seed_fun", 1, listOf("subscription")),
        Vocab(listOf("مدرسه", "مصاريف مدرسه", "school", "tuition"), "seed_education", 0, listOf("family")),
        Vocab(listOf("كتب", "كتاب", "books", "book"), "seed_education", 1, listOf("education")),
        Vocab(listOf("كورس", "course"), "seed_education", 2, listOf("education")),
        Vocab(listOf("فرح", "جواز", "wedding"), "seed_family", 0, listOf("family")),
        Vocab(listOf("هديه", "هدية", "gift"), "seed_family", 1, listOf("family")),
        Vocab(listOf("صدقه", "صدقة", "charity", "sadaqa"), "seed_family", 2, listOf("family"))
    )

    private val incomeVocab: List<Vocab> = listOf(
        Vocab(listOf("شغل", "العياده", "عياده", "ورديه", "shift", "clinic", "work"), "seed_freelance", null, listOf("work")),
        Vocab(listOf("مرتب", "راتب", "salary", "payroll", "wage"), "seed_salary", null, listOf("work")),
        Vocab(listOf("فريلانس", "شغل حر", "freelance", "gig", "project work"), "seed_freelance", null, listOf("work")),
        Vocab(listOf("مشروع", "shop", "sales", "مبيعات"), "seed_other_income", null, listOf("business"))
    )

    /** Words that only describe a note, never a category. */
    private val stopWords = listOf("من", "في", "على", "عشان", "بـ", "ب", "ال", "عن", "مع", "و", "يا",
        "from", "for", "at", "the", "a", "an", "of", "to", "on", "with", "and", "my", "i")

    fun parse(
        raw: String,
        profileId: Id,
        store: AccountingStore,
        now: Long = System.currentTimeMillis(),
        baseCurrency: String = "EGP",
        defaultAccountId: Id? = null
    ): QuickDraft {
        val arabic = TextNormalizer.isArabic(raw)
        val norm = TextNormalizer.normalize(raw)
        val accounts = store.accounts(profileId).filter { !it.archived }
        val defaultAccount = defaultAccountId ?: accounts.firstOrNull { it.currencyCode == baseCurrency }?.id ?: accounts.firstOrNull()?.id

        // 1) amount — the first number is the amount (skipping karat/gram hints)
        val number = TextNormalizer.firstNumber(raw)
        val currency = detectCurrency(norm) ?: accounts.firstOrNull { it.id == defaultAccount }?.currencyCode ?: baseCurrency
        val amountMinor = number?.let { Money.fromDecimal(BigDecimal.valueOf(it), currency) } ?: 0L

        // 2) type
        val type = when {
            TextNormalizer.containsAny(norm, goldWords) -> TxType.ASSET_PURCHASE
            TextNormalizer.containsAny(norm, repayWords) -> TxType.DEBT_PRINCIPAL_PAYMENT
            TextNormalizer.containsAny(norm, lendWords) -> TxType.LOAN_GIVEN
            TextNormalizer.containsAny(norm, borrowWords) -> TxType.INCOME
            TextNormalizer.containsAny(norm, transferVerbs) -> TxType.TRANSFER
            TextNormalizer.containsAny(norm, incomeVerbs) -> TxType.INCOME
            TextNormalizer.containsAny(norm, expenseVerbs) -> TxType.EXPENSE
            else -> if (detectIncomeVocab(norm) != null) TxType.INCOME else TxType.EXPENSE
        }

        // 3) learned aliases beat the static vocabulary (M21 learning loop)
        val learned = store.aliases(profileId).firstOrNull { alias ->
            TextNormalizer.containsWord(norm, alias.phrase)
        }
        // 4) vocabulary
        val vocab = if (type == TxType.INCOME) detectIncomeVocab(norm) ?: detectExpenseVocab(norm)
        else detectExpenseVocab(norm)
        val learnedCat = learned?.let { store.category(it.subCategoryId ?: it.categoryId) }

        val categoryKey = vocab?.mainKey
        val mainCat = learnedCat?.let { c -> if (c.parentId != null) store.category(c.parentId) else c }
            ?: categoryKey?.let { key -> store.categories(profileId).firstOrNull { it.key == key } }
        val subCat = learnedCat?.takeIf { it.parentId != null }
            ?: if (vocab?.subIndex != null) store.categories(profileId).firstOrNull { it.key == "${vocab.mainKey}_sub_${vocab.subIndex}" } else null

        // 5) links mentioned in the sentence
        val debt = store.debts(profileId).firstOrNull { d -> TextNormalizer.containsWord(norm, d.counterparty) }
        val goal = store.goals(profileId).firstOrNull { g -> TextNormalizer.containsWord(norm, g.name) }
        val project = store.projects(profileId).firstOrNull { p -> TextNormalizer.containsWord(norm, p.name) }
        val account = accounts.firstOrNull { a -> TextNormalizer.containsWord(norm, a.name) } ?: accounts.firstOrNull { it.id == defaultAccount }

        val tags = LinkedHashSet<String>()
        vocab?.tags?.forEach { tags += it }
        vocab?.let { if (TextNormalizer.containsWord(norm, "العياده") || TextNormalizer.containsWord(norm, "شغل")) tags += "work" }
        if (goal != null) tags += "goal"
        if (project != null) tags += "project"

        val missing = mutableListOf<String>()
        if (amountMinor <= 0L) missing += "amount"
        if (account == null) missing += "account"
        if (mainCat == null) missing += "category"

        // 6) confidence: high when a verb, an amount and a category were recognised
        var confidence = 20
        if (number != null) confidence += 25
        if (TextNormalizer.containsAny(norm, expenseVerbs + incomeVerbs)) confidence += 25
        if (vocab != null) confidence += 20
        if (learned != null) confidence += 10
        if (account != null) confidence += 10

        return QuickDraft(
            raw = raw,
            arabic = arabic,
            type = type,
            amountMinor = amountMinor,
            currencyCode = currency,
            accountId = account?.id,
            categoryId = mainCat?.id,
            categoryLabelEn = mainCat?.name ?: "",
            categoryLabelAr = mainCat?.nameAr ?: mainCat?.name ?: "",
            subCategoryId = subCat?.id,
            subCategoryLabelEn = subCat?.name ?: "",
            subCategoryLabelAr = subCat?.nameAr ?: subCat?.name ?: "",
            tagNames = tags.toList(),
            note = buildNote(raw, number),
            dateMillis = now,
            goalId = goal?.id,
            projectId = project?.id,
            debtId = if (type == TxType.DEBT_PRINCIPAL_PAYMENT) debt?.id else null,
            confidence = confidence.coerceAtMost(100),
            missing = missing
        )
    }

    /** Remembers a correction: «خضروات» → Food & Drink > Vegetables (F9). */
    fun learnAlias(
        store: AccountingStore,
        profileId: Id,
        draft: QuickDraft,
        correctedCategoryId: Id?,
        correctedSubCategoryId: Id?,
        hint: String? = null
    ): Id? {
        val phrase = hint ?: extractAliasPhrase(draft.raw)
        if (phrase.isBlank()) return null
        val target = correctedSubCategoryId ?: correctedCategoryId ?: return null
        val sub = store.category(target)
        val mainId = if (sub?.parentId != null) sub.parentId else target
        val existing = store.aliases(profileId).firstOrNull { it.phrase.equals(phrase, ignoreCase = true) }
        return if (existing != null) {
            store.updateAlias(existing.copy(categoryId = mainId, subCategoryId = if (sub?.parentId != null) sub.id else null, hits = existing.hits + 1))
            existing.id
        } else {
            store.insertAlias(AliasRule(profileId = profileId, phrase = phrase, categoryId = mainId,
                subCategoryId = if (sub?.parentId != null) sub.id else null, hits = 1))
        }
    }

    /** The useful phrase for an alias is the words after the amount and verb, minus filler words. */
    fun extractAliasPhrase(raw: String): String {
        val stripped = TextNormalizer.stripNumbers(raw)
        val tokens = TextNormalizer.tokens(stripped).filter { t ->
            t.length >= 3 && t !in stopWords && !expenseVerbs.any { v -> t == v || t.startsWith(v) } &&
                !incomeVerbs.any { v -> t == v || t.startsWith(v) } && !currencyWords.keys.any { c -> t == c }
        }
        return tokens.joinToString(" ")
    }

    private fun detectCurrency(norm: String): String? =
        currencyWords.entries.firstOrNull { (word, _) -> TextNormalizer.containsWord(norm, word) }?.value
            ?: Regex("\\b(egp|usd|eur|sar|aed)\\b").find(norm)?.value?.uppercase()

    private fun detectExpenseVocab(norm: String): Vocab? =
        vocabulary.firstOrNull { v -> v.words.any { TextNormalizer.containsWord(norm, it) } }

    private fun detectIncomeVocab(norm: String): Vocab? =
        incomeVocab.firstOrNull { v -> v.words.any { TextNormalizer.containsWord(norm, it) } }

    private fun buildNote(raw: String, number: Double?): String {
        val stripped = TextNormalizer.stripNumbers(raw).replace(Regex("\\s+"), " ").trim()
        return stripped.ifBlank { raw }.take(120)
    }

    /** One-tap repeat of the last transaction (D3'). */
    fun repeatLast(store: AccountingStore, profileId: Id, now: Long = System.currentTimeMillis()): QuickDraft? {
        val last = store.transactions(profileId).firstOrNull() ?: return null
        val cat = last.categoryId?.let { store.category(it) }
        val main = cat?.let { if (it.parentId != null) store.category(it.parentId) else it }
        return QuickDraft(
            raw = "repeat", arabic = false, type = last.type, amountMinor = last.amountMinor, currencyCode = last.currencyCode,
            accountId = last.accountId, categoryId = main?.id, categoryLabelEn = main?.name ?: "", categoryLabelAr = main?.nameAr ?: "",
            subCategoryId = cat?.takeIf { it.parentId != null }?.id,
            subCategoryLabelEn = cat?.takeIf { it.parentId != null }?.name ?: "",
            subCategoryLabelAr = cat?.takeIf { it.parentId != null }?.nameAr ?: "",
            tagNames = last.tagIds.mapNotNull { id -> store.tags(profileId).firstOrNull { it.id == id }?.name },
            note = last.note, dateMillis = now, goalId = last.goalId, projectId = last.projectId,
            debtId = last.debtId, confidence = 90
        )
    }
}
