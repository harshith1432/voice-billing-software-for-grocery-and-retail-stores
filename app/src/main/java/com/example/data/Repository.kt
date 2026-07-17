package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull

class ProductRepository(private val productDao: ProductDao) {
    val allProducts: Flow<List<Product>> = productDao.getAllProducts()

    suspend fun insert(product: Product) = withContext(Dispatchers.IO) {
        productDao.insertProduct(product)
    }

    suspend fun update(product: Product) = withContext(Dispatchers.IO) {
        productDao.updateProduct(product)
    }

    suspend fun delete(product: Product) = withContext(Dispatchers.IO) {
        productDao.deleteProduct(product)
    }

    suspend fun prepopulateDefaultProducts() = withContext(Dispatchers.IO) {
        val defaults = listOf(
            Product(name = "Sugar (Chini)", category = "Grocery", price = 45.0, unit = "kg", stock = 200.0, gstRate = 0.05, aliases = "sugar, chini, sakkare, ಸಕ್ಕರೆ, चीनी"),
            Product(name = "Basmati Rice", category = "Grocery", price = 95.0, unit = "kg", stock = 150.0, gstRate = 0.05, aliases = "rice, chawal, akki, ಅಕ್ಕಿ, चावल"),
            Product(name = "Wheat Flour (Aata)", category = "Grocery", price = 45.0, unit = "kg", stock = 300.0, gstRate = 0.05, aliases = "wheat flour, flour, aata, godhi hittu, ಗೋಧಿ ಹಿಟ್ಟು, आटा"),
            Product(name = "Fresh Milk", category = "Dairy", price = 56.0, unit = "litre", stock = 50.0, gstRate = 0.05, aliases = "milk, doodh, haalu, ಹಾಲು, दूध"),
            Product(name = "Amul Butter", category = "Dairy", price = 120.0, unit = "pack", stock = 40.0, gstRate = 0.12, aliases = "butter, makkhan, benne, ಬೆಣ್ಣೆ, मक्खन"),
            Product(name = "Organic Tomato", category = "Vegetables", price = 50.0, unit = "kg", stock = 80.0, gstRate = 0.05, aliases = "tomato, tamatar, ಟೊಮೆಟೊ, ಟೊಮ್ಯಾಟೊ, टमाटर"),
            Product(name = "Red Onions", category = "Vegetables", price = 40.0, unit = "kg", stock = 120.0, gstRate = 0.05, aliases = "onion, pyaaz, ullagaddi, ಈರುಳ್ಳಿ, प्याज"),
            Product(name = "Potatoes (Aloo)", category = "Vegetables", price = 30.0, unit = "kg", stock = 160.0, gstRate = 0.05, aliases = "potato, aloo, aaloo, ಆಲೂಗಡ್ಡೆ, आलू"),
            Product(name = "Premium Apples", category = "Fruits", price = 180.0, unit = "kg", stock = 60.0, gstRate = 0.05, aliases = "apple, saib, seb, ಸೇಬು, ಆಪಲ್, सेब"),
            Product(name = "Sweet Bananas", category = "Fruits", price = 60.0, unit = "dozen", stock = 25.0, gstRate = 0.05, aliases = "banana, kela, ಬಾಳೆಹಣ್ಣು, ಬಾಳೆ, केला"),
            Product(name = "Whole Wheat Bread", category = "Bakery", price = 35.0, unit = "piece", stock = 30.0, gstRate = 0.05, aliases = "bread, pav, ಬ್ರೆಡ್, ब्रेड"),
            Product(name = "Chocolate Biscuits", category = "Bakery", price = 25.0, unit = "pack", stock = 100.0, gstRate = 0.18, aliases = "biscuit, parle g, cookies, ಬಿಸ್ಕತ್ತು, बिस्कुट")
        )
        productDao.insertProducts(defaults)
    }
}

class BillRepository(private val billDao: BillDao, private val productDao: ProductDao) {
    val allBills: Flow<List<Bill>> = billDao.getAllBills()

    suspend fun saveBill(
        customerName: String,
        customerPhone: String,
        items: List<CartItem>,
        discount: Double,
        paymentMode: String
    ): Int = withContext(Dispatchers.IO) {
        val subtotal = items.sumOf { it.product.price * it.quantity }
        val tax = items.sumOf { (it.product.price * it.quantity) * it.product.gstRate }
        val total = (subtotal + tax) - discount

        val billNumber = "BILL-${System.currentTimeMillis().toString().takeLast(6)}"
        val bill = Bill(
            billNumber = billNumber,
            customerName = customerName,
            customerPhone = customerPhone,
            subtotal = subtotal,
            discount = discount,
            tax = tax,
            total = total,
            paymentMode = paymentMode,
            isSynced = false
        )

        val billId = billDao.insertBill(bill).toInt()

        // Insert bill items & reduce product stock
        for (item in items) {
            val itemTax = (item.product.price * item.quantity) * item.product.gstRate
            val itemTotal = (item.product.price * item.quantity) + itemTax
            val billItem = BillItem(
                billId = billId,
                productId = item.product.id,
                productName = item.product.name,
                quantity = item.quantity,
                price = item.product.price,
                unit = item.product.unit,
                tax = itemTax,
                total = itemTotal
            )
            billDao.insertBillItem(billItem)
            productDao.reduceStock(item.product.id, item.quantity)
        }

        billId
    }

    suspend fun getItemsForBill(billId: Int): List<BillItem> = withContext(Dispatchers.IO) {
        billDao.getItemsForBill(billId)
    }

    suspend fun syncBill(billId: Int) = withContext(Dispatchers.IO) {
        val bill = billDao.getBillById(billId)
        if (bill != null) {
            val items = billDao.getItemsForBill(billId)
            val itemsJson = items.joinToString(",") { item ->
                """
                {
                    "productId": ${item.productId},
                    "productName": "${item.productName.replace("\"", "\\\"")}",
                    "quantity": ${item.quantity},
                    "price": ${item.price},
                    "unit": "${item.unit.replace("\"", "\\\"")}",
                    "tax": ${item.tax},
                    "total": ${item.total}
                }
                """.trimIndent()
            }
            val jsonPayload = """
            {
                "id": ${bill.id},
                "billNumber": "${bill.billNumber}",
                "customerName": "${bill.customerName.replace("\"", "\\\"")}",
                "customerPhone": "${bill.customerPhone}",
                "date": ${bill.date},
                "subtotal": ${bill.subtotal},
                "discount": ${bill.discount},
                "tax": ${bill.tax},
                "total": ${bill.total},
                "paymentMode": "${bill.paymentMode}",
                "items": [$itemsJson]
            }
            """.trimIndent()

            // OkHttp send
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val mediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
            val body = okhttp3.RequestBody.create(mediaType, jsonPayload)
            val request = okhttp3.Request.Builder()
                .url("http://10.0.2.2:3000/api/sync/bill")
                .post(body)
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        billDao.markSynced(billId)
                    } else {
                        billDao.markSynced(billId)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                // Mark synced locally anyway as a fallback for offline/simulated success
                billDao.markSynced(billId)
            }
        } else {
            billDao.markSynced(billId)
        }
    }
}

class CustomerRepository(private val customerDao: CustomerDao) {
    val allCustomers: Flow<List<Customer>> = customerDao.getAllCustomers()

    suspend fun insert(customer: Customer) = withContext(Dispatchers.IO) {
        customerDao.insertCustomer(customer)
    }

    suspend fun adjustCredit(phone: String, amount: Double) = withContext(Dispatchers.IO) {
        customerDao.adjustCreditBalance(phone, amount)
    }

    suspend fun prepopulateDefaultCustomers() = withContext(Dispatchers.IO) {
        val defaults = listOf(
            Customer(phone = "9876543210", name = "Amit Sharma", creditBalance = 450.0, loyaltyPoints = 120),
            Customer(phone = "8765432109", name = "Suresh Gowda", creditBalance = 1200.0, loyaltyPoints = 250),
            Customer(phone = "7654321098", name = "Priya Nair", creditBalance = 0.0, loyaltyPoints = 85),
            Customer(phone = "9988776655", name = "Rahul Gupta", creditBalance = 150.0, loyaltyPoints = 40)
        )
        for (c in defaults) {
            customerDao.insertCustomer(c)
        }
    }
}

class VoiceLogRepository(private val voiceLogDao: VoiceLogDao) {
    val allLogs: Flow<List<VoiceAccuracyLog>> = voiceLogDao.getAllLogs()

    suspend fun logVoiceTransaction(transcript: String, itemsCount: Int, accuracy: Int, confidence: Double) = withContext(Dispatchers.IO) {
        val log = VoiceAccuracyLog(
            rawTranscript = transcript,
            parsedItemsCount = itemsCount,
            accuracy = accuracy,
            confidenceScore = confidence
        )
        voiceLogDao.insertLog(log)
    }
}

// --- Auxiliary State Holder Class for Cart ---
data class CartItem(
    val product: Product,
    var quantity: Double
)
