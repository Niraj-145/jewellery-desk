package com.example.data.remote

import com.example.domain.FinancialMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

data class SawariyaProductData(
    val productUrl: String,
    val productRefId: String?,
    val itemName: String,
    val category: String?,
    val netWeightUg: Long,
    val netWeightDisplay: String,
    val imageUrl: String? = null,
    val otherDetails: String = "",
    val notes: String = ""
)

sealed interface SawariyaFetchResult {
    data class Success(val product: SawariyaProductData) : SawariyaFetchResult
    data class PartialOrFailure(
        val normalizedUrl: String,
        val productRefId: String? = null,
        val suggestedName: String = "",
        val suggestedWeightText: String = "",
        val category: String? = null,
        val imageUrl: String? = null,
        val otherDetails: String = "",
        val reason: String
    ) : SawariyaFetchResult
}

/**
 * Isolated product retrieval service for https://sawariyaseth.cc/ QR URLs.
 * Validates domain, extracts product reference ID, retrieves HTML without caching,
 * parses SKU/title, category (when present), net weight, and source details,
 * and falls back gracefully without inventing or reusing stale fields.
 */
class SawariyaSethProductService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .cache(null)
        .build()
) {

    companion object {
        private val ALLOWED_HOSTS = setOf("sawariyaseth.cc", "www.sawariyaseth.cc")
        private val WEIGHT_REGEX = Regex("""(\d+(?:\.\d+)?)\s*(?:g|gm|gms|gram|grams)\b""", RegexOption.IGNORE_CASE)
        private val ITEM_ID_REGEX = Regex("""/item/([A-Za-z0-9_-]+)/?$""", RegexOption.IGNORE_CASE)
        private val EMBEDDED_URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        private val GENERIC_SEGMENTS = setOf("item", "items", "view", "detail", "details", "product", "products", "index", "login")
        private val QUERY_ID_KEYS = listOf("id", "item_id", "item", "product_id", "code", "sku")
    }

    fun extractUrlFromRawQr(rawInput: String): String {
        val trimmed = rawInput.trim()
        val embedded = EMBEDDED_URL_REGEX.find(trimmed)?.value
        return (embedded ?: trimmed).trim().trimEnd('.', ',', ';', ')')
    }

    fun normalizeAndValidateUrl(rawInput: String): String? {
        val trimmed = extractUrlFromRawQr(rawInput)
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("sawariyaseth.cc", ignoreCase = true) ||
                trimmed.startsWith("www.sawariyaseth.cc", ignoreCase = true) -> "https://$trimmed"
            else -> return null
        }

        return try {
            val uri = java.net.URI(withScheme)
            val host = uri.host?.lowercase() ?: return null
            if (host !in ALLOWED_HOSTS) return null
            val path = uri.path.orEmpty()
            val hasQuery = !uri.query.isNullOrBlank()
            if ((path.isBlank() || path == "/") && !hasQuery) return null

            val cleanPath = if (path.isBlank()) "/" else path.trimEnd('/').ifBlank { "/" }
            val cleanUri = java.net.URI(
                "https",
                "sawariyaseth.cc",
                cleanPath,
                uri.query,
                null
            )
            cleanUri.toString()
        } catch (_: Exception) {
            null
        }
    }

    private data class UrlEmbeddedMeta(
        val refId: String,
        val itemName: String,
        val weightText: String
    )

    private fun parseSawariyaTagPath(url: String): UrlEmbeddedMeta? {
        return try {
            val uri = java.net.URI(extractUrlFromRawQr(url).let {
                if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
            })
            val host = uri.host?.lowercase() ?: return null
            if (host !in ALLOWED_HOSTS) return null
            val segs = uri.path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
            // Matches QR tag format: sawariyaseth.cc/592045/RKER3994/1.600/js
            if (segs.size >= 3 && segs[0].all(Char::isDigit)) {
                val refId = segs[0]
                val sku = segs[1].takeIf { it.lowercase() !in GENERIC_SEGMENTS }.orEmpty()
                val rawWt = segs[2]
                val parsedUg = FinancialMath.parseGramsToUg(rawWt)
                val wtText = if (parsedUg != null && parsedUg > 0L) {
                    FinancialMath.ugToPlainGramsString(parsedUg)
                } else ""
                if (sku.isNotBlank() || wtText.isNotBlank()) {
                    return UrlEmbeddedMeta(refId = refId, itemName = sku, weightText = wtText)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun extractProductRefId(url: String): String? {
        val cleanUrl = extractUrlFromRawQr(url)
        return try {
            val uri = java.net.URI(
                if (cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) cleanUrl
                else if (cleanUrl.startsWith("sawariyaseth.cc", true) || cleanUrl.startsWith("www.sawariyaseth.cc", true)) "https://$cleanUrl"
                else cleanUrl
            )
            val pathOnly = uri.path.orEmpty().trimEnd('/')
            val match = ITEM_ID_REGEX.find(pathOnly)
            if (match != null) {
                val candidate = match.groupValues[1]
                if (candidate.lowercase() !in GENERIC_SEGMENTS) return candidate
            }
            val segs = pathOnly.trim('/').split('/').filter { it.isNotBlank() }
            if (segs.size >= 2 && segs[0].length >= 4 && segs[0].all(Char::isDigit)) {
                return segs[0]
            }
            val query = uri.rawQuery
            if (!query.isNullOrBlank()) {
                for (pair in query.split("&")) {
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val key = pair.substring(0, idx).lowercase()
                        val value = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8").trim()
                        if (key in QUERY_ID_KEYS && value.isNotBlank() && value.lowercase() !in GENERIC_SEGMENTS) {
                            return value
                        }
                    }
                }
            }
            val lastSeg = pathOnly.substringAfterLast('/')
            lastSeg.takeIf { it.isNotBlank() && it.lowercase() !in GENERIC_SEGMENTS && it.any(Char::isDigit) }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchProduct(rawUrl: String): SawariyaFetchResult = withContext(Dispatchers.IO) {
        val validUrl = normalizeAndValidateUrl(rawUrl)
            ?: return@withContext SawariyaFetchResult.PartialOrFailure(
                normalizedUrl = extractUrlFromRawQr(rawUrl),
                productRefId = extractProductRefId(rawUrl),
                reason = "Non-Sawariya Seth QR detected. Enter or verify item details manually."
            )
        val refId = extractProductRefId(validUrl)
        val embeddedMeta = parseSawariyaTagPath(validUrl)

        fun fallbackPartial(reason: String) = SawariyaFetchResult.PartialOrFailure(
            normalizedUrl = validUrl,
            productRefId = embeddedMeta?.refId ?: refId,
            suggestedName = embeddedMeta?.itemName.orEmpty(),
            suggestedWeightText = embeddedMeta?.weightText.orEmpty(),
            reason = if (embeddedMeta != null) {
                "$reason Prefilled details from QR tag — please verify before saving."
            } else {
                reason
            }
        )

        try {
            val request = Request.Builder()
                .url(validUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .header("User-Agent", "Mozilla/5.0 (Android; JewelleryDesk/1.0)")
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext fallbackPartial("Website returned HTTP ${response.code}.")
                }

                val finalResolvedUrl = response.request.url.toString()
                val finalPath = response.request.url.encodedPath
                if (finalPath == "/" || finalPath.contains("login", ignoreCase = true)) {
                    return@withContext fallbackPartial("QR link redirected to homepage or login.")
                }

                val html = response.body?.string().orEmpty()
                if (html.isBlank()) {
                    return@withContext fallbackPartial("Product page returned empty content.")
                }
                val canonicalResultUrl = normalizeAndValidateUrl(finalResolvedUrl) ?: validUrl
                when (val parsed = parseHtml(canonicalResultUrl, html)) {
                    is SawariyaFetchResult.Success -> parsed
                    is SawariyaFetchResult.PartialOrFailure -> parsed.copy(
                        suggestedName = parsed.suggestedName.ifBlank { embeddedMeta?.itemName.orEmpty() },
                        suggestedWeightText = parsed.suggestedWeightText.ifBlank { embeddedMeta?.weightText.orEmpty() },
                        productRefId = parsed.productRefId ?: embeddedMeta?.refId
                    )
                }
            }
        } catch (e: Exception) {
            fallbackPartial("Could not reach sawariyaseth.cc (${e.localizedMessage ?: "network error"}).")
        }
    }

    fun parseHtml(productUrl: String, html: String): SawariyaFetchResult {
        val doc = Jsoup.parse(html, productUrl)
        val refId = extractProductRefId(productUrl)

        val singleTitle = doc.selectFirst(".shop-product-single-title h2.title, .shop-product-single-title h1, .product-title, h1.product_title")
            ?.text()?.trim().orEmpty()
        val fallbackTitle = doc.selectFirst("h2.title, h1.title, h1")
            ?.text()?.trim().orEmpty()
        val pageTitle = doc.title().substringBefore("|").trim()
        val itemName = singleTitle.ifBlank { fallbackTitle }.ifBlank { pageTitle }

        val imageUrl = doc.selectFirst("#sync1 .item img, #sync1 .item a, meta[property=og:image]")
            ?.let { elem ->
                when (elem.tagName().lowercase()) {
                    "meta" -> elem.attr("content")
                    "a" -> elem.attr("abs:href").ifBlank { elem.attr("href") }
                    else -> elem.attr("abs:src").ifBlank { elem.attr("src") }
                }
            }?.takeIf { it.isNotBlank() }

        // Extract optional category or product details if present (never invent)
        var detectedCategory: String? = null
        val otherDetailParts = mutableListOf<String>()
        val detailRows = doc.select("#productdetails tr, #productdetails li, .product-details tr, #breadcrumb li, .breadcrumb li")
        var netWeightStr: String? = null

        for (row in detailRows) {
            val rowText = row.text().trim()
            if (rowText.isBlank()) continue
            val isBreadcrumb = row.hasClass("breadcrumb-item") ||
                row.parents().any { it.id() == "breadcrumb" || it.hasClass("breadcrumb") }
            if (isBreadcrumb) {
                if (!rowText.equals("Home", ignoreCase = true) && !rowText.equals(itemName, ignoreCase = true)) {
                    detectedCategory = rowText
                }
                continue
            }
            if (rowText.contains("category", ignoreCase = true)) {
                val value = rowText.substringAfter(":", "").trim().ifBlank {
                    row.select("td").getOrNull(1)?.text()?.trim().orEmpty()
                }
                if (value.isNotBlank()) detectedCategory = value
            }
            if (netWeightStr == null && rowText.contains("net", ignoreCase = true) && rowText.contains("weight", ignoreCase = true)) {
                val match = WEIGHT_REGEX.find(rowText)
                if (match != null) {
                    netWeightStr = match.groupValues[1]
                }
            }
            if (row.parents().any { it.id() == "productdetails" } && rowText.length <= 120) {
                otherDetailParts.add(rowText)
            }
        }

        // Prefer #pricebreakup table rows first; only fall back to generic table.table if #pricebreakup has no rows
        val componentNotes = mutableListOf<String>()
        val priceBreakupRows = doc.select("#pricebreakup table tbody tr")
        val breakupRows = if (priceBreakupRows.isNotEmpty()) {
            priceBreakupRows
        } else {
            doc.select("table.table tbody tr")
        }

        for (row in breakupRows) {
            val cells = row.select("td, th")
            if (cells.size >= 3) {
                val component = cells[0].text().trim().trimStart('_', ' ')
                val weightCell = cells[2].text().trim()
                val valueCell = cells.getOrNull(3)?.text()?.trim().orEmpty()
                if (component.isNotBlank() && !component.equals("Total", ignoreCase = true)) {
                    otherDetailParts.add(
                        listOf(component, weightCell, valueCell)
                            .filter { it.isNotBlank() && it != "-" }
                            .joinToString(": ")
                    )
                }
                val isMetalOrNet = component.contains("gold", ignoreCase = true) ||
                    component.contains("silver", ignoreCase = true) ||
                    component.contains("platinum", ignoreCase = true) ||
                    component.contains("net", ignoreCase = true) ||
                    component.contains("metal", ignoreCase = true)
                if (netWeightStr == null && isMetalOrNet) {
                    val match = WEIGHT_REGEX.find(weightCell)
                    if (match != null) {
                        netWeightStr = match.groupValues[1]
                        componentNotes.add("$component ($weightCell)")
                    }
                }
            }
        }

        // Last resort within #pricebreakup only: check weight cell excluding stone/diamond/gross
        if (netWeightStr == null) {
            for (row in priceBreakupRows) {
                val text = row.text()
                if (!text.contains("stone", ignoreCase = true) &&
                    !text.contains("diamond", ignoreCase = true) &&
                    !text.contains("gross", ignoreCase = true)
                ) {
                    val match = WEIGHT_REGEX.find(text)
                    if (match != null) {
                        netWeightStr = match.groupValues[1]
                        break
                    }
                }
            }
        }

        val otherDetailsStr = otherDetailParts.distinct().joinToString(" | ")
        val parsedUg = netWeightStr?.let { FinancialMath.parseGramsToUg(it) }
        if (itemName.isBlank() || parsedUg == null || parsedUg <= 0L) {
            return SawariyaFetchResult.PartialOrFailure(
                normalizedUrl = productUrl,
                productRefId = refId,
                suggestedName = itemName,
                category = detectedCategory,
                imageUrl = imageUrl,
                otherDetails = otherDetailsStr,
                reason = "Net weight could not be detected on the product page. Please verify and enter manually."
            )
        }

        return SawariyaFetchResult.Success(
            SawariyaProductData(
                productUrl = productUrl,
                productRefId = refId,
                itemName = itemName,
                category = detectedCategory,
                netWeightUg = parsedUg,
                netWeightDisplay = FinancialMath.ugToPlainGramsString(parsedUg),
                imageUrl = imageUrl,
                otherDetails = otherDetailsStr,
                notes = componentNotes.joinToString(", ")
            )
        )
    }
}
