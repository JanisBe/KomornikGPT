package com.janis.komornikgpt.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

internal data class Quick(val name: String, val amount: BigDecimal, val currency: String, val daysAgo: Long)

internal fun parseQuick(text: String, currencies: List<String>, default: String): Quick? {
    val words = text.trim().replace(Regex("(?i)([0-9])(pln|eur|usd|gbp|zł)(?!\\S)"), "$1 $2").split(Regex("\\s+"))
        .toMutableList()
    val days = when {
        words.removeAll { it.equals("wczoraj", true) } -> 1L
        words.removeAll { it.equals("przedwczoraj", true) } -> 2L
        else -> {
            words.removeAll { it.equals("dziś", true) || it.equals("dzisiaj", true) }; 0L
        }
    }
    if (words.count { it.expenseAmount() != null } != 1) return null
    val index = words.indexOfFirst { it.substringBeforeLast("zł").expenseAmount() != null }
    if (index < 0) return null
    val token = words.removeAt(index)
    val amount = token.substringBeforeLast("zł").expenseAmount()?.takeIf { it.signum() > 0 } ?: return null
    val position = if (words.getOrNull(index - 1)?.uppercase() in currencies) index - 1 else index
    val currency = words.getOrNull(position)?.uppercase()?.replace("ZŁ", "PLN")
    val selected = when {
        token.endsWith("zł") -> "PLN"
        currency in currencies -> words.removeAt(position).let { currency!! }
        currency in setOf("PLN", "EUR", "USD", "GBP", "CHF") -> return null
        else -> default
    }
    if (words.isEmpty() || selected !in currencies) return null
    return Quick(words.joinToString(" "), amount, selected, days)
}

internal fun normalized(text: String) = java.text.Normalizer.normalize(
    text.lowercase().replace('ł', 'l'),
    java.text.Normalizer.Form.NFD
).replace(Regex("\\p{M}"), "").replace(Regex("[^a-z0-9]+"), " ").trim()

internal fun near(a: String, b: String): Boolean {
    val shortest = minOf(a.length, b.length)
    val limit = if (shortest >= 8) 2 else 1
    if (shortest < 5 || maxOf(a.length, b.length) > 64 || kotlin.math.abs(a.length - b.length) > limit) return false
    var previous = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        val row = IntArray(b.length + 1)
        row[0] = i + 1
        for (j in b.indices) {
            row[j + 1] = minOf(row[j] + 1, previous[j + 1] + 1, previous[j] + if (a[i] == b[j]) 0 else 1)
        }
        if (row.min() > limit) return false
        previous = row
    }
    return previous.last() <= limit
}

private val categoryPatterns = listOf(
    "pizza|restauracj|obiad|kolacj|sniadani|kebab|burger|kawiarn" to "FOOD_RESTAURANT",
    "spozyw|biedr|lidl|zabka|auchan|carrefour|zakupy" to "FOOD_GROCERIES",
    "czynsz|wynajem|komorne" to "HOME_RENT", "netflix|kino|film" to "ENTERTAINMENT_MOVIES",
    "spotify|koncert|muzyk" to "ENTERTAINMENT_MUSIC", "apteka|lekarz|szpital|leki" to "LIFE_MEDICAL",
    "ubezpieczen" to "LIFE_INSURANCE", "prezent" to "LIFE_GIFTS", "piwo|wino|alkohol" to "FOOD_ALCOHOL",
    "karma|weterynarz" to "HOME_PETS", "silowni|basen|sport" to "ENTERTAINMENT_SPORTS"
).map { Regex(it.first) to it.second }

internal fun guessCategory(key: String) = categoryPatterns.firstOrNull { it.first.containsMatchIn(key) }?.second
    ?: expenseCategories.entries.firstOrNull {
        val label = it.value.substringAfter(" · ")
        label != "Inne" && normalized(label) in key
    }?.key

@Composable
internal fun Suggestions(name: String, automatic: Boolean, select: (String) -> Unit, suggest: (String?) -> Unit) {
    val repo = LocalWorkspace.current
    Resource(Unit, { repo.settings(offline = true) }) { settings, _ ->
        val key = normalized(name).replace(Regex("[0-9 ]+"), " ").trim()
        val entries = remember(settings) {
            settings.list("entries")
                .sortedWith(compareByDescending<JSONObject> { it.optBoolean("rule") }.thenByDescending { it.str("name").length })
        }
        val exact = entries.firstOrNull {
            it.str("name") == key || (it.str("name").length >= 3 && " $key ".contains(
                " " + it.str("name") + " "
            ))
        }
        val entry = exact ?: entries.firstOrNull { near(key, it.str("name")) }
        val choices = entry?.list("choices").orEmpty()
        val score = choices.firstOrNull()?.optInt("percent") ?: 0
        LaunchedEffect(key, settings, automatic) {
            if (automatic) suggest(
                if (exact != null && settings.optBoolean("automatic") &&
                    (exact.optBoolean("rule") || (exact.optInt("count") >= 3 && score >= 90))
                ) choices.firstOrNull()?.str("category") else null
            )
        }
        if (entry == null) guessCategory(key)?.let { category ->
            TextButton({ select(category) }) {
                CategoryIcon(category, Modifier.padding(end = 8.dp))
                Text("Na podstawie nazwy · " + expenseCategories[category])
            }
        }
        if (score >= 30) choices.take(if (score >= 60) 1 else 3).forEach { row ->
            val category = row.str("category")
            TextButton({ select(category) }) {
                CategoryIcon(category, Modifier.padding(end = 8.dp))
                Text("Sugestia · " + expenseCategories[category] + " " + row.str("percent") + "%")
            }
        }
    }
}

@Composable
internal fun CategoryRules(repo: WorkspaceRepository) {
    val run = rememberOperation()
    var name by rememberSaveable { mutableStateOf("") }
    Resource(Unit, { repo.settings() }) { settings, refresh ->
        fun update(body: JSONObject) = run { repo.updateRule(body); refresh() }
        val auto = settings.optBoolean("automatic")
        FilterChip(auto, { update(JSONObject().put("automatic", !auto)) }, { Text("Automatycznie wybieraj kategorię") })
        OutlinedTextField(name, { name = it }, label = { Text("Nazwa wydatku") })
        ChoiceMenu(
            "Ustaw regułę",
            "Wybierz kategorię",
            expenseCategories.filterKeys { it != "NO_CATEGORY_GENERAL" }.toList(),
            name.isNotBlank()
        ) {
            update(JSONObject().put("name", name).put("category", it))
        }
        LazyColumn {
            items(settings.list("entries")) { row ->
                val key = row.str("name")
                Text(key + " · " + if (row.optBoolean("rule")) "Reguła" else "Historia")
                Text(
                    row.list("choices")
                        .joinToString { expenseCategories[it.str("category")].orEmpty() + " " + it.str("percent") + "%" })
                Row {
                    TextButton({ name = key }) { Text("Zmień") }
                    TextButton({ update(JSONObject().put("name", key).put("forget", true)) }) { Text("Zapomnij") }
                }
            }
        }
    }
}

internal data class QuickSplit(val entry: Quick, val payer: Long, val people: Set<Long>)

internal fun parseGroupEntry(input: String, group: Group, self: Long, today: java.time.LocalDate): QuickSplit? {
    var text = input.trim().trimEnd('!', '.', '?')
    val prefix = Regex("^(?:#|grupa: *|w grupie +)?" + Regex.escape(group.name) + "[ ,:;]+", RegexOption.IGNORE_CASE)
    text = text.replaceFirst(prefix, "")
    if (text.startsWith("#") || ':' in text) return null
    val date = Regex(
        """(?<!\S)(?:\d{4}-\d{2}-\d{2}|\d{1,2}[./]\d{1,2}[./]\d{4}|we? (?:poniedziałek|wtorek|środę|czwartek|piątek|sobotę|niedzielę))(?!\S)""",
        RegexOption.IGNORE_CASE
    ).find(text)
    val days = date?.let {
        text = text.removeRange(it.range)
        val token = it.value
        if (token.startsWith("w", true)) {
            val day = listOf("poniedzialek", "wtorek", "srode", "czwartek", "piatek", "sobote", "niedziele").indexOf(
                normalized(token.substringAfter(" "))
            )
            ((today.dayOfWeek.value - 1 - day + 7) % 7).toLong()
        } else {
            val parts = token.split('.', '/', '-').map(String::toInt)
                .let { values -> if ('-' in token) values else values.reversed() }
            val chosen = runCatching { java.time.LocalDate.of(parts[0], parts[1], parts[2]) }.getOrNull() ?: return null
            today.toEpochDay() - chosen.toEpochDay()
        }
    }
    val raw = parseQuick(text, group.currencies + group.currency, group.currency) ?: return null
    var description = raw.name
    var payer = self
    fun member(name: String): Long? {
        val key = normalized(name)
        return when (key) {
            "ja", "mnie" -> self
            "siebie" -> payer
            else -> group.members.singleOrNull {
                val first = normalized(it.name).substringBefore(' ')
                key.isNotEmpty() && key in listOf(
                    normalized(it.name), normalized(it.username), first,
                    if (first.endsWith("a")) first.dropLast(1) + "e" else first + "a", first.removeSuffix("ek") + "ka"
                )
            }?.id
        }
    }

    val paid = Regex("""^(?:(.+?) )?(?:za)?p[łl]aci[łl](?:em|am|a)? +""", RegexOption.IGNORE_CASE).find(description)
    if (paid != null) {
        if (paid.groupValues[1].isNotBlank()) payer = member(paid.groupValues[1]) ?: return null
        else if (!paid.value.trim().endsWith("m", true)) return null
        description = description.removeRange(paid.range)
    }
    if (group.members.none { it.id == payer }) return null
    description = description.replace(
        Regex("^(we?|za) +| +(na wszystkich|dla wszystkich|po równo)$", RegexOption.IGNORE_CASE),
        ""
    )
    var people = group.members.map { it.id }.toSet()
    val marker = Regex(" (dla|za|na) ", RegexOption.IGNORE_CASE).findAll(description).lastOrNull()
    if (marker != null) {
        val tail = description.substring(marker.range.last + 1)
        val names = tail.split(Regex(",| (?:i|oraz) ", RegexOption.IGNORE_CASE))
        if (marker.groupValues[1].equals("dla", true) || member(names.first()) != null || tail.firstOrNull()
                ?.isUpperCase() == true
        ) {
            people = names.map { member(it) ?: return null }.toSet()
            description = description.take(marker.range.first)
        }
    }
    if (description.isBlank()) return null
    if (normalized(description) == "biedronce") description = "Biedronka"
    return QuickSplit(raw.copy(name = description, daysAgo = days ?: raw.daysAgo), payer, people)
}

internal fun quickGroup(input: String, groups: List<Group>, pinned: Set<Long> = emptySet()): Group? {
    val value = input.trim()
    val prefix = Regex("^(#|w grupie +|grupa: *)", RegexOption.IGNORE_CASE)
    val text = normalized(value.replaceFirst(prefix, ""))
    val matches = groups.filter { text.startsWith(normalized(it.name) + " ") }
    if (matches.isEmpty()) {
        if (prefix.containsMatchIn(value) || ':' in value) return null
        return groups.singleOrNull() ?: groups.singleOrNull { it.id in pinned }
    }
    val longest = matches.maxOf { normalized(it.name).length }
    return matches.singleOrNull { normalized(it.name).length == longest }
}
