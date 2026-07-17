package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.*
import com.example.ui.theme.*
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.*
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ActiveBillingWorkspace(
    viewModel: BillingViewModel,
    products: List<Product>,
    customers: List<Customer>,
    cartItems: List<CartItem>,
    selectedCustomer: Customer?,
    discount: Double,
    paymentMode: String,
    onClose: () -> Unit,
    onCheckoutSuccess: (Int) -> Unit,
    onAddCustomerRequested: () -> Unit
) {
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600

    var selectedTab by remember { mutableStateOf(0) } // 0=Manual, 1=Voice, 2=Quick, 3=Barcode
    var mobileViewMode by remember { mutableStateOf("catalogue") } // "catalogue" or "cart" for mobile layout

    // Common Cart Math
    val subtotal = cartItems.sumOf { it.product.price * it.quantity }
    val tax = cartItems.sumOf { (it.product.price * it.quantity) * it.product.gstRate }
    val total = (subtotal + tax) - discount
    val formattedTotal = NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(total)

    // UPI Gateway dynamic QR modal trigger
    var showUpiQrDialog by remember { mutableStateOf(false) }

    // Manual Dialog Container representing full-screen billing
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AddShoppingCart,
                            contentDescription = "New Invoice",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "New Billing Session",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Close session")
                    }
                }

                // Workflow Tab Row Selection
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = EmeraldPrimary,
                    edgePadding = 12.dp,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = EmeraldPrimary
                        )
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Keyboard, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manual")
                        }}
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Mic, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Continuous Voice")
                        }}
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.TouchApp, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Quick Catalog")
                        }}
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.QrCodeScanner, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Barcode Scanner")
                        }}
                    )
                }

                // On Mobile: Add a sub-tab row to toggle between inputs and checkout summary
                if (!isTablet) {
                    TabRow(
                        selectedTabIndex = if (mobileViewMode == "catalogue") 0 else 1,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        contentColor = EmeraldPrimary
                    ) {
                        Tab(
                            selected = mobileViewMode == "catalogue",
                            onClick = { mobileViewMode = "catalogue" },
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.GridView, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("1. Browse Catalogue", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }}
                        )
                        Tab(
                            selected = mobileViewMode == "cart",
                            onClick = { mobileViewMode = "cart" },
                            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.ShoppingCart, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("2. Cart (${cartItems.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }}
                        )
                    }
                }

                // Main Workspace Layout
                val showLeftPane = isTablet || mobileViewMode == "catalogue"
                val showRightPane = isTablet || mobileViewMode == "cart"

                Row(modifier = Modifier.fillMaxSize()) {
                    // Left Column (Active Tab Interface)
                    if (showLeftPane) {
                        Column(
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                                .padding(16.dp)
                        ) {
                            when (selectedTab) {
                                0 -> ManualBillingTab(viewModel, products)
                                1 -> ContinuousVoiceTab(viewModel)
                                2 -> QuickTouchTab(viewModel, products)
                                3 -> BarcodeScannerTab(viewModel, products)
                            }
                        }
                    }

                    // Right Column (Persistent Cart Summary Pane)
                    if (showRightPane) {
                        Column(
                            modifier = if (isTablet) {
                                Modifier
                                    .width(360.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                    .padding(16.dp)
                            } else {
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(16.dp)
                            }
                        ) {
                            Text(
                                text = "Invoice Summary",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        // Customer Selection
                        Text("Assign Customer (Khata / Loyalty)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        var showCustomerDropdown by remember { mutableStateOf(false) }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showCustomerDropdown = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.Person, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = selectedCustomer?.name ?: "Walk-in (Standard)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Filled.ArrowDropDown, null)
                            }

                            DropdownMenu(
                                expanded = showCustomerDropdown,
                                onDismissRequest = { showCustomerDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Standard Walk-in Customer") },
                                    onClick = {
                                        viewModel.selectCustomer(null)
                                        showCustomerDropdown = false
                                    }
                                )
                                Divider()
                                customers.forEach { cust ->
                                    DropdownMenuItem(
                                        text = { Text("${cust.name} (${cust.phone}) - Bal: ₹${cust.creditBalance}") },
                                        onClick = {
                                            viewModel.selectCustomer(cust)
                                            showCustomerDropdown = false
                                        }
                                    )
                                }
                                Divider()
                                DropdownMenuItem(
                                    text = { Text("+ Register New Customer", color = EmeraldPrimary, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        showCustomerDropdown = false
                                        onAddCustomerRequested()
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Invoice Cart Items
                        Text("Cart Items (${cartItems.size})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))

                        if (cartItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                        RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "No items in cart",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(cartItems) { item ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.product.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                                Text("₹${item.product.price} / ${item.product.unit}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                                    .padding(2.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { viewModel.updateCartQuantity(item.product, item.quantity - 1.0) },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Filled.Remove, null, modifier = Modifier.size(12.dp))
                                                }
                                                Text(
                                                    text = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString(),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                                IconButton(
                                                    onClick = { viewModel.updateCartQuantity(item.product, item.quantity + 1.0) },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(12.dp))
                                                }
                                            }
                                            IconButton(onClick = { viewModel.removeFromCart(item.product) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Outlined.Delete, null, tint = RoseError, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Divider(modifier = Modifier.padding(vertical = 12.dp))

                        // Financial Ledger breakdowns
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            Text("₹${String.format("%.2f", subtotal)}", fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("GST Included", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            Text("₹${String.format("%.2f", tax)}", fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Applied Discount", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("₹${String.format("%.2f", discount)}", fontSize = 12.sp, color = RoseError)
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { viewModel.setDiscount(if (discount == 0.0) 25.0 else 0.0) },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(Icons.Filled.Edit, null, modifier = Modifier.size(12.dp), tint = EmeraldPrimary)
                                }
                            }
                        }

                        Divider(modifier = Modifier.padding(vertical = 8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Total Out", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(formattedTotal, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldPrimary)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Checkout Payment Options Grid
                        Text("Checkout Method", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        val paymentModes = listOf("Cash", "UPI", "Card", "Store Credit")
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.height(64.dp)
                        ) {
                            items(paymentModes) { mode ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (paymentMode == mode) EmeraldPrimary.copy(alpha = 0.15f) else Color.Transparent
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (paymentMode == mode) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .clickable { viewModel.setPaymentMode(mode) }
                                        .fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                                        Text(mode, fontSize = 11.sp, fontWeight = if (paymentMode == mode) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Collect Button CTA
                        Button(
                            onClick = {
                                if (paymentMode == "UPI") {
                                    showUpiQrDialog = true
                                } else {
                                    viewModel.checkoutBill(onCheckoutSuccess)
                                    onClose()
                                }
                            },
                            enabled = cartItems.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.PointOfSale, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Collect $formattedTotal", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    }
                }
            }
        }

    // --- DYNAMIC UPI QR POPUP CHECKOUT GATEWAY SHEET ---
    if (showUpiQrDialog) {
        val upiIdVal by viewModel.upiId.collectAsState()
        val merchantNameVal by viewModel.merchantName.collectAsState()
        val notePrefixVal by viewModel.notePrefix.collectAsState()

        val randBillId = remember { (100000..999999).random() }
        val upiPayload = remember(total, upiIdVal, merchantNameVal, notePrefixVal) {
            val amtStr = String.format("%.2f", total)
            "upi://pay?pa=$upiIdVal&pn=${URLEncoder.encode(merchantNameVal, "UTF-8")}&am=$amtStr&tn=${URLEncoder.encode("$notePrefixVal-INV-$randBillId", "UTF-8")}&cu=INR"
        }

        Dialog(onDismissRequest = { showUpiQrDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = "UPI Gateway",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Dynamic UPI QR Gateway",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 18.sp
                    )
                    Text(
                        "Scan to Pay Immediately",
                        fontSize = 12.sp,
                        color = Slate50.copy(alpha = 0.6f)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // QR Drawing Canvas Card Frame
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .size(210.dp)
                            .padding(8.dp)
                    ) {
                        DynamicQRCode(data = upiPayload, modifier = Modifier.fillMaxSize())
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Amount: ₹${String.format("%.2f", total)}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = EmeraldPrimary
                    )

                    Text(
                        text = "VPA: $upiIdVal",
                        fontSize = 11.sp,
                        color = Slate50.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Pulsing transaction simulator row
                    val pulseTransition = rememberInfiniteTransition()
                    val pulseScale by pulseTransition.animateFloat(
                        initialValue = 0.6f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1000, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .drawBehind {
                                    drawCircle(
                                        color = AmberAccent.copy(alpha = 0.3f),
                                        radius = size.minDimension / 2 * pulseScale * 3.5f
                                    )
                                }
                                .clip(CircleShape)
                                .background(AmberAccent)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Waiting for bank payment sync notification...",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberAccent
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            viewModel.checkoutBill(onCheckoutSuccess)
                            showUpiQrDialog = false
                            onClose()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Confirm Payment Manually", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = { showUpiQrDialog = false },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.6f))
                    ) {
                        Text("Go Back & Change Mode")
                    }
                }
            }
        }
    }
}

// --- TAB 0: MANUAL BILLING WORKFLOW ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualBillingTab(viewModel: BillingViewModel, products: List<Product>) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf("All", "Grocery", "Fruits", "Vegetables", "Dairy", "Bakery")

    // Quantity Selector Dialog State
    var selectedProductForQty by remember { mutableStateOf<Product?>(null) }
    var qtyInput by remember { mutableStateOf("1.0") }
    var amountInput by remember { mutableStateOf("") }
    var isAmountMode by remember { mutableStateOf(false) }

    // Speech-to-Text for search bar voice activation
    val speechRecognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    var isVoiceSearching by remember { mutableStateOf(false) }
    
    val searchSpeechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
    }

    val searchSpeechListener = remember {
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isVoiceSearching = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isVoiceSearching = false }
            override fun onError(error: Int) { isVoiceSearching = false }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    searchQuery = matches[0]
                }
                isVoiceSearching = false
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    LaunchedEffect(Unit) {
        speechRecognizer.setRecognitionListener(searchSpeechListener)
    }

    val voicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            speechRecognizer.startListening(searchSpeechIntent)
        }
    }

    val filtered = products.filter {
        val matchesCategory = (selectedCategory == "All" || it.category == selectedCategory)
        val query = searchQuery.lowercase()
        val matchesQuery = searchQuery.isEmpty() || 
                           it.name.lowercase().contains(query) || 
                           it.aliases.lowercase().contains(query) ||
                           it.id.toString() == query
        matchesCategory && matchesQuery
    }

    val isDefaultScreen = searchQuery.isEmpty() && selectedCategory == "All"

    Column(
        modifier = if (isDefaultScreen) {
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxSize()
        }
    ) {
        Text(
            text = "Catalogue Inventory Search",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Search text field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search item, barcode, synonym...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                IconButton(
                    onClick = {
                        if (isVoiceSearching) {
                            speechRecognizer.stopListening()
                            isVoiceSearching = false
                        } else {
                            voicePermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isVoiceSearching) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = "Voice Search",
                        tint = if (isVoiceSearching) RoseError else EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = EmeraldPrimary,
                cursorColor = EmeraldPrimary
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category scroll strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Grid-based catalog products list
        if (isDefaultScreen) {
            // "Recently Used Products" & "Frequently Sold Products"
            Text(
                "Frequently Sold Products",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 6.dp)
            )
            val freqProducts = products.take(4) // standard popular items
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(140.dp)
            ) {
                items(freqProducts) { prod ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedProductForQty = prod
                                qtyInput = "1.0"
                                amountInput = String.format("%.2f", prod.price)
                                isAmountMode = false
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(prod.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("₹${prod.price} / ${prod.unit}", fontSize = 10.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                "Recently Used Products",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 6.dp)
            )
            val recentProducts = products.drop(4).take(4)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(140.dp)
            ) {
                items(recentProducts) { prod ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedProductForQty = prod
                                qtyInput = "1.0"
                                amountInput = String.format("%.2f", prod.price)
                                isAmountMode = false
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(prod.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("₹${prod.price} / ${prod.unit}", fontSize = 10.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            // Filtered Products list
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No matching catalog items found.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered) { prod ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedProductForQty = prod
                                    qtyInput = "1.0"
                                    amountInput = String.format("%.2f", prod.price)
                                    isAmountMode = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(prod.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = EmeraldPrimary.copy(alpha = 0.12f)),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                prod.category,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "Price: ₹${prod.price} / ${prod.unit} • Synonyms: ${prod.aliases}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    )
                                }
                                IconButton(onClick = {
                                    selectedProductForQty = prod
                                    qtyInput = "1.0"
                                    amountInput = String.format("%.2f", prod.price)
                                    isAmountMode = false
                                }) {
                                    Icon(Icons.Filled.AddCircle, tint = EmeraldPrimary, contentDescription = "Add", modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Interactive Quantity / Amount selector Dialog
    if (selectedProductForQty != null) {
        val prod = selectedProductForQty!!
        AlertDialog(
            onDismissRequest = { selectedProductForQty = null },
            title = { Text("Select Quantity: ${prod.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Unit Price: ₹${prod.price} per ${prod.unit}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Mode switch
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { isAmountMode = false },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (!isAmountMode) EmeraldPrimary.copy(alpha = 0.12f) else Color.Transparent
                            ),
                            border = BorderStroke(1.dp, if (!isAmountMode) EmeraldPrimary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("By Qty (${prod.unit})", fontSize = 12.sp, color = if (!isAmountMode) EmeraldPrimary else MaterialTheme.colorScheme.onSurface)
                        }

                        OutlinedButton(
                            onClick = { isAmountMode = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isAmountMode) EmeraldPrimary.copy(alpha = 0.12f) else Color.Transparent
                            ),
                            border = BorderStroke(1.dp, if (isAmountMode) EmeraldPrimary else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("By Amount (₹)", fontSize = 12.sp, color = if (isAmountMode) EmeraldPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    if (!isAmountMode) {
                        // Quantity input mode
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { newValue ->
                                qtyInput = newValue
                                val d = newValue.toDoubleOrNull() ?: 0.0
                                amountInput = String.format("%.2f", d * prod.price)
                            },
                            label = { Text("Enter Quantity in ${prod.unit}") },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Total Amount: ₹${amountInput}", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    } else {
                        // Amount input mode
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { newValue ->
                                amountInput = newValue
                                val d = newValue.toDoubleOrNull() ?: 0.0
                                val calculatedQty = if (prod.price > 0.0) d / prod.price else 0.0
                                qtyInput = String.format("%.3f", calculatedQty)
                            },
                            label = { Text("Enter Billing Amount (₹)") },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Calculated Quantity: ${qtyInput} ${prod.unit}", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalQty = qtyInput.toDoubleOrNull() ?: 1.0
                        if (finalQty > 0.0) {
                            viewModel.addToCart(prod, finalQty)
                        }
                        selectedProductForQty = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Add to Invoice")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedProductForQty = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// --- TAB 1: CONTINUOUS VOICE DICTATION BILLING ---
@Composable
fun ContinuousVoiceTab(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val isListening by viewModel.isListening.collectAsState()
    val isParsing by viewModel.isParsing.collectAsState()
    val voiceStatus by viewModel.voiceStatus.collectAsState()
    val liveParsedItems by viewModel.liveParsedItems.collectAsState()

    var spokenTextBuffer by remember { mutableStateOf("") }
    val userIntentListening = remember { mutableStateOf(false) }

    val speechRecognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
    }

    val recognitionListener = remember {
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                viewModel.setListeningState(true)
                spokenTextBuffer = ""
                viewModel.clearLiveParsedItems()
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (userIntentListening.value) {
                    speechRecognizer.startListening(speechIntent)
                } else {
                    viewModel.setListeningState(false)
                }
            }
            override fun onError(error: Int) {
                if (userIntentListening.value) {
                    speechRecognizer.startListening(speechIntent)
                } else {
                    viewModel.setListeningState(false)
                }
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val text = matches[0]
                    viewModel.parseVoiceDictation(text)
                    if (userIntentListening.value) {
                        speechRecognizer.startListening(speechIntent)
                    }
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    spokenTextBuffer = matches[0]
                    viewModel.parseVoiceLive(spokenTextBuffer)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    LaunchedEffect(Unit) {
        speechRecognizer.setRecognitionListener(recognitionListener)
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            userIntentListening.value = true
            speechRecognizer.startListening(speechIntent)
        } else {
            Toast.makeText(context, "Microphone permission required for voice billing", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            userIntentListening.value = false
            speechRecognizer.destroy()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Continuous AI Voice Assistant", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Speak items, quantities, and prices continuously in English, Hindi, or Kannada", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), textAlign = TextAlign.Center)

        Spacer(modifier = Modifier.height(24.dp))

        // Pulse wave mic button
        val infiniteTransition = rememberInfiniteTransition()
        val pulseScale by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            )
        )

        Box(
            modifier = Modifier
                .size(100.dp)
                .drawBehind {
                    if (isListening) {
                        drawCircle(
                            color = EmeraldPrimary.copy(alpha = 0.2f),
                            radius = size.minDimension / 2 * pulseScale
                        )
                    }
                }
                .clip(CircleShape)
                .background(if (isListening) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant)
                .clickable {
                    val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                        if (isListening) {
                            userIntentListening.value = false
                            speechRecognizer.stopListening()
                            viewModel.setListeningState(false)
                        } else {
                            userIntentListening.value = true
                            speechRecognizer.startListening(speechIntent)
                        }
                    } else {
                        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.MicNone,
                contentDescription = "Mic",
                tint = if (isListening) Color.White else EmeraldPrimary,
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (isListening) "LISTENING... SAY 'STOP' OR TAP TO FINISH" else "TAP MICROPHONE TO START",
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (isListening) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Live sound wave drawing
        AnimatedVisibility(visible = isListening) {
            val waveTransition = rememberInfiniteTransition()
            val phase by waveTransition.animateFloat(
                initialValue = 0f,
                targetValue = 2f * Math.PI.toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
            Canvas(modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)) {
                val w = size.width
                val h = size.height
                val p = Path()
                for (i in 0..40) {
                    val x = w * i / 40
                    val amp = 10.dp.toPx()
                    val angle = (i.toFloat() / 40) * 3f * Math.PI.toFloat() + phase
                    val y = h / 2 + Math.sin(angle.toDouble()).toFloat() * amp * Math.sin((i.toFloat() / 40) * Math.PI).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                drawPath(p, color = EmeraldPrimary, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Live transcription container
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
        ) {
            Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = if (isListening) {
                        spokenTextBuffer.ifEmpty { "Speak now (e.g., 'half kg tomato, 2 kg sugar, 1 milk...')" }
                    } else if (isParsing) {
                        "Analyzing semantic keywords using Gemini..."
                    } else {
                        voiceStatus ?: "Assistant ready. Offline fallbacks enabled."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

// --- TAB 2: QUICK TOUCH BILLING CATALOG GRID ---
@Composable
fun QuickTouchTab(viewModel: BillingViewModel, products: List<Product>) {
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    val categories = listOf("All", "Fruits", "Vegetables", "Grocery", "Dairy", "Bakery")

    val filtered = products.filter {
        selectedCategoryFilter == "All" || it.category == selectedCategoryFilter
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text("Quick Touch Entry", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))

        // Category scroll strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategoryFilter == cat,
                    onClick = { selectedCategoryFilter = cat },
                    label = { Text(cat, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No products in $selectedCategoryFilter", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered) { prod ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.addToCart(prod, 1.0) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(prod.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("₹${prod.price} / ${prod.unit}", fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = EmeraldPrimary.copy(alpha = 0.08f)),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    prod.category,
                                    fontSize = 8.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- TAB 3: BARCODE SCANNER SIMULATION ---
@Composable
fun BarcodeScannerTab(viewModel: BillingViewModel, products: List<Product>) {
    var barcodeInput by remember { mutableStateOf("") }
    var scanSuccessMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(scanSuccessMessage) {
        if (scanSuccessMessage != null) {
            kotlinx.coroutines.delay(2000)
            scanSuccessMessage = null
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("High-Speed Barcode Reader", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(16.dp))

        // High-tech Neon Laser simulator scan box
        Box(
            modifier = Modifier
                .size(width = 240.dp, height = 140.dp)
                .background(Color.Black, RoundedCornerShape(12.dp))
                .border(2.dp, EmeraldPrimary, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            // Neon scan laser line drawing
            val scannerTransition = rememberInfiniteTransition()
            val laserYOffset by scannerTransition.animateFloat(
                initialValue = -50f,
                targetValue = 50f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                )
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val y = size.height / 2 + laserYOffset.dp.toPx()
                drawLine(
                    color = EmeraldPrimary,
                    start = Offset(20f, y),
                    end = Offset(size.width - 20f, y),
                    strokeWidth = 3.dp.toPx()
                )
            }

            Icon(
                imageVector = Icons.Filled.QrCodeScanner,
                contentDescription = "Laser",
                tint = EmeraldPrimary.copy(alpha = 0.3f),
                modifier = Modifier.size(64.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Barcode manual / preset entry trigger
        OutlinedTextField(
            value = barcodeInput,
            onValueChange = { barcodeInput = it },
            label = { Text("Simulate Barcode / SKU Scan") },
            placeholder = { Text("e.g. 101, 102, 103...") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.width(240.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                val parsedCode = barcodeInput.toIntOrNull()
                val matchedProd = products.firstOrNull { it.id == parsedCode }
                if (matchedProd != null) {
                    viewModel.addToCart(matchedProd, 1.0)
                    scanSuccessMessage = "BEEP! Successfully scanned ${matchedProd.name} (+1.0 ${matchedProd.unit})"
                    barcodeInput = ""
                } else {
                    scanSuccessMessage = "ERROR: Barcode or SKU not found in inventory catalog."
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.width(240.dp)
        ) {
            Icon(Icons.Filled.Input, null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Simulate Barcode Trigger", fontWeight = FontWeight.Bold)
        }

        AnimatedVisibility(visible = scanSuccessMessage != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (scanSuccessMessage?.contains("ERROR") == true) RoseError.copy(alpha = 0.12f) else EmeraldPrimary.copy(alpha = 0.12f)
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = scanSuccessMessage ?: "",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (scanSuccessMessage?.contains("ERROR") == true) RoseError else EmeraldPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}
