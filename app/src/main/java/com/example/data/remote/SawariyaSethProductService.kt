package com.example.data.remote

import com.example.domain.FinancialMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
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
 * Product retrieval service for Sawariya Seth and general jewellery website QR URLs.
 * Normalizes URLs, retrieves live HTML without stale caching, extracts product photos
 * (gallery images, OpenGraph, Twitter cards, JSON-LD, content images) alongside item
 * title, category, net weight, and source metadata without inventing missing fields.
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
        private val BARE_DOMAIN_URL_REGEX = Regex("""^[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(?::\d+)?(?:/\S*|\?\S*)?$""")
        private val GENERIC_SEGMENTS = setOf("item", "items", "view", "detail", "details", "product", "products", "index", "login")
        private val QUERY_ID_KEYS = listOf("id", "item_id", "item", "product_id", "code", "sku")
        private const val MAX_HTML_BYTES = 2 * 1024 * 1024
        private val IMAGE_NOISE_TOKENS = listOf(
            "favicon", "sprite", "blank.gif", "spacer", "pixel", "placeholder",
            "avatar", "icon-", "/icons/", "whatsapp", "facebook", "instagram",
            "twitter", "youtube", "linkedin", "badge", "payment"
        )
        private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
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
            val uri = URI(withScheme)
            val host = uri.host?.lowercase() ?: return null
            if (host !in ALLOWED_HOSTS) return null
            val path = uri.path.orEmpty()
            val hasQuery = !uri.query.isNullOrBlank()
            if ((path.isBlank() || path == "/") && !hasQuery) return null

            val cleanPath = if (path.isBlank()) "/" else path.trimEnd('/').ifBlank { "/" }
            val cleanUri = URI(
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

    fun normalizeAnyWebUrl(rawInput: String): String? {
        val trimmed = extractUrlFromRawQr(rawInput)
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            BARE_DOMAIN_URL_REGEX.matches(trimmed) -> "https://$trimmed"
            else -> return null
        }

        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase() ?: return null
            if (!host.contains('.')) return null
            val cleanUri = URI(
                scheme,
                uri.userInfo,
                host,
                uri.port,
                uri.path.takeIf { !it.isNullOrBlank() } ?: "/",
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
            val uri = URI(extractUrlFromRawQr(url).let {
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
            val uri = URI(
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
        val sawariyaUrl = normalizeAndValidateUrl(rawUrl)
        val isSawariya = sawariyaUrl != null
        val targetUrl = sawariyaUrl ?: normalizeAnyWebUrl(rawUrl)
            ?: return@withContext SawariyaFetchResult.PartialOrFailure(
                normalizedUrl = extractUrlFromRawQr(rawUrl),
                productRefId = extractProductRefId(rawUrl),
                reason = "Not a valid website URL. Enter item details manually."
            )

        val refId = extractProductRefId(targetUrl)
        val embeddedMeta = if (isSawariya) parseSawariyaTagPath(targetUrl) else null

        fun fallbackPartial(reason: String, imageUrl: String? = null) = SawariyaFetchResult.PartialOrFailure(
            normalizedUrl = targetUrl,
            productRefId = embeddedMeta?.refId ?: refId,
            suggestedName = embeddedMeta?.itemName.orEmpty(),
            suggestedWeightText = embeddedMeta?.weightText.orEmpty(),
            imageUrl = imageUrl,
            reason = if (embeddedMeta != null) {
                "$reason Prefilled details from QR tag — please verify before saving."
            } else {
                reason
            }
        )

        try {
            val request = Request.Builder()
                .url(targetUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; JewelleryDesk/1.0) AppleWebKit/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/*;q=0.8,*/*;q=0.5")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext fallbackPartial("Website returned HTTP ${response.code}.")
                }

                val finalResolvedUrl = response.request.url.toString()
                val resolvedHost = response.request.url.host.lowercase()
                val finalPath = response.request.url.encodedPath
                val resolvedIsSawariya = resolvedHost in ALLOWED_HOSTS

                if (resolvedIsSawariya && (finalPath == "/" || finalPath.contains("login", ignoreCase = true))) {
                    return@withContext fallbackPartial("QR link redirected to homepage or login.")
                }

                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                if (contentType.startsWith("image/")) {
                    return@withContext fallbackPartial(
                        reason = "QR links directly to a product photo. Verify or enter item details.",
                        imageUrl = finalResolvedUrl
                    )
                }
                if (contentType.isNotBlank() &&
                    !contentType.contains("html") &&
                    !contentType.contains("xhtml") &&
                    !contentType.contains("text/plain")
                ) {
                    return@withContext fallbackPartial("Website returned unsupported content ($contentType).")
                }

                val html = readCappedUtf8(response.body)
                if (html.isBlank()) {
                    return@withContext fallbackPartial("Product page returned empty content.")
                }

                val canonicalResultUrl = if (resolvedIsSawariya) {
                    normalizeAndValidateUrl(finalResolvedUrl) ?: targetUrl
                } else {
                    normalizeAnyWebUrl(finalResolvedUrl) ?: targetUrl
                }

                val parsed = if (resolvedIsSawariya) {
                    parseHtml(canonicalResultUrl, html)
                } else {
                    parseGenericWebsiteHtml(canonicalResultUrl, html)
                }

                when (parsed) {
                    is SawariyaFetchResult.Success -> parsed
                    is SawariyaFetchResult.PartialOrFailure -> parsed.copy(
                        suggestedName = parsed.suggestedName.ifBlank { embeddedMeta?.itemName.orEmpty() },
                        suggestedWeightText = parsed.suggestedWeightText.ifBlank { embeddedMeta?.weightText.orEmpty() },
                        productRefId = parsed.productRefId ?: embeddedMeta?.refId
                    )
                }
            }
        } catch (e: Exception) {
            val hostLabel = try {
                URI(targetUrl).host ?: "website"
            } catch (_: Exception) {
                "website"
            }
            fallbackPartial("Could not reach $hostLabel (${e.localizedMessage ?: "network error"}).")
        }
    }

    private fun readCappedUtf8(body: okhttp3.ResponseBody?): String {
        val stream = body?.byteStream() ?: return ""
        return stream.use { input ->
            val buffer = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (total < MAX_HTML_BYTES) {
                val read = input.read(buffer, 0, minOf(buffer.size, MAX_HTML_BYTES - total))
                if (read <= 0) break
                out.write(buffer, 0, read)
                total += read
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private data class JsonLdProductMeta(
        val name: String? = null,
        val category: String? = null,
        val imageUrl: String? = null,
        val sku: String? = null,
        val description: String? = null
    )

    private fun extractJsonLdProductMeta(doc: Document, baseUrl: String): JsonLdProductMeta {
        var name: String? = null
        var category: String? = null
        var imageUrl: String? = null
        var sku: String? = null
        var description: String? = null

        fun inspectElement(elem: JsonElement) {
            when (elem) {
                is JsonArray -> elem.forEach { inspectElement(it) }
                is JsonObject -> {
                    val graph = elem["@graph"]
                    if (graph != null) inspectElement(graph)

                    val typeText = elem["@type"]?.let { t ->
                        when (t) {
                            is JsonPrimitive -> t.contentOrNull
                            is JsonArray -> t.joinToString(",") { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
                            else -> null
                        }
                    }.orEmpty()

                    val looksProduct = typeText.contains("Product", ignoreCase = true) ||
                        elem.containsKey("sku") || elem.containsKey("offers")

                    if (looksProduct || imageUrl == null) {
                        val candidateImg = extractImageFromJsonElement(elem["image"], baseUrl)
                        if (candidateImg != null && (looksProduct || imageUrl == null)) {
                            imageUrl = candidateImg
                        }
                    }
                    if (looksProduct) {
                        if (name.isNullOrBlank()) {
                            name = (elem["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        }
                        if (category.isNullOrBlank()) {
                            category = (elem["category"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        }
                        if (sku.isNullOrBlank()) {
                            sku = (elem["sku"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        }
                        if (description.isNullOrBlank()) {
                            description = (elem["description"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        }
                    }
                }
                else -> Unit
            }
        }

        for (script in doc.select("script[type=application/ld+json]")) {
            val raw = script.data().trim().ifBlank { script.html().trim() }
            if (raw.isBlank()) continue
            try {
                inspectElement(jsonParser.parseToJsonElement(raw))
            } catch (_: Exception) {
                // Skip malformed JSON-LD script blocks
            }
        }
        return JsonLdProductMeta(
            name = name,
            category = category,
            imageUrl = imageUrl,
            sku = sku,
            description = description
        )
    }

    private fun extractImageFromJsonElement(elem: JsonElement?, baseUrl: String): String? {
        return when (elem) {
            is JsonPrimitive -> resolveCandidateImageUrl(elem.contentOrNull, baseUrl)
            is JsonArray -> elem.firstNotNullOfOrNull { extractImageFromJsonElement(it, baseUrl) }
            is JsonObject -> {
                val raw = (elem["url"] as? JsonPrimitive)?.contentOrNull
                    ?: (elem["contentUrl"] as? JsonPrimitive)?.contentOrNull
                    ?: (elem["@id"] as? JsonPrimitive)?.contentOrNull
                resolveCandidateImageUrl(raw, baseUrl)
            }
            null -> null
        }
    }

    private fun resolveCandidateImageUrl(raw: String?, baseUrl: String): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() ||
            trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("javascript:", ignoreCase = true) ||
            trimmed.startsWith("#")
        ) {
            return null
        }
        val normalizedInput = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
        val resolved = try {
            val uri = URI(normalizedInput)
            if (uri.isAbsolute) uri.toString() else URI(baseUrl).resolve(uri).toString()
        } catch (_: Exception) {
            return null
        }
        val lower = resolved.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        if (lower.endsWith(".svg") || lower.contains(".svg?")) return null
        if (IMAGE_NOISE_TOKENS.any { lower.contains(it) }) return null
        return resolved
    }

    private fun extractElementImageUrl(elem: org.jsoup.nodes.Element, baseUrl: String): String? {
        return when (elem.tagName().lowercase()) {
            "meta" -> resolveCandidateImageUrl(elem.attr("content"), baseUrl)
            "link" -> resolveCandidateImageUrl(elem.attr("abs:href").ifBlank { elem.attr("href") }, baseUrl)
            "a" -> {
                val attrs = listOf("abs:href", "href", "abs:data-zoom-image", "data-zoom-image")
                attrs.firstNotNullOfOrNull { attr -> resolveCandidateImageUrl(elem.attr(attr), baseUrl) }
            }
            else -> {
                val attrs = listOf(
                    "abs:data-zoom-image",
                    "data-zoom-image",
                    "abs:data-large_image",
                    "data-large_image",
                    "abs:data-src",
                    "data-src",
                    "abs:data-lazy-src",
                    "data-lazy-src",
                    "abs:data-original",
                    "data-original",
                    "abs:src",
                    "src"
                )
                attrs.firstNotNullOfOrNull { attr -> resolveCandidateImageUrl(elem.attr(attr), baseUrl) }
                    ?: elem.attr("srcset")
                        .split(',')
                        .firstOrNull()
                        ?.trim()
                        ?.substringBefore(' ')
                        ?.let { resolveCandidateImageUrl(it, baseUrl) }
            }
        }
    }

    fun extractProductImageUrl(doc: Document, baseUrl: String): String? =
        extractProductImageUrl(doc, baseUrl, null)

    private fun extractProductImageUrl(
        doc: Document,
        baseUrl: String,
        jsonLdMeta: JsonLdProductMeta?
    ): String? {
        val gallerySelectors = listOf(
            "#sync1 .item img",
            "#sync1 .item a",
            "#sync2 .item img",
            ".woocommerce-product-gallery__image img",
            ".woocommerce-product-gallery__image a",
            ".product-single__photo img",
            ".product__media img",
            ".product-gallery img",
            ".product-image img",
            ".gallery-image img",
            "[data-zoom-image]"
        )
        for (selector in gallerySelectors) {
            for (elem in doc.select(selector)) {
                extractElementImageUrl(elem, baseUrl)?.let { return it }
            }
        }

        val metaSelectors = listOf(
            "meta[property=og:image:secure_url]",
            "meta[property=og:image]",
            "meta[property=og:image:url]",
            "meta[name=twitter:image]",
            "meta[name=twitter:image:src]",
            "link[rel=image_src]"
        )
        for (selector in metaSelectors) {
            for (elem in doc.select(selector)) {
                extractElementImageUrl(elem, baseUrl)?.let { return it }
            }
        }

        val resolvedJsonLd = jsonLdMeta ?: extractJsonLdProductMeta(doc, baseUrl)
        resolvedJsonLd.imageUrl?.let { return it }

        val contentImgs = doc.select("main img, article img, .product img, #content img, img")
        for (img in contentImgs) {
            val inChrome = img.parents().any { parent ->
                val tag = parent.tagName().lowercase()
                val cls = parent.className().lowercase()
                tag == "header" || tag == "nav" || tag == "footer" ||
                    cls.contains("navbar") || cls.contains("footer") || cls.contains("header-logo")
            }
            if (inChrome) continue
            val altAndClass = "${img.attr("alt")} ${img.className()} ${img.id()}".lowercase()
            if (altAndClass.contains("logo") || altAndClass.contains("icon")) continue
            extractElementImageUrl(img, baseUrl)?.let { return it }
        }
        return null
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

        val imageUrl = extractProductImageUrl(doc, productUrl)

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
                reason = if (imageUrl != null) {
                    "Fetched product photo and details. Net weight was not found — please enter manually."
                } else {
                    "Net weight could not be detected on the product page. Please verify and enter manually."
                }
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

    fun parseGenericWebsiteHtml(productUrl: String, html: String): SawariyaFetchResult {
        val doc = Jsoup.parse(html, productUrl)
        val jsonLd = extractJsonLdProductMeta(doc, productUrl)
        val imageUrl = extractProductImageUrl(doc, productUrl, jsonLd)

        val h1Title = doc.selectFirst(
            "h1.product_title, h1.product-title, .product-title h1, .product-single__title, h1"
        )?.text()?.trim().orEmpty()
        val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty()
        val pageTitle = doc.title()
            .substringBefore("|")
            .substringBefore("–")
            .substringBefore(" - ")
            .trim()

        val itemName = h1Title
            .ifBlank { jsonLd.name.orEmpty() }
            .ifBlank { ogTitle }
            .ifBlank { pageTitle }

        var detectedCategory: String? = jsonLd.category
        if (detectedCategory.isNullOrBlank()) {
            val breadcrumbs = doc.select(".breadcrumb li, #breadcrumb li, .woocommerce-breadcrumb a, nav[aria-label*=breadcrumb] li")
            for (crumb in breadcrumbs) {
                val txt = crumb.text().trim()
                if (txt.isNotBlank() &&
                    !txt.equals("Home", ignoreCase = true) &&
                    !txt.equals(itemName, ignoreCase = true)
                ) {
                    detectedCategory = txt
                }
            }
        }

        var netWeightStr: String? = null
        val detailParts = mutableListOf<String>()
        val specRows = doc.select(
            "table tr, .product-details li, .specifications li, .product-specs li, .woocommerce-product-attributes tr, dl div"
        )
        for (row in specRows) {
            val rowText = row.text().trim()
            if (rowText.isBlank() || rowText.length > 140) continue

            val lower = rowText.lowercase()
            if (detectedCategory.isNullOrBlank() && lower.contains("category")) {
                val catVal = rowText.substringAfter(":", "").trim().ifBlank {
                    row.select("td, dd").lastOrNull()?.text()?.trim().orEmpty()
                }
                if (catVal.isNotBlank()) detectedCategory = catVal
            }

            val isNetWeightRow = (lower.contains("net") && lower.contains("weight")) ||
                lower.contains("gold weight") ||
                lower.contains("silver weight") ||
                lower.contains("metal weight")
            val isExcludedWeightRow = lower.contains("gross") ||
                lower.contains("stone") ||
                lower.contains("diamond") ||
                lower.contains("shipping")

            if (netWeightStr == null && isNetWeightRow && !isExcludedWeightRow) {
                WEIGHT_REGEX.find(rowText)?.let { netWeightStr = it.groupValues[1] }
            }

            if (lower.contains("weight") ||
                lower.contains("purity") ||
                lower.contains("karat") ||
                lower.contains("metal") ||
                lower.contains("sku")
            ) {
                detailParts.add(rowText)
            }
        }

        // Secondary weight scan only on unambiguous "Net Weight: X g" text in product summary
        if (netWeightStr == null) {
            val netWtExplicit = Regex("""net\s*(?:wt\.?|weight)\s*[:\-]?\s*(\d+(?:\.\d+)?)\s*(?:g|gm|gms|gram|grams)\b""", RegexOption.IGNORE_CASE)
            val bodyText = doc.selectFirst("main, .product, #content, body")?.text().orEmpty()
            netWtExplicit.find(bodyText)?.let { netWeightStr = it.groupValues[1] }
        }

        val refId = extractProductRefId(productUrl) ?: jsonLd.sku
        val otherDetailsStr = detailParts.distinct().take(5).joinToString(" | ")
        val parsedUg = netWeightStr?.let { FinancialMath.parseGramsToUg(it) }

        if (itemName.isBlank() || parsedUg == null || parsedUg <= 0L) {
            val reason = when {
                imageUrl != null && itemName.isNotBlank() ->
                    "Fetched product photo and title from website. Verify and enter net weight (g)."
                imageUrl != null ->
                    "Fetched product photo from website. Enter item name and net weight (g)."
                else ->
                    "Net weight could not be detected on this website. Verify details and enter manually."
            }
            return SawariyaFetchResult.PartialOrFailure(
                normalizedUrl = productUrl,
                productRefId = refId,
                suggestedName = itemName,
                suggestedWeightText = parsedUg?.takeIf { it > 0L }?.let { FinancialMath.ugToPlainGramsString(it) }.orEmpty(),
                category = detectedCategory,
                imageUrl = imageUrl,
                otherDetails = otherDetailsStr,
                reason = reason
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
                notes = ""
            )
        )
    }
}

