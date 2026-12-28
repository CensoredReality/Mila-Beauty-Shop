package com.minegociobelleza

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

data class IssuerInfo(
    val key: String,
    val name: String,
    val redCode: String?,
    val defaultTheme: String
)

data class VisualTheme(
    val id: String,
    val kind: String,
    val gradient: List<String> = emptyList(),
    val accent: String? = null,
    val badge: String? = null,
    val secondary: String? = null,
    val textPrimary: String? = null,
    val textSecondary: String? = null,
    val topColor: String? = null,
    val bottomGradient: List<String> = emptyList(),
    val topText: String? = null,
    val bottomText: String? = null
) {
    fun color(hex: String?): Color {
        if (hex.isNullOrBlank()) return Color.White
        val h = hex.trim().removePrefix("#")
        val v = h.toLong(16)
        return if (h.length == 6) {
            Color(((v shr 16) and 0xFF) / 255f, ((v shr 8) and 0xFF) / 255f, (v and 0xFF) / 255f)
        } else if (h.length == 8) {
            Color(((v shr 16) and 0xFF) / 255f, ((v shr 8) and 0xFF) / 255f, (v and 0xFF) / 255f, ((v shr 24) and 0xFF) / 255f)
        } else Color.White
    }
}

data class RedPrefixRule(
    val prefix: String,
    val currency: String,
    val qualifier: String,
    val issuers: List<String>,
    val aliases: List<String>,
    val themeOverride: String? = null
)

data class NonRedPrefix(
    val issuer: String,
    val qualifier: String,
    val currency: String,
    val theme: String
)

data class CardCatalog(
    val schemaVersion: String,
    val issuers: Map<String, IssuerInfo>,
    val themes: Map<String, VisualTheme>,
    val nonRedPrefixes: Map<String, NonRedPrefix>,
    val bankCodes: Map<String, String>,
    val redPrefix: String,
    val redPrefixRules: Map<String, RedPrefixRule>
)

/** Nombre legible de cada estilo visual: nunca se muestra el id técnico al usuario */
fun themeLabel(id: String): String = when (id) {
    "bandec_cardinal" -> "BANDEC roja"
    "bpa_classic_light" -> "BPA clara"
    "metropolitano_lime_light" -> "Metropolitano lima"
    "clasica_incentivos_navy" -> "Clásica azul"
    "ais_split_blue" -> "AIS azul"
    "bandec_tropical_aqua" -> "BANDEC turquesa"
    "vendi_emerald_neutral" -> "Vendí esmeralda"
    else -> id.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** Numeración enmascarada: solo se ven los últimos 4 dígitos */
fun maskedCardNumber(number: String): String {
    val digits = number.filter { it.isDigit() }
    return "•••• •••• •••• " + digits.takeLast(4)
}

/**
 * Datos que se pintan en la vista previa de la tarjeta mientras se edita.
 * Es una foto de lo escrito: no toca la tarjeta guardada.
 */
data class TarjetaPreview(
    val styleLabel: String,
    val themeId: String,
    val issuerName: String,
    val holder: String,
    val currency: String,
    val maskedNumber: String
)

fun previewTarjeta(
    catalog: CardCatalog,
    name: String,
    bank: String,
    currency: String,
    number: String,
    themeId: String,
    issuer: String?
): TarjetaPreview {
    val issuerName = issuer?.let { catalog.issuers[it]?.name } ?: bank.ifBlank { "Tarjeta" }
    return TarjetaPreview(
        styleLabel = themeLabel(themeId),
        themeId = themeId,
        issuerName = issuerName,
        holder = name.ifBlank { "Titular" },
        currency = currency.ifBlank { "CUP" },
        maskedNumber = maskedCardNumber(number)
    )
}

data class CardClassification(
    val issuer: String? = null,
    val issuerName: String? = null,
    val redCode: String? = null,
    val qualifier: String? = null,
    val currency: String? = null,
    val themeId: String,
    val confidence: Float,
    val isAmbiguous: Boolean = false,
    val confirmedIssuers: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
    val luhnValid: Boolean? = null
)

fun normalizeAlias(s: String): String {
    val nfd = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
    return nfd.replace("\\p{M}".toRegex(), "").lowercase().trim()
}

fun luhnValid(number: String): Boolean? {
    val digits = number.filter { it.isDigit() }
    if (digits.length < 13) return null
    var sum = 0
    var parity = digits.length % 2
    for (i in digits.indices) {
        var d = digits[i].digitToInt()
        if (i % 2 == parity) {
            d *= 2
            if (d > 9) d -= 9
        }
        sum += d
    }
    return sum % 10 == 0
}

fun parseCatalog(json: String): CardCatalog {
    val root = JSONObject(json)
    val issuersObj = root.getJSONObject("issuers")
    val issuers = linkedMapOf<String, IssuerInfo>()
    val keys = issuersObj.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        val o = issuersObj.getJSONObject(k)
        issuers[k] = IssuerInfo(
            key = k,
            name = o.getString("name"),
            redCode = if (o.isNull("red_code")) null else o.optString("red_code", null),
            defaultTheme = o.getString("default_theme")
        )
    }
    val themesObj = root.getJSONObject("visual_themes")
    val themes = linkedMapOf<String, VisualTheme>()
    val tkeys = themesObj.keys()
    while (tkeys.hasNext()) {
        val k = tkeys.next()
        val o = themesObj.getJSONObject(k)
        fun arr(name: String): List<String> {
            if (!o.has(name)) return emptyList()
            val a = o.getJSONArray(name)
            val l = mutableListOf<String>()
            for (i in 0 until a.length()) l.add(a.getString(i))
            return l
        }
        themes[k] = VisualTheme(
            id = k,
            kind = o.getString("kind"),
            gradient = arr("gradient"),
            accent = if (o.has("accent")) o.getString("accent") else null,
            badge = if (o.has("badge")) o.getString("badge") else null,
            secondary = if (o.has("secondary")) o.getString("secondary") else null,
            textPrimary = if (o.has("text_primary")) o.getString("text_primary") else null,
            textSecondary = if (o.has("text_secondary")) o.getString("text_secondary") else null,
            topColor = if (o.has("top_color")) o.getString("top_color") else null,
            bottomGradient = arr("bottom_gradient"),
            topText = if (o.has("top_text")) o.getString("top_text") else null,
            bottomText = if (o.has("bottom_text")) o.getString("bottom_text") else null
        )
    }
    val nonRedObj = root.getJSONObject("non_red_prefixes")
    val nonRed = linkedMapOf<String, NonRedPrefix>()
    val nrKeys = nonRedObj.keys()
    while (nrKeys.hasNext()) {
        val k = nrKeys.next()
        val o = nonRedObj.getJSONObject(k)
        nonRed[k] = NonRedPrefix(
            issuer = o.getString("issuer"),
            qualifier = o.getString("qualifier"),
            currency = o.getString("currency"),
            theme = o.getString("theme")
        )
    }
    val redObj = root.getJSONObject("red_network_rules")
    val redPrefix = redObj.getString("network_prefix")
    val bankCodesObj = redObj.getJSONObject("bank_codes_5_to_8")
    val bankCodes = linkedMapOf<String, String>()
    val bcKeys = bankCodesObj.keys()
    while (bcKeys.hasNext()) {
        val k = bcKeys.next()
        bankCodes[k] = bankCodesObj.getString(k)
    }
    val prefixes4Obj = redObj.getJSONObject("prefixes_4")
    val redRules = linkedMapOf<String, RedPrefixRule>()
    val p4Keys = prefixes4Obj.keys()
    while (p4Keys.hasNext()) {
        val k = p4Keys.next()
        val o = prefixes4Obj.getJSONObject(k)
        val issuers = mutableListOf<String>()
        if (o.has("issuers")) {
            val a = o.getJSONArray("issuers")
            for (i in 0 until a.length()) issuers.add(a.getString(i))
        }
        val aliases = mutableListOf<String>()
        if (o.has("aliases")) {
            val a = o.getJSONArray("aliases")
            for (i in 0 until a.length()) aliases.add(a.getString(i))
        }
        redRules[k] = RedPrefixRule(
            prefix = k,
            currency = o.getString("currency"),
            qualifier = o.getString("qualifier"),
            issuers = issuers,
            aliases = aliases,
            themeOverride = if (o.has("theme_override")) o.getString("theme_override") else null
        )
    }
    return CardCatalog(
        schemaVersion = root.getString("schema_version"),
        issuers = issuers,
        themes = themes,
        nonRedPrefixes = nonRed,
        bankCodes = bankCodes,
        redPrefix = redPrefix,
        redPrefixRules = redRules
    )
}

fun loadCatalog(context: Context): CardCatalog {
    val text = context.assets.open("cuban_card_prefixes.json").bufferedReader().use { it.readText() }
    return parseCatalog(text)
}

fun classifyCard(
    catalog: CardCatalog,
    number: String,
    alias: String = "",
    userOverrodeStyle: Boolean = false,
    currentThemeId: String? = null
): CardClassification {
    val digits = number.filter { it.isDigit() }
    val luhn = luhnValid(digits)

    // 1. non_red_prefixes (longest first)
    val nonRedKeys = catalog.nonRedPrefixes.keys.sortedByDescending { it.length }
    for (key in nonRedKeys) {
        if (digits.startsWith(key)) {
            val nr = catalog.nonRedPrefixes[key]!!
            val issuerInfo = catalog.issuers[nr.issuer]
            val theme = if (userOverrodeStyle && currentThemeId != null) currentThemeId else nr.theme
            return CardClassification(
                issuer = nr.issuer,
                issuerName = issuerInfo?.name ?: nr.issuer,
                qualifier = nr.qualifier,
                currency = nr.currency,
                themeId = theme,
                confidence = 0.95f,
                isAmbiguous = false,
                confirmedIssuers = listOf(nr.issuer),
                aliases = emptyList(),
                luhnValid = luhn
            )
        }
    }

    // 2 & 3. red network
    if (digits.startsWith(catalog.redPrefix) && digits.length >= 4) {
        val first4 = digits.take(4)
        val rule = catalog.redPrefixRules[first4]
        val bankCode = if (digits.length >= 8) digits.substring(4, 8) else null
        val issuerFromBank = bankCode?.let { catalog.bankCodes[it] }
        if (issuerFromBank != null) {
            val issuerInfo = catalog.issuers[issuerFromBank]
            val themeId = if (userOverrodeStyle && currentThemeId != null) currentThemeId
            else (rule?.themeOverride ?: issuerInfo?.defaultTheme ?: "vendi_emerald_neutral")
            val currency = rule?.currency ?: "CUP"
            val qualifier = rule?.qualifier
            val aliases = rule?.aliases ?: emptyList()
            return CardClassification(
                issuer = issuerFromBank,
                issuerName = issuerInfo?.name ?: issuerFromBank,
                redCode = bankCode,
                qualifier = qualifier,
                currency = currency,
                themeId = themeId,
                confidence = 0.9f,
                isAmbiguous = false,
                confirmedIssuers = listOf(issuerFromBank),
                aliases = aliases,
                luhnValid = luhn
            )
        }
        if (rule != null) {
            val issuers = rule.issuers
            val ambiguous = issuers.size != 1
            val issuer = if (issuers.size == 1) issuers[0] else null
            val issuerInfo = issuer?.let { catalog.issuers[it] }
            val themeId = if (userOverrodeStyle && currentThemeId != null) currentThemeId
            else if (rule.themeOverride != null) rule.themeOverride
            else if (issuer != null) (issuerInfo?.defaultTheme ?: "vendi_emerald_neutral")
            else "vendi_emerald_neutral"
            return CardClassification(
                issuer = issuer,
                issuerName = issuerInfo?.name ?: issuer,
                qualifier = rule.qualifier,
                currency = rule.currency,
                themeId = themeId,
                confidence = if (ambiguous) 0.5f else 0.75f,
                isAmbiguous = ambiguous,
                confirmedIssuers = issuers,
                aliases = rule.aliases,
                luhnValid = luhn
            )
        }
    }

    // 4. calificativos en alias normalizado sin tildes
    val aliasNorm = normalizeAlias(alias)
    val knownAliases = catalog.redPrefixRules.values.flatMap { it.aliases }.distinct()
    val matchedAlias = knownAliases.firstOrNull { aliasNorm.contains(it) }
    if (matchedAlias != null && aliasNorm.isNotBlank()) {
        val themeId = if (userOverrodeStyle && currentThemeId != null) currentThemeId else "vendi_emerald_neutral"
        return CardClassification(
            qualifier = matchedAlias,
            themeId = themeId,
            confidence = 0.4f,
            aliases = listOf(matchedAlias),
            luhnValid = luhn
        )
    }

    // 5. fallback
    val themeId = if (userOverrodeStyle && currentThemeId != null) currentThemeId else "vendi_emerald_neutral"
    return CardClassification(
        themeId = themeId,
        confidence = 0.2f,
        luhnValid = luhn
    )
}
