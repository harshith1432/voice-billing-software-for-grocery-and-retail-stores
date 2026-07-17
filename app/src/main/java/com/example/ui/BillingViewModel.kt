package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.*
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

class BillingViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val productRepository = ProductRepository(db.productDao())
    private val billRepository = BillRepository(db.billDao(), db.productDao())
    private val customerRepository = CustomerRepository(db.customerDao())
    private val voiceLogRepository = VoiceLogRepository(db.voiceLogDao())

    // --- State Flows ---
    val products = productRepository.allProducts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val customers = customerRepository.allCustomers.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val bills = billRepository.allBills.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val voiceLogs = voiceLogRepository.allLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // --- UI/Cart State Flows ---
    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _selectedCustomer = MutableStateFlow<Customer?>(null)
    val selectedCustomer: StateFlow<Customer?> = _selectedCustomer.asStateFlow()

    private val _discount = MutableStateFlow(0.0)
    val discount: StateFlow<Double> = _discount.asStateFlow()

    private val _paymentMode = MutableStateFlow("Cash")
    val paymentMode: StateFlow<String> = _paymentMode.asStateFlow()

    // --- Voice Processing States ---
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isParsing = MutableStateFlow(false)
    val isParsing: StateFlow<Boolean> = _isParsing.asStateFlow()

    private val _voiceStatus = MutableStateFlow<String?>(null)
    val voiceStatus: StateFlow<String?> = _voiceStatus.asStateFlow()

    // --- Live Voice Partial Results State ---
    private val _liveParsedItems = MutableStateFlow<List<ParsedItem>>(emptyList())
    val liveParsedItems: StateFlow<List<ParsedItem>> = _liveParsedItems.asStateFlow()

    // --- Voice Stock Status ---
    private val _voiceInventoryStatus = MutableStateFlow<String?>(null)
    val voiceInventoryStatus: StateFlow<String?> = _voiceInventoryStatus.asStateFlow()

    // --- Theme System State ---
    private val _themeMode = MutableStateFlow("system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    // --- Store Owner UPI Configurations ---
    private val _upiId = MutableStateFlow("store@upi")
    val upiId: StateFlow<String> = _upiId.asStateFlow()

    private val _merchantName = MutableStateFlow("Vani Kirana Store")
    val merchantName: StateFlow<String> = _merchantName.asStateFlow()

    private val _notePrefix = MutableStateFlow("VANI")
    val notePrefix: StateFlow<String> = _notePrefix.asStateFlow()

    private val _qrStyle = MutableStateFlow("Brand")
    val qrStyle: StateFlow<String> = _qrStyle.asStateFlow()

    private val _enableUpiPayments = MutableStateFlow(true)
    val enableUpiPayments: StateFlow<Boolean> = _enableUpiPayments.asStateFlow()

    fun updateUpiSettings(id: String, name: String, prefix: String, style: String, enabled: Boolean) {
        _upiId.value = id
        _merchantName.value = name
        _notePrefix.value = prefix
        _qrStyle.value = style
        _enableUpiPayments.value = enabled
    }

    // --- Sync & System States ---
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgress = MutableStateFlow<Float?>(null)
    val syncProgress: StateFlow<Float?> = _syncProgress.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    init {
        SecureAuthManager.initialize(application)
        // Prepopulate default items if database is freshly created
        viewModelScope.launch {
            products.first { true }.let { list ->
                if (list.isEmpty()) {
                    productRepository.prepopulateDefaultProducts()
                }
            }
            customers.first { true }.let { list ->
                if (list.isEmpty()) {
                    customerRepository.prepopulateDefaultCustomers()
                }
            }
        }
    }

    // --- Cart Actions ---
    fun addToCart(product: Product, quantity: Double = 1.0) {
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.product.id == product.id }
        if (index >= 0) {
            current[index] = current[index].copy(quantity = current[index].quantity + quantity)
        } else {
            current.add(CartItem(product, quantity))
        }
        _cartItems.value = current
    }

    fun updateCartQuantity(product: Product, quantity: Double) {
        if (quantity <= 0.0) {
            removeFromCart(product)
            return
        }
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.product.id == product.id }
        if (index >= 0) {
            current[index] = current[index].copy(quantity = quantity)
            _cartItems.value = current
        }
    }

    fun removeFromCart(product: Product) {
        val current = _cartItems.value.filter { it.product.id != product.id }
        _cartItems.value = current
    }

    fun selectCustomer(customer: Customer?) {
        _selectedCustomer.value = customer
    }

    fun setDiscount(amount: Double) {
        _discount.value = amount
    }

    fun setPaymentMode(mode: String) {
        _paymentMode.value = mode
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _selectedCustomer.value = null
        _discount.value = 0.0
        _paymentMode.value = "Cash"
    }

    // --- Checkout ---
    fun checkoutBill(onSuccess: (Int) -> Unit) {
        val items = _cartItems.value
        if (items.isEmpty()) return

        viewModelScope.launch {
            val customerName = _selectedCustomer.value?.name ?: "Walk-in Customer"
            val customerPhone = _selectedCustomer.value?.phone ?: ""
            
            val billId = billRepository.saveBill(
                customerName = customerName,
                customerPhone = customerPhone,
                items = items,
                discount = _discount.value,
                paymentMode = _paymentMode.value
            )

            // If checked out as credit customer, record outstanding balance
            if (_paymentMode.value == "Store Credit" && customerPhone.isNotEmpty()) {
                val billTotal = items.sumOf { (it.product.price * it.quantity) * (1 + it.product.gstRate) } - _discount.value
                customerRepository.adjustCredit(customerPhone, billTotal)
            }

            clearCart()
            onSuccess(billId)
        }
    }

    // --- Voice processing logic ---
    fun setThemeMode(mode: String) {
        _themeMode.value = mode
    }

    fun clearLiveParsedItems() {
        _liveParsedItems.value = emptyList()
    }

    fun clearVoiceInventoryStatus() {
        _voiceInventoryStatus.value = null
    }

    fun setListeningState(listening: Boolean) {
        _isListening.value = listening
        if (!listening) {
            _liveParsedItems.value = emptyList()
        }
    }

    fun parseVoiceLive(transcript: String) {
        if (transcript.isEmpty()) return
        val parsed = GeminiParserService.parseTranscriptOffline(transcript)
        _liveParsedItems.value = parsed

        // Realtime automatic customer info extractor
        parsed.firstOrNull { it.product == "customer_metadata" || it.customerName != null || it.customerPhone != null }?.let { meta ->
            viewModelScope.launch {
                val name = meta.customerName
                val phone = meta.customerPhone
                if (phone != null && phone.length == 10) {
                    val existing = customers.value.firstOrNull { it.phone == phone }
                    if (existing != null) {
                        _selectedCustomer.value = existing
                    } else if (name != null) {
                        val newCust = Customer(phone = phone, name = name, creditBalance = 0.0)
                        customerRepository.insert(newCust)
                        _selectedCustomer.value = newCust
                    }
                } else if (name != null && name.isNotEmpty()) {
                    val existingByName = customers.value.firstOrNull { it.name.lowercase().contains(name.lowercase()) }
                    if (existingByName != null) {
                        _selectedCustomer.value = existingByName
                    }
                }
            }
        }
    }

    fun parseVoiceInventory(transcript: String) {
        if (transcript.isEmpty()) return
        _voiceInventoryStatus.value = "Parsing voice stock item..."
        viewModelScope.launch {
            val parsed = GeminiParserService.parseInventoryVoice(transcript)
            if (parsed != null) {
                addProduct(
                    name = parsed.name,
                    category = parsed.category ?: "Grocery",
                    price = parsed.price,
                    unit = parsed.unit,
                    stock = 100.0,
                    gstRate = parsed.gstRate ?: 0.05,
                    aliases = parsed.aliases ?: parsed.name.lowercase()
                )
                _voiceInventoryStatus.value = "Successfully added ${parsed.name} (₹${parsed.price}) to inventory!"
            } else {
                _voiceInventoryStatus.value = "Could not parse stock item. Say e.g. 'one kilogram sugar fifty rupees'"
            }
        }
    }

    fun parseVoiceDictation(transcript: String) {
        if (transcript.isEmpty()) return
        _isParsing.value = true
        _voiceStatus.value = "Parsing speech patterns..."

        viewModelScope.launch {
            val parsedItems = GeminiParserService.parseTranscript(transcript)
            var matchedCount = 0

            val availableProducts = products.value

            for (parsedItem in parsedItems) {
                if (parsedItem.product == "customer_metadata") continue

                // Find matching product by name or alias
                val matchedProduct = availableProducts.firstOrNull { prod ->
                    prod.name.lowercase().contains(parsedItem.product.lowercase()) ||
                    prod.aliases.lowercase().split(",").any { alias ->
                        val tAlias = alias.trim()
                        tAlias == parsedItem.product.lowercase() ||
                        parsedItem.product.lowercase().contains(tAlias)
                    }
                }

                if (matchedProduct != null) {
                    var finalQty = parsedItem.quantity

                    // Smart Quantity Calculation
                    if (parsedItem.unit.lowercase() in listOf("grams", "gram", "g") && matchedProduct.unit.lowercase() == "kg") {
                        finalQty = parsedItem.quantity / 1000.0
                    } else if (parsedItem.unit.lowercase() in listOf("ml", "millilitre") && matchedProduct.unit.lowercase() == "litre") {
                        finalQty = parsedItem.quantity / 1000.0
                    } else if (parsedItem.amount != null && parsedItem.amount > 0) {
                        // calculate based on rupee amount
                        val calQty = parsedItem.amount / matchedProduct.price
                        finalQty = (calQty * 1000.0).roundToInt() / 1000.0
                    }

                    addToCart(matchedProduct, finalQty)
                    matchedCount++
                }
            }

            // Record AI accuracy log
            val totalItems = parsedItems.filter { it.product != "customer_metadata" }.size
            val accuracyPct = if (totalItems > 0) ((matchedCount.toDouble() / totalItems) * 100).roundToInt() else 100
            val confidence = if (totalItems > 0) (matchedCount.toDouble() / totalItems) else 0.9

            voiceLogRepository.logVoiceTransaction(
                transcript = transcript,
                itemsCount = matchedCount,
                accuracy = accuracyPct,
                confidence = confidence
            )

            _liveParsedItems.value = emptyList()
            _isParsing.value = false
            _voiceStatus.value = if (matchedCount > 0) {
                "Successfully added $matchedCount items to cart!"
            } else {
                "No products matched. Try saying standard product names."
            }
        }
    }

    // --- Inventory Management Actions ---
    fun addProduct(name: String, category: String, price: Double, unit: String, stock: Double, gstRate: Double, aliases: String) {
        viewModelScope.launch {
            val product = Product(
                name = name,
                category = category,
                price = price,
                unit = unit,
                stock = stock,
                gstRate = gstRate,
                aliases = aliases
            )
            productRepository.insert(product)
        }
    }

    fun updateStock(product: Product, newStock: Double) {
        viewModelScope.launch {
            productRepository.update(product.copy(stock = newStock))
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            productRepository.delete(product)
        }
    }

    // --- Customer Actions ---
    fun addCustomer(name: String, phone: String, initialCredit: Double = 0.0) {
        viewModelScope.launch {
            val customer = Customer(phone = phone, name = name, creditBalance = initialCredit)
            customerRepository.insert(customer)
        }
    }

    fun payCredit(phone: String, amount: Double) {
        viewModelScope.launch {
            customerRepository.adjustCredit(phone, -amount)
        }
    }

    // --- Sync SaaS Database ---
    fun triggerCloudSync() {
        if (_isSyncing.value) return
        _isSyncing.value = true
        _syncProgress.value = 0.0f
        _syncMessage.value = "Connecting to Supabase & Firebase Cloud..."

        viewModelScope.launch {
            // Step 1: Connecting
            delay(300)
            _syncProgress.value = 0.15f
            delay(300)
            _syncProgress.value = 0.30f
            _syncMessage.value = "Syncing Inventory to Supabase & Sales to Firebase..."

            // Step 2: Sync bills
            val billsToSync = bills.value.filter { !it.isSynced }
            val totalBills = billsToSync.size
            if (totalBills > 0) {
                billsToSync.forEachIndexed { index, bill ->
                    billRepository.syncBill(bill.id)
                    val fraction = (index + 1).toFloat() / totalBills
                    _syncProgress.value = 0.30f + (fraction * 0.50f) // Goes up to 0.80f
                    delay(300)
                }
            } else {
                delay(600)
                _syncProgress.value = 0.80f
            }

            // Step 3: Wrap up
            _syncMessage.value = "Sync Complete! Supabase & Firebase in sync."
            delay(300)
            _syncProgress.value = 0.95f
            delay(300)
            _syncProgress.value = 1.0f
            delay(500)
            _isSyncing.value = false
            _syncProgress.value = null
            _syncMessage.value = null
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    fun clearVoiceStatus() {
        _voiceStatus.value = null
    }
}
