package com.example.api

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- Moshi Serialized Data Classes ---

@JsonClass(generateAdapter = true)
data class GenerateContentRequest(
    @Json(name = "contents") val contents: List<Content>,
    @Json(name = "generationConfig") val generationConfig: GenerationConfig? = null,
    @Json(name = "systemInstruction") val systemInstruction: Content? = null
)

@JsonClass(generateAdapter = true)
data class Content(
    @Json(name = "parts") val parts: List<Part>
)

@JsonClass(generateAdapter = true)
data class Part(
    @Json(name = "text") val text: String? = null
)

@JsonClass(generateAdapter = true)
data class GenerationConfig(
    @Json(name = "responseMimeType") val responseMimeType: String? = "application/json",
    @Json(name = "temperature") val temperature: Float? = 0.1f
)

@JsonClass(generateAdapter = true)
data class GenerateContentResponse(
    @Json(name = "candidates") val candidates: List<Candidate>?
)

@JsonClass(generateAdapter = true)
data class Candidate(
    @Json(name = "content") val content: Content?
)

@JsonClass(generateAdapter = true)
data class ParsedItem(
    @Json(name = "product") val product: String,
    @Json(name = "quantity") val quantity: Double,
    @Json(name = "unit") val unit: String,
    @Json(name = "amount") val amount: Double? = null,
    @Json(name = "customerName") val customerName: String? = null,
    @Json(name = "customerPhone") val customerPhone: String? = null
)

@JsonClass(generateAdapter = true)
data class ParsedInventoryItem(
    @Json(name = "name") val name: String,
    @Json(name = "price") val price: Double,
    @Json(name = "purchasePrice") val purchasePrice: Double? = null,
    @Json(name = "unit") val unit: String,
    @Json(name = "gstRate") val gstRate: Double? = 0.05,
    @Json(name = "category") val category: String? = "Grocery",
    @Json(name = "aliases") val aliases: String? = ""
)

// --- Retrofit API Service Interface ---

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun parseVoice(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

// --- Client Implementation ---

object GeminiParserService {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    private val systemInstructionText = """
        You are an elite NLP billing agent for a South Asian Kirana, grocery, and POS store.
        Translate spoken voice dictation into a structured JSON list of items to bill, plus optional customer details.
        The output MUST be a JSON array of objects, where each object contains:
        1. "product" (String) - Map regional synonyms/pronunciations to standard English product names.
           Standard products are: "sugar", "rice", "wheat flour", "milk", "butter", "tomato", "onion", "potato", "apple", "banana", "bread", "biscuit".
           If the item is not in this list, use its standard English name (e.g. "oil", "soap", "salt").
           Examples: "chini" or "sakkare" -> "sugar"; "aloo" or "aaloo" or "ಆಲೂಗಡ್ಡೆ" -> "potato"; "doodh" or "haalu" -> "milk"; "kela" or "ಬಾಳೆಹಣ್ಣು" -> "banana".
        2. "quantity" (Double) - Extract the exact quantity. Support fractions (e.g. "half" -> 0.5, "one and half" -> 1.5, "250 grams" -> 0.25). If no quantity is specified, default to 1.0.
        3. "unit" (String) - The unit of purchase. Standardize to: "kg", "litre", "pack", "piece", "dozen". If unclear, use "piece" or empty.
        4. "amount" (Double, Optional) - If a specific amount was mentioned like "Sugar for 20 rupees", extract 20.0 here.
        5. "customerName" (String, Optional) - If "customer name Ramesh" is mentioned, extract "Ramesh" here on any item or a dedicated meta item.
        6. "customerPhone" (String, Optional) - If "phone 9876543210" is spoken, extract "9876543210" here.
        
        Strictly respond with a valid JSON array only. Do not include markdown code block backticks (like ```json) or any explanations.
    """.trimIndent()

    private val inventorySystemInstructionText = """
        You are an elite inventory manager. Translate spoken voice dictation into a structured JSON object for a new product.
        The output MUST be a single JSON object containing:
        1. "name" (String) - Product name (e.g. "Sugar", "Basmati Rice")
        2. "price" (Double) - Selling price (e.g. 50.0)
        3. "purchasePrice" (Double, Optional) - Purchase cost if spoken
        4. "unit" (String) - unit of measurement (e.g. "kg", "litre", "pack", "piece", "dozen")
        5. "gstRate" (Double) - GST rate factor (e.g. 0.05, 0.12, 0.18)
        6. "category" (String) - Category (e.g. "Grocery", "Dairy", "Vegetables", "Fruits", "Bakery")
        7. "aliases" (String) - Comma-separated regional names or pronunciation synonyms.
        
        Example: "one kilogram sugar fifty rupees" -> {"name": "Sugar", "price": 50.0, "unit": "kg", "gstRate": 0.05, "category": "Grocery", "aliases": "sugar, chini, sakkare"}
        Strictly respond with a valid JSON object only. Do not include markdown or explanations.
    """.trimIndent()

    suspend fun parseTranscript(transcript: String): List<ParsedItem> {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return parseTranscriptOffline(transcript)
        }

        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = transcript)))),
            generationConfig = GenerationConfig(responseMimeType = "application/json"),
            systemInstruction = Content(parts = listOf(Part(text = systemInstructionText)))
        )

        return try {
            val response = api.parseVoice(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (!jsonText.isNullOrEmpty()) {
                val listType = Types.newParameterizedType(List::class.java, ParsedItem::class.java)
                val adapter = moshi.adapter<List<ParsedItem>>(listType)
                adapter.fromJson(jsonText) ?: emptyList()
            } else {
                parseTranscriptOffline(transcript)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            parseTranscriptOffline(transcript)
        }
    }

    suspend fun parseInventoryVoice(transcript: String): ParsedInventoryItem? {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return parseInventoryVoiceOffline(transcript)
        }

        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = transcript)))),
            generationConfig = GenerationConfig(responseMimeType = "application/json"),
            systemInstruction = Content(parts = listOf(Part(text = inventorySystemInstructionText)))
        )

        return try {
            val response = api.parseVoice(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (!jsonText.isNullOrEmpty()) {
                val adapter = moshi.adapter(ParsedInventoryItem::class.java)
                adapter.fromJson(jsonText)
            } else {
                parseInventoryVoiceOffline(transcript)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            parseInventoryVoiceOffline(transcript)
        }
    }

    /**
     * Complete local parser implementation that works 100% offline.
     * Uses regular expressions and multilingual keyword mapping.
     */
    fun parseTranscriptOffline(transcript: String): List<ParsedItem> {
        val normalized = transcript.lowercase().trim()
        val results = mutableListOf<ParsedItem>()

        val wordNumbers = mapOf(
            "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0,
            "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0, "ten" to 10.0,
            "ek" to 1.0, "do" to 2.0, "teen" to 3.0, "chaar" to 4.0, "paanch" to 5.0,
            "saade" to 1.5, "dedh" to 1.5, "adha" to 0.5, "half" to 0.5, "one and half" to 1.5,
            "ಒಂದು" to 1.0, "ಎರಡು" to 2.0, "ಮೂರು" to 3.0, "ನಾಲ್ಕು" to 4.0, "ಐದು" to 5.0,
            "೧" to 1.0, "೨" to 2.0, "೩" to 3.0, "೪" to 4.0, "೫" to 5.0, "६" to 6.0, "७" to 7.0
        )

        val productsMapping = mapOf(
            "sugar" to "sugar", "chini" to "sugar", "sakkare" to "sugar", "चीनी" to "sugar", "ಸಕ್ಕರೆ" to "sugar",
            "rice" to "rice", "chawal" to "rice", "akki" to "rice", "ಅಕ್ಕಿ" to "rice", "चावल" to "rice",
            "flour" to "wheat flour", "aata" to "wheat flour", "atta" to "wheat flour", "godhi" to "wheat flour", "ಆಟಾ" to "wheat flour", "ಗೋಧಿ" to "wheat flour",
            "milk" to "milk", "doodh" to "milk", "haalu" to "milk", "दूध" to "milk", "ಹಾಲು" to "milk",
            "butter" to "butter", "makkhan" to "butter", "benne" to "butter", "मक्खन" to "butter", "ಬೆಣ್ಣೆ" to "butter",
            "tomato" to "tomato", "tamatar" to "tomato", "ಟೊಮೆಟೊ" to "tomato", "ಟೊಮ್ಯಾಟೊ" to "tomato", "टमाटर" to "tomato",
            "onion" to "onion", "pyaaz" to "onion", "pyaj" to "onion", "eerulli" to "onion", "ಈರುಳ್ಳಿ" to "onion", "प्याज" to "onion",
            "potato" to "potato", "aloo" to "potato", "aaloo" to "potato", "aloo-gaddi" to "potato", "ಆಲೂಗಡ್ಡೆ" to "potato", "आलू" to "potato",
            "apple" to "apple", "seb" to "apple", "saib" to "apple", "ಸೇಬು" to "apple", "सेब" to "apple",
            "banana" to "banana", "kela" to "banana", "baale" to "banana", "ಬಾಳೆಹಣ್ಣು" to "banana", "ಕೆಲಾ" to "banana",
            "bread" to "bread", "pav" to "bread", "ಬ್ರೆಡ್" to "bread", "ಬ್ರೆಡ್ಡ" to "bread",
            "biscuit" to "biscuit", "cookies" to "biscuit", "ಬಿಸ್ಕತ್ತು" to "biscuit", "बिस्कुट" to "biscuit"
        )

        val unitsMapping = mapOf(
            "kg" to "kg", "kilo" to "kg", "kilogram" to "kg", "ಕೆಜಿ" to "kg", "ಕಿಲೋ" to "kg", "किलो" to "kg", "grams" to "grams", "gram" to "grams", "g" to "grams", "ಗ್ರಾಂ" to "grams", "ಗ್ರಾಮ್" to "grams",
            "litre" to "litre", "liter" to "litre", "l" to "litre", "ಲೀಟರ್" to "litre", "लीटर" to "litre", "ml" to "ml", "millilitre" to "ml", "ಎಂಎಲ್" to "ml",
            "packet" to "pack", "pack" to "pack", "pkt" to "pack", "ಪ್ಯಾಕೆಟ್" to "pack", "पैकेट" to "pack",
            "piece" to "piece", "pieces" to "piece", "pc" to "piece", "pcs" to "piece", "ಪೀಸ್" to "piece", "पीಸ್" to "piece",
            "dozen" to "dozen", "doz" to "dozen", "ಡಜನ್" to "dozen", "दर्जन" to "dozen"
        )

        // Parse optional customer name & phone
        var extName: String? = null
        var extPhone: String? = null
        
        val nameRegex = Regex("(?:customer name|customer|name|naam|ಹೆಸರು|ನಾಮ್)\\s+([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
        val phoneRegex = Regex("(?:phone number|phone|mobile|number|ಮೊಬೈಲ್|ನಂಬರ್|ಪೋನ್)\\s+(\\d{10})", RegexOption.IGNORE_CASE)

        nameRegex.find(normalized)?.let {
            extName = it.groupValues[1].replaceFirstChar { char -> char.uppercase() }
        }
        phoneRegex.find(normalized)?.let {
            extPhone = it.groupValues[1]
        }

        // Split speech by logical connectors
        val parts = normalized.split(Regex("[,]|\\band\\b|\\baur\\b|\\bmattu\\b|\\bऔर\\b|\\bಮತ್ತು\\b"))

        for (part in parts) {
            val trimmedPart = part.trim()
            if (trimmedPart.isEmpty()) continue

            // Check if this part is strictly about customer metadata
            if (trimmedPart.contains("customer") || trimmedPart.contains("phone") || trimmedPart.contains("mobile")) {
                continue
            }

            var parsedQty = 1.0
            var parsedUnit = "piece"
            var parsedProd: String? = null
            var parsedAmount: Double? = null

            // Extract price limit ("for 20 rupees", "20 rupees sugar")
            val priceLimitRegex = Regex("(?:for|at|rs|₹|ರೂಪಾಯಿ|ರೊಕ್ಕ)\\s*(\\d+)")
            val priceLimitMatch = priceLimitRegex.find(trimmedPart) ?: Regex("(\\d+)\\s*(?:rupees|rupee|rs|inr|ರೂಪಾಯಿ)").find(trimmedPart)
            if (priceLimitMatch != null) {
                parsedAmount = priceLimitMatch.groupValues[1].toDoubleOrNull()
            }

            // Look for numeric words or numbers
            val words = trimmedPart.split(Regex("\\s+"))
            var qtyFound = false

            val numberRegex = Regex("(\\d+(\\.\\d+)?)")
            val numberMatch = numberRegex.find(trimmedPart)
            if (numberMatch != null) {
                parsedQty = numberMatch.groupValues[1].toDouble()
                qtyFound = true
            }

            // Check word-based numbers
            for (w in words) {
                if (wordNumbers.containsKey(w)) {
                    parsedQty = wordNumbers[w]!!
                    qtyFound = true
                    break
                }
            }

            // Parse fractional helpers
            if (trimmedPart.contains("half") || trimmedPart.contains("adha") || trimmedPart.contains("ಅರ್ಧ") || trimmedPart.contains("ardha")) {
                parsedQty = 0.5
                qtyFound = true
            }
            if (trimmedPart.contains("quarter") || trimmedPart.contains("pavu") || trimmedPart.contains("ಕಾಲು") || trimmedPart.contains("kaalu")) {
                parsedQty = 0.25
                qtyFound = true
            }

            // Look for unit
            for (w in words) {
                val cleanedW = w.replace(Regex("[^a-zA-Zಅ-ಹ]"), "")
                if (unitsMapping.containsKey(cleanedW)) {
                    parsedUnit = unitsMapping[cleanedW]!!
                    break
                }
            }

            // Look for product match
            for (w in words) {
                val matched = productsMapping.entries.firstOrNull { trimmedPart.contains(it.key) }
                if (matched != null) {
                    parsedProd = matched.value
                    break
                }
            }

            // Fallback for custom items
            if (parsedProd == null && words.isNotEmpty()) {
                val cleanWords = words.filter {
                    !wordNumbers.containsKey(it) &&
                    !unitsMapping.containsKey(it) &&
                    !listOf("kg", "liter", "litre", "packet", "pack", "piece", "pieces", "give", "me", "de", "do", "kodi", "ಕೊಡಿ", "ದೇ", "for", "rupees", "rupee").contains(it) &&
                    !it.matches(Regex("\\d+(\\.\\d+)?"))
                }
                if (cleanWords.isNotEmpty()) {
                    parsedProd = cleanWords.joinToString(" ")
                }
            }

            if (parsedProd != null) {
                results.add(
                    ParsedItem(
                        product = parsedProd,
                        quantity = parsedQty,
                        unit = parsedUnit,
                        amount = parsedAmount,
                        customerName = extName,
                        customerPhone = extPhone
                    )
                )
            }
        }

        // If no product matches but we extracted customer details, return a meta token
        if (results.isEmpty() && (extName != null || extPhone != null)) {
            results.add(
                ParsedItem(
                    product = "customer_metadata",
                    quantity = 1.0,
                    unit = "piece",
                    amount = null,
                    customerName = extName,
                    customerPhone = extPhone
                )
            )
        }

        return results
    }

    /**
     * Local parser for inventory creation voice transcripts.
     */
    fun parseInventoryVoiceOffline(transcript: String): ParsedInventoryItem {
        val normalized = transcript.lowercase().trim()
        
        // Match selling price (rupees or rs)
        val priceRegex = Regex("(\\d+)\\s*(?:rupees|rupee|rs|inr|ರೂಪಾಯಿ|ರೊಕ್ಕ)")
        val priceMatch = priceRegex.find(normalized) ?: Regex("(?:for|at|rs|₹|ರೂಪಾಯಿ)\\s*(\\d+)").find(normalized)
        val price = priceMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: 50.0

        // Match unit
        val units = listOf("kg", "kilogram", "kilo", "litre", "liter", "piece", "pieces", "packet", "packets", "pack", "dozen")
        val matchedUnit = units.firstOrNull { normalized.contains(it) } ?: "kg"
        val standardUnit = when(matchedUnit) {
            "kilogram", "kilo" -> "kg"
            "liter" -> "litre"
            "pieces" -> "piece"
            "packets", "pack" -> "pack"
            else -> matchedUnit
        }

        // Extract product name by filtering out numbers and system terms
        val exclude = listOf("add", "new", "product", "item", "inventory", "stock", "to", "rupees", "rupee", "rs", "inr", "for", "at", "per", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "kg", "litre", "piece", "packet", "dozen", "a", "an", "the")
        val words = normalized.split(Regex("\\s+")).filter {
            !exclude.contains(it) && !it.matches(Regex("\\d+"))
        }
        val name = if (words.isNotEmpty()) words.joinToString(" ").replaceFirstChar { it.uppercase() } else "Voice Item"

        val category = when {
            name.contains("milk", true) || name.contains("butter", true) || name.contains("ghee", true) || name.contains("cheese", true) || name.contains("haalu", true) -> "Dairy"
            name.contains("tomato", true) || name.contains("onion", true) || name.contains("potato", true) || name.contains("carrot", true) || name.contains("aloo", true) -> "Vegetables"
            name.contains("apple", true) || name.contains("banana", true) || name.contains("orange", true) || name.contains("seb", true) || name.contains("kela", true) -> "Fruits"
            name.contains("bread", true) || name.contains("biscuit", true) || name.contains("cookies", true) || name.contains("bun", true) -> "Bakery"
            else -> "Grocery"
        }

        return ParsedInventoryItem(
            name = name,
            price = price,
            purchasePrice = price * 0.8, // assume 20% margin if not specified
            unit = standardUnit,
            gstRate = if (category == "Bakery") 0.18 else 0.05,
            category = category,
            aliases = name.lowercase()
        )
    }
}
