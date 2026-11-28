package com.abulkhair.wealthlab.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.abulkhair.wealthlab.core.money.ArabicNumerals
import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.core.text.Strings

/** Bilingual text for the UI: [s]("key") with {placeholders}, plus amount/date helpers. */
@Composable
@ReadOnlyComposable
fun s(key: String, vararg args: Pair<String, String>): String {
    val arabic = LocalIsArabic.current
    var text = Strings.raw(key, arabic)
    args.forEach { (k, v) -> text = text.replace("{$k}", v) }
    return text
}

fun t(key: String, arabic: Boolean, vararg args: Pair<String, String>): String {
    var text = Strings.raw(key, arabic)
    args.forEach { (k, v) -> text = text.replace("{$k}", v) }
    return text
}

/** Amount text honouring the privacy eye and the digit style. */
@Composable
fun amountText(minor: Long, currency: String = "EGP", signed: Boolean = false): String {
    if (LocalHideAmounts.current) return "•••"
    val arabic = LocalIsArabic.current
    val eastern = LocalEasternDigits.current
    return if (signed) Money.signed(minor, currency, eastern, arabic) else Money.format(minor, currency, eastern, arabic)
}

fun plainAmount(minor: Long, currency: String, arabic: Boolean, eastern: Boolean): String =
    Money.format(minor, currency, eastern, arabic)

@Composable
fun dateText(millis: Long): String {
    val arabic = LocalIsArabic.current
    return com.abulkhair.wealthlab.core.time.WlTime.formatDate(millis, arabic, LocalEasternDigits.current)
}

@Composable
fun composeDigits(text: String): String =
    if (LocalEasternDigits.current) ArabicNumerals.toEastern(text) else text
