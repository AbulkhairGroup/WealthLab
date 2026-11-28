package com.abulkhair.wealthlab.data.backup

import com.abulkhair.wealthlab.core.json.Json
import com.abulkhair.wealthlab.domain.model.*

/**
 * A backup is a versioned JSON envelope containing EVERY user, profile, account, module record,
 * saved filter, learned alias and preference. Purpose-built for BackupRepository so a future sync
 * adapter can reuse the same envelope without touching UI or domain code.
 *
 * Envelope (v1):
 * {
 *   "format": "wealthlab-backup", "version": 1, "schema": 1,
 *   "createdAt": 1790000000000, "appVersion": "1.5.0",
 *   "users": [ {...,"profiles":[ {...,"accounts":[...],"transactions":[...], ... } ] } ],
 *   "settings": {"baseCurrency":"EGP", ...}
 * }
 */
data class BackupBundle(
    val version: Int = VERSION,
    val schema: Int = 1,
    val createdAt: Long,
    val appVersion: String,
    val users: List<UserBundle>,
    val settings: Map<String, String> = emptyMap()
) {
    companion object { const val VERSION = 1 }
}

data class UserBundle(
    val user: User,
    val profiles: List<ProfileBundle>
)

data class ProfileBundle(
    val profile: Profile,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val assets: List<Asset> = emptyList(),
    val investments: List<Investment> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val projects: List<Project> = emptyList(),
    val gameyas: List<Gameya> = emptyList(),
    val rounds: List<GameyaRound> = emptyList(),
    val recurringRules: List<RecurringRule> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val exchangeRates: List<ExchangeRate> = emptyList(),
    val savedFilters: List<SavedFilter> = emptyList(),
    val aliases: List<AliasRule> = emptyList()
) {
    val recordCount: Int
        get() = accounts.size + categories.size + tags.size + transactions.size + attachments.size +
            debts.size + assets.size + investments.size + goals.size + budgets.size + projects.size +
            gameyas.size + rounds.size + recurringRules.size + reminders.size + exchangeRates.size +
            savedFilters.size + aliases.size
}

/** Serialises a bundle to JSON text (the plaintext that then gets encrypted). */
object BackupCodec {

    fun encode(bundle: BackupBundle): String = Json.obj(
        "format" to Json.str("wealthlab-backup"),
        "version" to Json.num(bundle.version),
        "schema" to Json.num(bundle.schema),
        "createdAt" to Json.num(bundle.createdAt),
        "appVersion" to Json.str(bundle.appVersion),
        "users" to Json.arr(bundle.users.map { userJson(it) }),
        "settings" to Json.objOf(bundle.settings.mapValues { Json.str(it.value) })
    ).toJsonString()

    private fun userJson(u: UserBundle): Json = Json.obj(
        "id" to Json.num(u.user.id),
        "name" to Json.str(u.user.name),
        "avatarColor" to Json.num(u.user.avatarColor),
        "pinHash" to Json.nullableStr(u.user.pinHash),
        "pinSalt" to Json.nullableStr(u.user.pinSalt),
        "createdAt" to Json.num(u.user.createdAt),
        "isDemo" to Json.bool(u.user.isDemo),
        "profiles" to Json.arr(u.profiles.map { profileJson(it) })
    )

    private fun profileJson(b: ProfileBundle): Json = Json.obj(
        "id" to Json.num(b.profile.id),
        "userId" to Json.num(b.profile.userId),
        "name" to Json.str(b.profile.name),
        "color" to Json.num(b.profile.color),
        "createdAt" to Json.num(b.profile.createdAt),
        "themeId" to Json.nullableStr(b.profile.themeId),
        "accounts" to Json.arr(b.accounts.map { a ->
            Json.obj("id" to Json.num(a.id), "name" to Json.str(a.name), "type" to Json.str(a.type.name),
                "currencyCode" to Json.str(a.currencyCode), "openingBalanceMinor" to Json.num(a.openingBalanceMinor),
                "archived" to Json.bool(a.archived), "sortOrder" to Json.num(a.sortOrder))
        }),
        "categories" to Json.arr(b.categories.map { c ->
            Json.obj("id" to Json.num(c.id), "parentId" to Json.nullableLong(c.parentId), "name" to Json.str(c.name),
                "nameAr" to Json.nullableStr(c.nameAr), "kind" to Json.str(c.kind.name), "iconKey" to Json.str(c.iconKey),
                "color" to Json.num(c.color), "sortOrder" to Json.num(c.sortOrder), "archived" to Json.bool(c.archived),
                "key" to Json.str(c.key))
        }),
        "tags" to Json.arr(b.tags.map { t -> Json.obj("id" to Json.num(t.id), "name" to Json.str(t.name)) }),
        "transactions" to Json.arr(b.transactions.map { t ->
            Json.obj("id" to Json.num(t.id), "accountId" to Json.num(t.accountId), "type" to Json.str(t.type.name),
                "amountMinor" to Json.num(t.amountMinor), "currencyCode" to Json.str(t.currencyCode),
                "rateToBase" to Json.str(com.abulkhair.wealthlab.core.money.RateCodec.encode(t.rateToBase)),
                "transferAccountId" to Json.nullableLong(t.transferAccountId), "categoryId" to Json.nullableLong(t.categoryId),
                "note" to Json.str(t.note), "dateMillis" to Json.num(t.dateMillis), "debtId" to Json.nullableLong(t.debtId),
                "loanId" to Json.nullableLong(t.loanId), "assetId" to Json.nullableLong(t.assetId),
                "goalId" to Json.nullableLong(t.goalId), "projectId" to Json.nullableLong(t.projectId),
                "gameyaId" to Json.nullableLong(t.gameyaId), "recurringRuleId" to Json.nullableLong(t.recurringRuleId),
                "createdAt" to Json.num(t.createdAt), "investmentId" to Json.nullableLong(t.investmentId),
                "budgetId" to Json.nullableLong(t.budgetId), "goalAllocation" to Json.bool(t.goalAllocation),
                "tagIds" to Json.arr(t.tagIds.map { Json.num(it) }))
        }),
        "attachments" to Json.arr(b.attachments.map { a ->
            Json.obj("id" to Json.num(a.id), "transactionId" to Json.num(a.transactionId),
                "filePath" to Json.str(a.filePath), "mimeType" to Json.str(a.mimeType), "createdAt" to Json.num(a.createdAt))
        }),
        "debts" to Json.arr(b.debts.map { d ->
            Json.obj("id" to Json.num(d.id), "counterparty" to Json.str(d.counterparty), "direction" to Json.str(d.direction.name),
                "principalMinor" to Json.num(d.principalMinor), "remainingMinor" to Json.num(d.remainingMinor),
                "currencyCode" to Json.str(d.currencyCode), "startDateMillis" to Json.num(d.startDateMillis),
                "dueDateMillis" to Json.nullableLong(d.dueDateMillis), "note" to Json.str(d.note),
                "closed" to Json.bool(d.closed), "installmentMinor" to Json.num(d.installmentMinor),
                "rateToBase" to Json.str(com.abulkhair.wealthlab.core.money.RateCodec.encode(d.rateToBase)))
        }),
        "assets" to Json.arr(b.assets.map { a ->
            Json.obj("id" to Json.num(a.id), "kind" to Json.str(a.kind.name), "name" to Json.str(a.name),
                "manufacturer" to Json.nullableStr(a.manufacturer), "gramsMilli" to Json.num(a.gramsMilli),
                "karat" to Json.nullableLong(a.karat?.toLong()), "gramPriceMinor" to Json.num(a.gramPriceMinor),
                "workmanshipMinor" to Json.num(a.workmanshipMinor), "quantityMilli" to Json.num(a.quantityMilli),
                "purchaseTotalMinor" to Json.num(a.purchaseTotalMinor), "currentValueMinor" to Json.num(a.currentValueMinor),
                "currencyCode" to Json.str(a.currencyCode), "purchaseDateMillis" to Json.num(a.purchaseDateMillis),
                "closed" to Json.bool(a.closed), "closedDateMillis" to Json.nullableLong(a.closedDateMillis),
                "saleProceedsMinor" to Json.num(a.saleProceedsMinor), "note" to Json.str(a.note))
        }),
        "investments" to Json.arr(b.investments.map { i ->
            Json.obj("id" to Json.num(i.id), "name" to Json.str(i.name), "type" to Json.str(i.type),
                "costMinor" to Json.num(i.costMinor), "currentValueMinor" to Json.num(i.currentValueMinor),
                "note" to Json.str(i.note), "realisedMinor" to Json.num(i.realisedMinor), "closed" to Json.bool(i.closed))
        }),
        "goals" to Json.arr(b.goals.map { g ->
            Json.obj("id" to Json.num(g.id), "name" to Json.str(g.name), "targetMinor" to Json.num(g.targetMinor),
                "savedMinor" to Json.num(g.savedMinor), "deadlineMillis" to Json.nullableLong(g.deadlineMillis),
                "color" to Json.num(g.color), "isSinkingFund" to Json.bool(g.isSinkingFund),
                "linkedCategoryId" to Json.nullableLong(g.linkedCategoryId),
                "monthlySuggestionMinor" to Json.num(g.monthlySuggestionMinor), "archived" to Json.bool(g.archived))
        }),
        "budgets" to Json.arr(b.budgets.map { x ->
            Json.obj("id" to Json.num(x.id), "categoryId" to Json.num(x.categoryId), "periodKind" to Json.str(x.periodKind.name),
                "amountMinor" to Json.num(x.amountMinor), "startDateMillis" to Json.num(x.startDateMillis),
                "endDateMillis" to Json.nullableLong(x.endDateMillis), "currencyCode" to Json.str(x.currencyCode),
                "alertAtPercent" to Json.num(x.alertAtPercent), "archived" to Json.bool(x.archived))
        }),
        "projects" to Json.arr(b.projects.map { p ->
            Json.obj("id" to Json.num(p.id), "name" to Json.str(p.name), "note" to Json.str(p.note), "archived" to Json.bool(p.archived))
        }),
        "gameyas" to Json.arr(b.gameyas.map { g ->
            Json.obj("id" to Json.num(g.id), "name" to Json.str(g.name), "contributionMinor" to Json.num(g.contributionMinor),
                "memberCount" to Json.num(g.memberCount), "myPosition" to Json.num(g.myPosition),
                "startMonthMillis" to Json.num(g.startMonthMillis), "active" to Json.bool(g.active), "note" to Json.str(g.note),
                "currencyCode" to Json.str(g.currencyCode),
                "memberNames" to Json.arr(g.memberNames.map { Json.str(it) }))
        }),
        "rounds" to Json.arr(b.rounds.map { r ->
            Json.obj("id" to Json.num(r.id), "gameyaId" to Json.num(r.gameyaId), "index" to Json.num(r.index),
                "receiverName" to Json.str(r.receiverName), "monthMillis" to Json.num(r.monthMillis),
                "contributionPaid" to Json.bool(r.contributionPaid), "payoutReceived" to Json.bool(r.payoutReceived),
                "contributionTransactionId" to Json.nullableLong(r.contributionTransactionId),
                "payoutTransactionId" to Json.nullableLong(r.payoutTransactionId))
        }),
        "recurringRules" to Json.arr(b.recurringRules.map { r ->
            Json.obj("id" to Json.num(r.id), "templateJson" to Json.str(r.templateJson), "frequency" to Json.str(r.frequency.name),
                "interval" to Json.num(r.interval), "nextRunMillis" to Json.num(r.nextRunMillis),
                "endDateMillis" to Json.nullableLong(r.endDateMillis), "active" to Json.bool(r.active),
                "lastRunMillis" to Json.nullableLong(r.lastRunMillis), "runCount" to Json.num(r.runCount), "title" to Json.str(r.title))
        }),
        "reminders" to Json.arr(b.reminders.map { r ->
            Json.obj("id" to Json.num(r.id), "title" to Json.str(r.title), "body" to Json.str(r.body),
                "triggerMillis" to Json.num(r.triggerMillis), "linkedType" to Json.nullableStr(r.linkedType?.name),
                "linkedId" to Json.nullableLong(r.linkedId), "done" to Json.bool(r.done), "fired" to Json.bool(r.fired))
        }),
        "exchangeRates" to Json.arr(b.exchangeRates.map { r ->
            Json.obj("id" to Json.num(r.id), "fromCode" to Json.str(r.fromCode), "toCode" to Json.str(r.toCode),
                "rateDecimal" to Json.str(com.abulkhair.wealthlab.core.money.RateCodec.encode(r.rate)), "updatedAt" to Json.num(r.updatedAt))
        }),
        "savedFilters" to Json.arr(b.savedFilters.map { f ->
            Json.obj("id" to Json.num(f.id), "entityType" to Json.str(f.entityType), "name" to Json.str(f.name),
                "json" to Json.str(f.json), "createdAt" to Json.num(f.createdAt))
        }),
        "aliases" to Json.arr(b.aliases.map { a ->
            Json.obj("id" to Json.num(a.id), "phrase" to Json.str(a.phrase), "categoryId" to Json.num(a.categoryId),
                "subCategoryId" to Json.nullableLong(a.subCategoryId), "hits" to Json.num(a.hits))
        })
    )

    fun decode(text: String): BackupBundle? {
        val root = Json.parse(text) ?: return null
        if (root.str("format") != "wealthlab-backup") return null
        val version = root.int("version", 0)
        if (version > BackupBundle.VERSION) return null // never guess a newer format
        val users = root.arr("users").mapNotNull { u ->
            val id = u.long("id")
            if (id == 0L) null else UserBundle(
                user = User(id, u.str("name"), u.long("avatarColor"), u.strOrNull("pinHash"), u.strOrNull("pinSalt"),
                    u.long("createdAt"), u.bool("isDemo")),
                profiles = u.arr("profiles").map { profile(it) }
            )
        }
        val settings = (root["settings"] as? Json.Obj)?.fields?.mapValues { (it.value as? Json.Str)?.value ?: "" } ?: emptyMap()
        return BackupBundle(version, root.int("schema", 1), root.long("createdAt"), root.str("appVersion"), users, settings)
    }

    private fun profile(p: Json): ProfileBundle {
        val profileId = p.long("id")
        return ProfileBundle(
            profile = Profile(profileId, p.long("userId"), p.str("name"), p.long("color"), p.long("createdAt"), p.strOrNull("themeId")),
            accounts = p.arr("accounts").map { a ->
                Account(a.long("id"), profileId, a.str("name"), AccountType.valueOf(a.str("type", "CASH")), a.str("currencyCode", "EGP"),
                    a.long("openingBalanceMinor"), a.bool("archived"), a.int("sortOrder"))
            },
            categories = p.arr("categories").map { c ->
                Category(c.long("id"), profileId, c.longOrNull("parentId"), c.str("name"), c.strOrNull("nameAr"),
                    CategoryKind.valueOf(c.str("kind", "EXPENSE")), c.str("iconKey", "tag"), c.long("color"), c.int("sortOrder"),
                    c.bool("archived"), c.str("key", "custom"))
            },
            tags = p.arr("tags").map { Tag(it.long("id"), profileId, it.str("name")) },
            transactions = p.arr("transactions").map { t ->
                Transaction(
                    id = t.long("id"), profileId = profileId, accountId = t.long("accountId"), type = TxType.valueOf(t.str("type", "EXPENSE")),
                    amountMinor = t.long("amountMinor"), currencyCode = t.str("currencyCode", "EGP"),
                    rateToBase = com.abulkhair.wealthlab.core.money.RateCodec.decode(t.str("rateToBase", "1")) ?: java.math.BigDecimal.ONE,
                    transferAccountId = t.longOrNull("transferAccountId"), categoryId = t.longOrNull("categoryId"),
                    note = t.str("note"), dateMillis = t.long("dateMillis"), debtId = t.longOrNull("debtId"),
                    loanId = t.longOrNull("loanId"), assetId = t.longOrNull("assetId"), goalId = t.longOrNull("goalId"),
                    projectId = t.longOrNull("projectId"), gameyaId = t.longOrNull("gameyaId"),
                    recurringRuleId = t.longOrNull("recurringRuleId"), createdAt = t.long("createdAt"),
                    investmentId = t.longOrNull("investmentId"), budgetId = t.longOrNull("budgetId"),
                    tagIds = t.arr("tagIds").mapNotNull { (it as? Json.Num)?.raw?.toLongOrNull() },
                    goalAllocation = t.bool("goalAllocation")
                )
            },
            attachments = p.arr("attachments").map { a ->
                Attachment(a.long("id"), a.long("transactionId"), a.str("filePath"), a.str("mimeType", "image/jpeg"), a.long("createdAt"))
            },
            debts = p.arr("debts").map { d ->
                Debt(d.long("id"), profileId, d.str("counterparty"), DebtDirection.valueOf(d.str("direction", "OWE")),
                    d.long("principalMinor"), d.long("remainingMinor"), d.str("currencyCode", "EGP"), d.long("startDateMillis"),
                    d.longOrNull("dueDateMillis"), d.str("note"), d.bool("closed"), d.long("installmentMinor"),
                    com.abulkhair.wealthlab.core.money.RateCodec.decode(d.str("rateToBase", "1")) ?: java.math.BigDecimal.ONE)
            },
            assets = p.arr("assets").map { a ->
                Asset(a.long("id"), profileId, AssetKind.valueOf(a.str("kind", "OTHER")), a.str("name"), a.strOrNull("manufacturer"),
                    a.long("gramsMilli"), a.longOrNull("karat")?.toInt(), a.long("gramPriceMinor"), a.long("workmanshipMinor"),
                    a.long("quantityMilli", 1000), a.long("purchaseTotalMinor"), a.long("currentValueMinor"),
                    a.str("currencyCode", "EGP"), a.long("purchaseDateMillis"), a.bool("closed"), a.longOrNull("closedDateMillis"),
                    a.long("saleProceedsMinor"), a.str("note"))
            },
            investments = p.arr("investments").map { i ->
                Investment(i.long("id"), profileId, i.str("name"), i.str("type"), i.long("costMinor"), i.long("currentValueMinor"),
                    i.str("note"), i.long("realisedMinor"), i.bool("closed"))
            },
            goals = p.arr("goals").map { g ->
                Goal(g.long("id"), profileId, g.str("name"), g.long("targetMinor"), g.long("savedMinor"), g.longOrNull("deadlineMillis"),
                    g.long("color"), g.bool("isSinkingFund"), g.longOrNull("linkedCategoryId"), g.long("monthlySuggestionMinor"), g.bool("archived"))
            },
            budgets = p.arr("budgets").map { b ->
                Budget(b.long("id"), profileId, b.long("categoryId"), BudgetPeriod.valueOf(b.str("periodKind", "MONTHLY")),
                    b.long("amountMinor"), b.long("startDateMillis"), b.longOrNull("endDateMillis"), b.str("currencyCode", "EGP"),
                    b.int("alertAtPercent", 80), b.bool("archived"))
            },
            projects = p.arr("projects").map { x -> Project(x.long("id"), profileId, x.str("name"), x.str("note"), x.bool("archived")) },
            gameyas = p.arr("gameyas").map { g ->
                Gameya(g.long("id"), profileId, g.str("name"), g.long("contributionMinor"), g.int("memberCount"), g.int("myPosition"),
                    g.long("startMonthMillis"), g.bool("active", true), g.str("note"), g.str("currencyCode", "EGP"),
                    g.arr("memberNames").mapNotNull { (it as? Json.Str)?.value })
            },
            rounds = p.arr("rounds").map { r ->
                GameyaRound(r.long("id"), r.long("gameyaId"), profileId, r.int("index"), r.str("receiverName"), r.long("monthMillis"),
                    r.bool("contributionPaid"), r.bool("payoutReceived"), r.longOrNull("contributionTransactionId"),
                    r.longOrNull("payoutTransactionId"))
            },
            recurringRules = p.arr("recurringRules").map { r ->
                RecurringRule(r.long("id"), profileId, r.str("templateJson"), Frequency.valueOf(r.str("frequency", "MONTHLY")),
                    r.int("interval", 1), r.long("nextRunMillis"), r.longOrNull("endDateMillis"), r.bool("active", true),
                    r.longOrNull("lastRunMillis"), r.int("runCount"), r.str("title"))
            },
            reminders = p.arr("reminders").map { r ->
                Reminder(r.long("id"), profileId, r.str("title"), r.str("body"), r.long("triggerMillis"),
                    r.strOrNull("linkedType")?.let { LinkedType.valueOf(it) }, r.longOrNull("linkedId"), r.bool("done"), r.bool("fired"))
            },
            exchangeRates = p.arr("exchangeRates").map { r ->
                ExchangeRate(r.long("id"), profileId, r.str("fromCode"), r.str("toCode"),
                    com.abulkhair.wealthlab.core.money.RateCodec.decode(r.str("rateDecimal", "1")) ?: java.math.BigDecimal.ONE, r.long("updatedAt"))
            },
            savedFilters = p.arr("savedFilters").map { f ->
                SavedFilter(f.long("id"), profileId, f.str("entityType"), f.str("name"), f.str("json"), f.long("createdAt"))
            },
            aliases = p.arr("aliases").map { a ->
                AliasRule(a.long("id"), profileId, a.str("phrase"), a.long("categoryId"), a.longOrNull("subCategoryId"), a.int("hits"))
            }
        )
    }
}
