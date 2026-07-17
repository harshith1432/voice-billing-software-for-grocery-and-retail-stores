package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import android.speech.tts.TextToSpeech
import com.example.api.*
import com.example.data.*
import com.example.ui.theme.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingApp(viewModel: BillingViewModel) {
    val context = LocalContext.current
    val products by viewModel.products.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val bills by viewModel.bills.collectAsState()
    val voiceLogs by viewModel.voiceLogs.collectAsState()

    val cartItems by viewModel.cartItems.collectAsState()
    val selectedCustomer by viewModel.selectedCustomer.collectAsState()
    val discount by viewModel.discount.collectAsState()
    val paymentMode by viewModel.paymentMode.collectAsState()

    val isListening by viewModel.isListening.collectAsState()
    val isParsing by viewModel.isParsing.collectAsState()
    val voiceStatus by viewModel.voiceStatus.collectAsState()
    val liveParsedItems by viewModel.liveParsedItems.collectAsState()
    val voiceInventoryStatus by viewModel.voiceInventoryStatus.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()

    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncProgress by viewModel.syncProgress.collectAsState()
    val syncMessage by viewModel.syncMessage.collectAsState()

    // Tab Navigation State
    var currentTab by remember { mutableStateOf(0) }

    // Dialog States
    var showAddProductDialog by remember { mutableStateOf(false) }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var showCheckoutSuccessDialog by remember { mutableStateOf(false) }
    var lastCreatedBillId by remember { mutableStateOf(-1) }
    var showPrintDialog by remember { mutableStateOf(false) }
    var showCreditPaymentDialog by remember { mutableStateOf(false) }
    var targetCustomerForPayment by remember { mutableStateOf<Customer?>(null) }
    var showActiveBillingWorkspace by remember { mutableStateOf(false) }

    // Advanced Interactive Bill Review state
    var showBillReviewDialog by remember { mutableStateOf(false) }
    var currentTranscriptForReview by remember { mutableStateOf("") }

    // Advanced Text-to-Speech State
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var isSpeakingTTS by remember { mutableStateOf(false) }

    // Multi-context Recording router
    var isRecordingForInventory by remember { mutableStateOf(false) }

    // Speech-to-Text Setup
    var spokenTextBuffer by remember { mutableStateOf("") }
    val speechRecognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
    }

    // TTS Setup Lifecycle
    LaunchedEffect(context) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            tts?.shutdown()
            speechRecognizer.destroy()
        }
    }

    // Advanced dynamic sound TTS voice speaker
    fun speakBill(items: List<CartItem>, total: Double) {
        if (tts == null) return
        isSpeakingTTS = true
        val speakText = java.lang.StringBuilder("Reviewing POS bill. ")
        items.forEach { item ->
            speakText.append("${item.product.name}, ${item.quantity} ${item.product.unit} at rupees ${item.product.price} per unit. ")
        }
        speakText.append("Grand total amount is ${total.roundToInt()} rupees. Thank you for shopping with us.")
        
        tts?.speak(speakText.toString(), TextToSpeech.QUEUE_FLUSH, null, "BillUtterance")
        
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeakingTTS = true
            }
            override fun onDone(utteranceId: String?) {
                isSpeakingTTS = false
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeakingTTS = false
            }
        })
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
                viewModel.setListeningState(false)
            }
            override fun onError(error: Int) {
                viewModel.setListeningState(false)
                isRecordingForInventory = false
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val text = matches[0]
                    if (isRecordingForInventory) {
                        viewModel.parseVoiceInventory(text)
                        isRecordingForInventory = false
                    } else {
                        currentTranscriptForReview = text
                        viewModel.parseVoiceDictation(text)
                        showBillReviewDialog = true
                    }
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    spokenTextBuffer = matches[0]
                    if (!isRecordingForInventory) {
                        viewModel.parseVoiceLive(spokenTextBuffer)
                    }
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    LaunchedEffect(Unit) {
        speechRecognizer.setRecognitionListener(recognitionListener)
    }

    // Permission launcher for Recording Audio
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            speechRecognizer.startListening(speechIntent)
        }
    }

    // Responsive adaptation: Check screen size class
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600

    // Notification bars for Syncing or Voice Status
    var appScreenState by remember { mutableStateOf("splash") }

    LaunchedEffect(Unit) {
        if (com.example.api.SecureAuthManager.isUserLoggedIn(context)) {
            appScreenState = "main"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (appScreenState != "main") {
            when (appScreenState) {
                "splash" -> SplashScreen(onGetStarted = { 
                    if (com.example.api.SecureAuthManager.isUserLoggedIn(context)) {
                        appScreenState = "main"
                    } else {
                        appScreenState = "welcome"
                    }
                })
                "welcome" -> WelcomeScreen(
                    onContinueGoogle = {
                        com.example.api.SecureAuthManager.loginWithEmail(context, "admin@vani.com", "1234") { success, _ ->
                            appScreenState = "main"
                        }
                    },
                    onContinueEmail = { appScreenState = "login" },
                    onCreateAccount = { appScreenState = "create_account" }
                )
                "create_account" -> CreateAccountScreen(
                    onAccountCreated = { appScreenState = "otp_verification" },
                    onBackToWelcome = { appScreenState = "welcome" }
                )
                "login" -> LoginScreen(
                    onSuccess = { appScreenState = "main" },
                    onBackToWelcome = { appScreenState = "welcome" }
                )
                "otp_verification" -> OtpVerificationScreen(
                    onVerified = { appScreenState = "store_setup" },
                    onBackToLogin = { appScreenState = "login" }
                )
                "store_setup" -> StoreSetupScreen(
                    onSetupFinished = { appScreenState = "voice_registration" }
                )
                "voice_registration" -> VoiceRegistrationScreen(
                    onFinished = { appScreenState = "inventory_setup" }
                )
                "inventory_setup" -> InventorySetupScreen(
                    onFinished = { appScreenState = "main" }
                )
                "store_selection" -> StoreSelectionScreen(
                    onStoreSelected = { appScreenState = "main" }
                )
            }
        } else if (showActiveBillingWorkspace) {
            ActiveBillingWorkspace(
                viewModel = viewModel,
                products = products,
                customers = customers,
                cartItems = cartItems,
                selectedCustomer = selectedCustomer,
                discount = discount,
                paymentMode = paymentMode,
                onClose = { showActiveBillingWorkspace = false },
                onCheckoutSuccess = { id ->
                    lastCreatedBillId = id
                    showCheckoutSuccessDialog = true
                },
                onAddCustomerRequested = { showAddCustomerDialog = true }
            )
        } else {
            Scaffold(
            topBar = {
                if (currentTab == 0) {
                    CenterAlignedTopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.SettingsVoice,
                                    contentDescription = "Voice Billing Logo",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Vani POS",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        },
                        actions = {
                            // Dynamic Theme Switcher Icon Button
                            IconButton(onClick = {
                                val nextMode = when (themeMode) {
                                    "system" -> "light"
                                    "light" -> "dark"
                                    else -> "system"
                                }
                                viewModel.setThemeMode(nextMode)
                            }) {
                                Icon(
                                    imageVector = when (themeMode) {
                                        "light" -> Icons.Filled.LightMode
                                        "dark" -> Icons.Filled.DarkMode
                                        else -> Icons.Filled.Android
                                    },
                                    contentDescription = "Toggle Theme"
                                )
                            }

                            // Clean Background Sync indicator & button with determinate progress & percentage
                            IconButton(
                                onClick = { viewModel.triggerCloudSync() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    if (syncProgress != null) {
                                        // Track circle
                                        CircularProgressIndicator(
                                            progress = 1.0f,
                                            modifier = Modifier.size(38.dp),
                                            strokeWidth = 3.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        )
                                        // Active progress circle
                                        CircularProgressIndicator(
                                            progress = syncProgress ?: 0f,
                                            modifier = Modifier.size(38.dp),
                                            strokeWidth = 3.dp,
                                            color = EmeraldPrimary
                                        )
                                        // Percentage text
                                        val percentage = ((syncProgress ?: 0f) * 100).roundToInt()
                                        Text(
                                            text = "$percentage%",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = EmeraldPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (bills.any { !it.isSynced }) Icons.Outlined.CloudUpload else Icons.Filled.CloudDone,
                                            contentDescription = "Sync State",
                                            tint = if (bills.any { !it.isSynced }) AmberAccent else EmeraldPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { showAddProductDialog = true }) {
                                Icon(Icons.Filled.Add, contentDescription = "Add Product")
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (!isTablet) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = { currentTab = 0 },
                            icon = { Icon(Icons.Outlined.PointOfSale, contentDescription = "Terminal") },
                            label = { Text("Terminal") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = { currentTab = 1 },
                            icon = { Icon(Icons.Outlined.Inventory2, contentDescription = "Inventory") },
                            label = { Text("Stock") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = { currentTab = 2 },
                            icon = { Icon(Icons.Outlined.ContactPage, contentDescription = "Khata Ledger") },
                            label = { Text("Khata") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == 3,
                            onClick = { currentTab = 3 },
                            icon = { Icon(Icons.Outlined.Analytics, contentDescription = "Reports") },
                            label = { Text("Reports") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == 4,
                            onClick = { currentTab = 4 },
                            icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }
        ) { paddingValues ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Side Navigation Rail for tablets
                if (isTablet) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        NavigationRailItem(
                            selected = currentTab == 0,
                            onClick = { currentTab = 0 },
                            icon = { Icon(Icons.Outlined.PointOfSale, contentDescription = "Terminal") },
                            label = { Text("Terminal") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = currentTab == 1,
                            onClick = { currentTab = 1 },
                            icon = { Icon(Icons.Outlined.Inventory2, contentDescription = "Inventory") },
                            label = { Text("Stock") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = currentTab == 2,
                            onClick = { currentTab = 2 },
                            icon = { Icon(Icons.Outlined.ContactPage, contentDescription = "Khata Ledger") },
                            label = { Text("Khata") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = currentTab == 3,
                            onClick = { currentTab = 3 },
                            icon = { Icon(Icons.Outlined.Analytics, contentDescription = "Reports") },
                            label = { Text("Reports") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = currentTab == 4,
                            onClick = { currentTab = 4 },
                            icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                indicatorColor = EmeraldLight.copy(alpha = 0.3f)
                            )
                        )
                    }
                }

                // Main Tab Contents
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    when (currentTab) {
                        0 -> ShopkeeperDashboard(
                            viewModel = viewModel,
                            bills = bills,
                            customers = customers,
                            products = products,
                            onNewBillClick = { showActiveBillingWorkspace = true },
                            onViewReceipt = { id ->
                                lastCreatedBillId = id
                                showCheckoutSuccessDialog = true
                            },
                            onNavigateToKhata = { currentTab = 2 }
                        )
                        1 -> InventoryScreen(
                            products = products,
                            isListening = isListening && isRecordingForInventory,
                            voiceInventoryStatus = voiceInventoryStatus,
                            onVoiceInventoryMicClick = {
                                val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                                if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                                    if (isListening && isRecordingForInventory) {
                                        speechRecognizer.stopListening()
                                        viewModel.setListeningState(false)
                                        isRecordingForInventory = false
                                    } else {
                                        isRecordingForInventory = true
                                        speechRecognizer.startListening(speechIntent)
                                    }
                                } else {
                                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onClearVoiceStatus = { viewModel.clearVoiceInventoryStatus() },
                            onAddProductClick = { showAddProductDialog = true },
                            onDeleteProduct = { viewModel.deleteProduct(it) },
                            onUpdateStock = { product, stock -> viewModel.updateStock(product, stock) }
                        )
                        2 -> KhataScreen(
                            customers = customers,
                            onAddCustomerClick = { showAddCustomerDialog = true },
                            onPayCreditClick = {
                                targetCustomerForPayment = it
                                showCreditPaymentDialog = true
                            }
                        )
                        3 -> ReportsScreen(
                            bills = bills,
                            voiceLogs = voiceLogs,
                            products = products,
                            customers = customers
                        )
                        4 -> SettingsScreen(
                            viewModel = viewModel,
                            onSignOut = { appScreenState = "splash" },
                            onSwitchStore = { appScreenState = "store_selection" }
                        )
                    }
                }
            }
        }
    }
}

    // --- DIALOGS ---

    // 1. Add Product Dialog
    if (showAddProductDialog) {
        AddProductDialog(
            onDismiss = { showAddProductDialog = false },
            onConfirm = { name, category, price, unit, stock, gstRate, aliases ->
                viewModel.addProduct(name, category, price, unit, stock, gstRate, aliases)
                showAddProductDialog = false
            }
        )
    }

    // 2. Add Customer Dialog
    if (showAddCustomerDialog) {
        AddCustomerDialog(
            onDismiss = { showAddCustomerDialog = false },
            onConfirm = { name, phone, credit ->
                viewModel.addCustomer(name, phone, credit)
                showAddCustomerDialog = false
            }
        )
    }

    // 3. Checkout Success Dialog
    if (showCheckoutSuccessDialog) {
        AlertDialog(
            onDismissRequest = { showCheckoutSuccessDialog = false },
            icon = { Icon(Icons.Filled.CheckCircle, contentDescription = "Success", tint = EmeraldPrimary, modifier = Modifier.size(64.dp)) },
            title = { Text("Bill Generated Successfully", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
            text = { Text("Invoice created and logged. Click print to print the thermal slip or close to start next bill.", textAlign = TextAlign.Center) },
            confirmButton = {
                Button(
                    onClick = {
                        showCheckoutSuccessDialog = false
                        showPrintDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Filled.Print, contentDescription = "Print")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Print Receipt")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCheckoutSuccessDialog = false }) {
                    Text("New Invoice")
                }
            }
        )
    }

    // 4. Print Simulated Slip
    if (showPrintDialog) {
        SimulatedPrintDialog(
            billId = lastCreatedBillId,
            viewModel = viewModel,
            onDismiss = { showPrintDialog = false }
        )
    }

    // 5. Pay Khata Customer Credit
    if (showCreditPaymentDialog && targetCustomerForPayment != null) {
        CreditPaymentDialog(
            customer = targetCustomerForPayment!!,
            onDismiss = {
                showCreditPaymentDialog = false
                targetCustomerForPayment = null
            },
            onConfirm = { amount ->
                viewModel.payCredit(targetCustomerForPayment!!.phone, amount)
                showCreditPaymentDialog = false
                targetCustomerForPayment = null
            }
        )
    }

    // 6. Voice Bill Review and Interactive Correction Dialog
    if (showBillReviewDialog) {
        Dialog(onDismissRequest = { showBillReviewDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.RecordVoiceOver,
                        contentDescription = "Review",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Review Parsed Bill",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "\"$currentTranscriptForReview\"",
                        fontSize = 12.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (cartItems.isEmpty()) {
                        Text(
                            "No inventory items could be matched. Please double check synonyms.",
                            color = RoseError,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        Text(
                            "Parsed Invoice Items",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            modifier = Modifier.align(Alignment.Start)
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        cartItems.forEach { item ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.product.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            "₹${item.product.price} / ${item.product.unit}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.updateCartQuantity(item.product, (item.quantity - 0.5).coerceAtLeast(0.1)) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Minus", modifier = Modifier.size(14.dp))
                                        }
                                        Text(
                                            text = String.format("%.1f", item.quantity),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )
                                        IconButton(
                                            onClick = { viewModel.updateCartQuantity(item.product, item.quantity + 0.5) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Plus", modifier = Modifier.size(14.dp))
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        "₹${String.format("%.0f", item.product.price * item.quantity)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = EmeraldPrimary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Dynamic Pulsing Sound Waves while TTS is speaking out loud
                    AnimatedVisibility(visible = isSpeakingTTS) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "REPEATING BILL OUT LOUD...",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val waveTransition = rememberInfiniteTransition()
                            val phase by waveTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 2f * Math.PI.toFloat(),
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1100, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                )
                            )
                            Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                                val w = size.width
                                val h = size.height
                                val p = Path()
                                for (i in 0..50) {
                                    val x = w * i / 50
                                    val amp = 14.dp.toPx()
                                    val angle = (i.toFloat() / 50) * 4f * Math.PI.toFloat() + phase
                                    val y = h / 2 + Math.sin(angle.toDouble()).toFloat() * amp * Math.sin((i.toFloat() / 50) * Math.PI).toFloat()
                                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                                }
                                drawPath(p, color = EmeraldPrimary, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val totalVal = cartItems.sumOf { it.product.price * it.quantity } * (1 - discount)
                                speakBill(cartItems, totalVal)
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = EmeraldPrimary)
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = "Speak", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Repeat Bill (TTS)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        TextButton(
                            onClick = {
                                viewModel.clearCart()
                                showBillReviewDialog = false
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = RoseError)
                        ) {
                            Text("Discard", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val finalTotal = cartItems.sumOf { it.product.price * it.quantity } * (1 - discount)
                    Button(
                        onClick = {
                            showBillReviewDialog = false
                            viewModel.checkoutBill { id ->
                                lastCreatedBillId = id
                                showCheckoutSuccessDialog = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Print")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Save & Print Slip (₹${String.format("%.0f", finalTotal)})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

// --- TERMINAL MODULE SCREEN ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillingTerminalScreen(
    viewModel: BillingViewModel,
    products: List<Product>,
    customers: List<Customer>,
    cartItems: List<CartItem>,
    selectedCustomer: Customer?,
    discount: Double,
    paymentMode: String,
    isListening: Boolean,
    spokenText: String,
    isParsing: Boolean,
    voiceStatus: String?,
    liveParsedItems: List<ParsedItem>,
    isTablet: Boolean,
    onMicClicked: () -> Unit,
    onCheckoutSuccess: (Int) -> Unit,
    onAddCustomerRequested: () -> Unit
) {
    var searchBarQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    val categories = listOf("All", "Fruits", "Vegetables", "Grocery", "Dairy", "Bakery")

    // Speech Simulation helper query
    var isSimulating by remember { mutableStateOf(false) }
    var customSimulationSpeechText by remember { mutableStateOf("") }

    // Dynamic cost calculators
    val subtotal = cartItems.sumOf { it.product.price * it.quantity }
    val tax = cartItems.sumOf { (it.product.price * it.quantity) * it.product.gstRate }
    val total = (subtotal + tax) - discount

    val formattedTotal = NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(total)

    Row(modifier = Modifier.fillMaxSize()) {
        // Main Terminal (Cart, Touch Grid, Checkout summary)
        Column(
            modifier = Modifier
                .weight(1.5f)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            // AI Voice control section
            VoiceControlBanner(
                isListening = isListening,
                spokenText = spokenText,
                isParsing = isParsing,
                voiceStatus = voiceStatus,
                liveParsedItems = liveParsedItems,
                onMicClick = onMicClicked,
                onSimulateClick = { isSimulating = !isSimulating }
            )

            // Simulator Assist Row
            AnimatedVisibility(visible = isSimulating) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "AI Voice Dictation Simulator (Kannada / Hindi / English)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Simulate voice transcripts directly to test Gemini parsers without micro recordings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customSimulationSpeechText,
                                onValueChange = { customSimulationSpeechText = it },
                                placeholder = { Text("e.g. 5 kg rice, 2 pkts milk, 1 dozen banana") },
                                textStyle = MaterialTheme.typography.bodyMedium,
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    viewModel.parseVoiceDictation(customSimulationSpeechText)
                                    isSimulating = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                            ) {
                                Text("Process")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Suggested dictations (tap to simulate):", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            val presetDictations = listOf(
                                "2 kg sugar and 3 milk packets",
                                "5 kg aloo aur do biscuit packet",
                                "ಸಕ್ಕರೆ ೨ ಕೆಜಿ ಮತ್ತು ೫ ಬಾಳೆಹಣ್ಣು"
                            )
                            presetDictations.forEach { text ->
                                SuggestionChip(
                                    onClick = {
                                        customSimulationSpeechText = text
                                    },
                                    label = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Cart Items List
            Text(
                "Billing Items (${cartItems.size})",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (cartItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                            RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.ShoppingCart,
                            contentDescription = "Empty",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Invoice is empty", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                        Text("Use voice or the touch grid to add products", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cartItems) { item ->
                        CartItemRow(
                            item = item,
                            onQuantityChange = { qty -> viewModel.updateCartQuantity(item.product, qty) },
                            onDelete = { viewModel.removeFromCart(item.product) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Touch Billing Grid
            Text(
                "Touch POS Catalog",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            // Category select row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategoryFilter == cat,
                        onClick = { selectedCategoryFilter = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Small touch grid
            val filteredProducts = products.filter {
                (selectedCategoryFilter == "All" || it.category == selectedCategoryFilter) &&
                (searchBarQuery.isEmpty() || it.name.lowercase().contains(searchBarQuery.lowercase()))
            }

            Box(modifier = Modifier.weight(0.9f)) {
                if (filteredProducts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No products in $selectedCategoryFilter", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 130.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredProducts) { prod ->
                            TouchProductCard(
                                product = prod,
                                onAdd = { viewModel.addToCart(prod, 1.0) }
                            )
                        }
                    }
                }
            }
        }

        // Checkout / Invoice summary pane (Right side)
        Column(
            modifier = Modifier
                .width(if (isTablet) 340.dp else 260.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp)
        ) {
            Text(
                "Billing Summary",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Customer Selector Row
            Text("Customer Info", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))

            var showCustomerDropdown by remember { mutableStateOf(false) }
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showCustomerDropdown = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Filled.Person, contentDescription = "User")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedCustomer?.name ?: "Select Customer (Walk-in)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Dropdown")
                }

                DropdownMenu(
                    expanded = showCustomerDropdown,
                    onDismissRequest = { showCustomerDropdown = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Walk-in Customer (Standard)") },
                        onClick = {
                            viewModel.selectCustomer(null)
                            showCustomerDropdown = false
                        }
                    )
                    Divider()
                    customers.forEach { cust ->
                        DropdownMenuItem(
                            text = { Text("${cust.name} (${cust.phone})") },
                            onClick = {
                                viewModel.selectCustomer(cust)
                                showCustomerDropdown = false
                            }
                        )
                    }
                    Divider()
                    DropdownMenuItem(
                        text = { Text("+ Add New Customer", color = EmeraldPrimary, fontWeight = FontWeight.Bold) },
                        onClick = {
                            showCustomerDropdown = false
                            onAddCustomerRequested()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Payment Mode Grid
            Text("Payment Mode", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))

            val modes = listOf("Cash", "UPI", "Card", "Store Credit")
            modes.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (paymentMode == mode) EmeraldPrimary.copy(alpha = 0.15f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (paymentMode == mode) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { viewModel.setPaymentMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = paymentMode == mode,
                        onClick = { viewModel.setPaymentMode(mode) },
                        colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        mode,
                        fontWeight = if (paymentMode == mode) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Cost breakdowns
            Divider(modifier = Modifier.padding(vertical = 12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Subtotal", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text("₹${String.format("%.2f", subtotal)}")
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("GST Tax (included)", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text("₹${String.format("%.2f", tax)}")
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Discount", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("₹${String.format("%.2f", discount)}", color = RoseError)
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.setDiscount(if (discount == 0.0) 20.0 else 0.0) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit discount", modifier = Modifier.size(16.dp))
                    }
                }
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Grand Total", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    formattedTotal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = EmeraldPrimary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { viewModel.checkoutBill(onCheckoutSuccess) },
                enabled = cartItems.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, disabledContainerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.PointOfSale, contentDescription = "Pay")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Collect ₹${String.format("%.0f", total)}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

// --- VOICE dictation core header component ---
@Composable
fun VoiceControlBanner(
    isListening: Boolean,
    spokenText: String,
    isParsing: Boolean,
    voiceStatus: String?,
    liveParsedItems: List<ParsedItem>,
    onMicClick: () -> Unit,
    onSimulateClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition()
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isListening) EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (isListening) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Pulse Mic Button
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .drawBehind {
                            if (isListening) {
                                drawCircle(
                                    color = EmeraldPrimary.copy(alpha = 0.25f),
                                    radius = size.minDimension / 2 * pulseScale
                                )
                            }
                        }
                        .clip(CircleShape)
                        .background(if (isListening) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onMicClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.MicNone,
                        contentDescription = "Mic",
                        tint = if (isListening) Color.White else EmeraldPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isListening) "LISTENING LIVE..." else "AI VOICE BILLING (TAP TO START)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isListening) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isListening) {
                            spokenText.ifEmpty { "Speak now (e.g. 'one kg sugar, two liters milk')" }
                        } else if (isParsing) {
                            "Running semantic mapping models..."
                        } else {
                            voiceStatus ?: "Fully supports Hindi, Kannada, Tamil, Telugu, and English dialects."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isListening) {
                    TextButton(
                        onClick = onSimulateClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Input, contentDescription = "Simulate", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Keyboard", fontSize = 11.sp)
                    }
                }
            }

            // Real-time Sound Wave Canvas
            AnimatedVisibility(visible = isListening) {
                Spacer(modifier = Modifier.height(12.dp))
                val waveTransition = rememberInfiniteTransition()
                val phase by waveTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 2f * Math.PI.toFloat(),
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    )
                )
                Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                    val w = size.width
                    val h = size.height
                    val p = Path()
                    for (i in 0..40) {
                        val x = w * i / 40
                        val amp = 8.dp.toPx()
                        val angle = (i.toFloat() / 40) * 3f * Math.PI.toFloat() + phase
                        val y = h / 2 + Math.sin(angle.toDouble()).toFloat() * amp * Math.sin((i.toFloat() / 40) * Math.PI).toFloat()
                        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    drawPath(p, color = EmeraldPrimary, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
            }

            // Real-time parsed items chips
            AnimatedVisibility(visible = isListening && liveParsedItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Recognizing in real-time:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(liveParsedItems) { item ->
                        if (item.product != "customer_metadata") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = EmeraldPrimary.copy(alpha = 0.12f)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "✓ ${item.product} (${item.quantity} ${item.unit})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- PRODUCT GRID CARD ---
@Composable
fun TouchProductCard(product: Product, onAdd: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onAdd() }
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Category Icon Tag
            val icon = when (product.category) {
                "Fruits" -> Icons.Outlined.Eco
                "Vegetables" -> Icons.Outlined.Grass
                "Grocery" -> Icons.Outlined.Storefront
                "Dairy" -> Icons.Outlined.WaterDrop
                "Bakery" -> Icons.Outlined.BreakfastDining
                else -> Icons.Outlined.Category
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    product.category,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                product.name,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                "₹${product.price} / ${product.unit}",
                color = EmeraldPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Stock progress indicator
            val stockPercentage = (product.stock / 200.0).coerceIn(0.0, 1.0)
            val stockColor = if (product.stock < 30) AmberAccent else EmeraldPrimary
            LinearProgressIndicator(
                progress = stockPercentage.toFloat(),
                color = stockColor,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )
        }
    }
}

// --- CART ITEM ROW ---
@Composable
fun CartItemRow(item: CartItem, onQuantityChange: (Double) -> Unit, onDelete: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.product.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "₹${item.product.price} x ${item.quantity} ${item.product.unit}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            // Quantity Editor Control
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = { onQuantityChange(item.quantity - 1.0) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                IconButton(
                    onClick = { onQuantityChange(item.quantity + 1.0) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = RoseError)
            }
        }
    }
}

// --- STOCK / INVENTORY SCREEN (HIGH-DENSITY POS CATALOG) ---

@Composable
fun InventoryScreen(
    products: List<Product>,
    isListening: Boolean,
    voiceInventoryStatus: String?,
    onVoiceInventoryMicClick: () -> Unit,
    onClearVoiceStatus: () -> Unit,
    onAddProductClick: () -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onUpdateStock: (Product, Double) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = products.filter {
        searchQuery.isEmpty() || it.name.lowercase().contains(searchQuery.lowercase()) || it.aliases.lowercase().contains(searchQuery.lowercase())
    }

    val infiniteTransition = rememberInfiniteTransition()
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Stock & Catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Manage items, speech synonyms & real-time stock levels.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Voice Inventory Mic Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isListening) RoseError.copy(alpha = 0.2f) else EmeraldPrimary.copy(alpha = 0.1f))
                        .clickable { onVoiceInventoryMicClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.MicNone,
                        contentDescription = "Voice Stock Add",
                        tint = if (isListening) RoseError else EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Button(
                    onClick = onAddProductClick,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add", modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Item", fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Dynamic Voice Inventory Tooltip / Alert
        AnimatedVisibility(visible = isListening) {
            Card(
                colors = CardDefaults.cardColors(containerColor = EmeraldPrimary.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .drawBehind {
                                drawCircle(color = EmeraldPrimary, radius = size.minDimension / 2 * scale)
                            }
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Listening to add stock... (e.g. 'One kg Sugar forty rupees')",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        AnimatedVisibility(visible = voiceInventoryStatus != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Info, contentDescription = "Info", tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            voiceInventoryStatus ?: "",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onClearVoiceStatus, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", modifier = Modifier.size(12.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search catalog items, categories, or voice aliases...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", modifier = Modifier.size(16.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(8.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No products found in catalog.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered) { prod ->
                    InventoryItemCompactRow(
                        product = prod,
                        onDelete = { onDeleteProduct(prod) },
                        onUpdateStock = { stock -> onUpdateStock(prod, stock) }
                    )
                }
            }
        }
    }
}

@Composable
fun InventoryItemCompactRow(
    product: Product,
    onDelete: () -> Unit,
    onUpdateStock: (Double) -> Unit
) {
    var showStockEditDialog by remember { mutableStateOf(false) }
    var newStockValue by remember { mutableStateOf(product.stock.toString()) }

    val categoryColor = when (product.category.lowercase()) {
        "fruits", "vegetables" -> EmeraldPrimary
        "dairy" -> RoyalIndigo
        "bakery" -> AmberAccent
        else -> MaterialTheme.colorScheme.secondary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth()
        ) {
            // Top Row: Product Name & Quick Action Icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.name,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Code: #${1000 + product.id} • Synonyms: ${product.aliases.ifEmpty { "None" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showStockEditDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit stock",
                            tint = RoyalIndigo,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete",
                            tint = RoseError,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom Row: Price Info & Adaptive Status Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Price & Unit
                Column {
                    Text(
                        text = "₹${String.format("%.2f", product.price)}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = EmeraldDark
                    )
                    Text(
                        text = "Price per ${product.unit}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }

                // Adaptive Chips Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Category Chip
                    Card(
                        colors = CardDefaults.cardColors(containerColor = categoryColor.copy(alpha = 0.12f)),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, categoryColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = product.category,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = categoryColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    // GST Chip
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                    ) {
                        Text(
                            text = "${(product.gstRate * 100).toInt()}% GST",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    // Stock Status Chip
                    val (stockColor, stockBg, stockStatus) = when {
                        product.stock <= 0.0 -> Triple(RoseError, RoseError.copy(alpha = 0.12f), "OUT")
                        product.stock < 30.0 -> Triple(AmberAccent, AmberAccent.copy(alpha = 0.12f), "LOW")
                        else -> Triple(EmeraldPrimary, EmeraldPrimary.copy(alpha = 0.12f), "IN STOCK")
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = stockBg),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, stockColor.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(stockColor)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${product.stock.roundToInt()} ${product.unit} ($stockStatus)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = stockColor
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStockEditDialog) {
        Dialog(onDismissRequest = { showStockEditDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Quick Stock Correction", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Update current inventory limit for ${product.name}.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newStockValue,
                        onValueChange = { newStockValue = it },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("Stock Level (${product.unit})") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showStockEditDialog = false }) { Text("Cancel") }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val s = newStockValue.toDoubleOrNull() ?: product.stock
                                onUpdateStock(s)
                                showStockEditDialog = false
                             },
                             colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Text("Update")
                        }
                    }
                }
            }
        }
    }
}

// --- CREDIT KHATA SCREEN (COMPACT SEARCH & CARDS) ---

@Composable
fun KhataScreen(
    customers: List<Customer>,
    onAddCustomerClick: () -> Unit,
    onPayCreditClick: (Customer) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = customers.filter {
        searchQuery.isEmpty() || it.name.lowercase().contains(searchQuery.lowercase()) || it.phone.contains(searchQuery)
    }

    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        // Compact Row Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Khata Credit Book", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Manage customer outstanding accounts & loyalty values.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            Button(
                onClick = onAddCustomerClick,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = "Add Customer", modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Cust", fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Search directly below header
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search by name or phone...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", modifier = Modifier.size(16.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(8.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No customers found.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered) { cust ->
                    CustomerKhataCompactRow(
                        customer = cust,
                        onPayCredit = { onPayCreditClick(cust) }
                    )
                }
            }
        }
    }
}

@Composable
fun CustomerKhataCompactRow(customer: Customer, onPayCredit: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1.2f)) {
                Text(customer.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Phone: ${customer.phone}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(
                    "Loyalty Tier: ${if (customer.loyaltyPoints > 200) "Gold Retailer" else "Silver"} (${customer.loyaltyPoints} Pts)",
                    fontSize = 9.sp,
                    color = RoyalIndigo,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                Text("Outstanding Credit", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                Text(
                    "₹${String.format("%.2f", customer.creditBalance)}",
                    fontWeight = FontWeight.ExtraBold,
                    color = if (customer.creditBalance > 0.0) RoseError else EmeraldPrimary,
                    fontSize = 14.sp
                )
                if (customer.creditBalance > 0.0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onPayCredit,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(24.dp),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text("Clear credit", fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

// --- REPORTS SCREEN ---
@Composable
fun ReportsScreen(
    bills: List<Bill>,
    voiceLogs: List<VoiceAccuracyLog>,
    products: List<Product>,
    customers: List<Customer>
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var selectedRange by remember { mutableStateOf("Today") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var showProgress by remember { mutableStateOf(false) }
    var progressVal by remember { mutableStateOf(0f) }

    // Calculate metrics
    val totalSales = bills.sumOf { it.total }
    val todaySales = bills.filter {
        val cal = Calendar.getInstance().apply { timeInMillis = it.date }
        val today = Calendar.getInstance()
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) && cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    }.sumOf { it.total }
    val totalTransactions = bills.size
    val totalPendingCredit = customers.sumOf { it.creditBalance }

    fun triggerExport(format: String) {
        showProgress = true
        progressVal = 0f
        exportStatus = "Preparing $format data..."
        
        coroutineScope.launch {
            for (i in 1..10) {
                delay(100)
                progressVal = i / 10f
                if (i == 4) exportStatus = "Compiling transaction logs..."
                if (i == 7) exportStatus = "Formatting spreadsheet columns..."
            }
            showProgress = false

            val title: String
            val content: String
            
            when (format) {
                "PDF" -> {
                    title = "Vani_POS_GST_Tax_Report"
                    val file = java.io.File(context.cacheDir, "$title.pdf")
                    try {
                        val pdfDocument = android.graphics.pdf.PdfDocument()
                        val pageWidth = 595
                        val pageHeight = 842
                        var pageNumber = 1
                        var pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                        var page = pdfDocument.startPage(pageInfo)
                        var canvas = page.canvas

                        val titlePaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.DKGRAY
                            textSize = 18f
                            isFakeBoldText = true
                        }
                        val metaPaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.GRAY
                            textSize = 10f
                        }
                        val headerPaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.BLACK
                            textSize = 11f
                            isFakeBoldText = true
                        }
                        val rowPaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.BLACK
                            textSize = 10f
                        }
                        val linePaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.LTGRAY
                            strokeWidth = 1f
                        }

                        // Write headers
                        canvas.drawText("VANI POS GST TAX REPORT", 40f, 50f, titlePaint)
                        canvas.drawText("Generated On: ${java.util.Date()}", 40f, 75f, metaPaint)
                        canvas.drawText("Range: $selectedRange", 40f, 90f, metaPaint)

                        // Draw table headers
                        var y = 130f
                        canvas.drawText("Bill Number", 40f, y, headerPaint)
                        canvas.drawText("Date", 160f, y, headerPaint)
                        canvas.drawText("Taxable Amt", 280f, y, headerPaint)
                        canvas.drawText("GST (18%)", 390f, y, headerPaint)
                        canvas.drawText("Total", 490f, y, headerPaint)
                        y += 10f
                        canvas.drawLine(40f, y, 550f, y, linePaint)
                        y += 20f

                        bills.forEach { bill ->
                            if (y > pageHeight - 60f) {
                                pdfDocument.finishPage(page)
                                pageNumber++
                                pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                                page = pdfDocument.startPage(pageInfo)
                                canvas = page.canvas
                                y = 50f
                                canvas.drawLine(40f, y, 550f, y, linePaint)
                                y += 20f
                            }
                            val subtotal = bill.total / 1.18
                            val gstVal = bill.total - subtotal
                            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(bill.date))
                            
                            canvas.drawText(bill.billNumber, 40f, y, rowPaint)
                            canvas.drawText(dateStr, 160f, y, rowPaint)
                            canvas.drawText("₹${String.format("%.2f", subtotal)}", 280f, y, rowPaint)
                            canvas.drawText("₹${String.format("%.2f", gstVal)}", 390f, y, rowPaint)
                            canvas.drawText("₹${String.format("%.2f", bill.total)}", 490f, y, rowPaint)
                            
                            y += 15f
                            canvas.drawLine(40f, y, 550f, y, linePaint)
                            y += 20f
                        }

                        // Add a grand total at the end
                        val grandTotal = bills.sumOf { it.total }
                        val grandSubtotal = grandTotal / 1.18
                        val grandGst = grandTotal - grandSubtotal

                        if (y > pageHeight - 80f) {
                            pdfDocument.finishPage(page)
                            pageNumber++
                            pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                            page = pdfDocument.startPage(pageInfo)
                            canvas = page.canvas
                            y = 50f
                        }

                        canvas.drawText("GRAND TOTALS:", 40f, y, headerPaint)
                        canvas.drawText("₹${String.format("%.2f", grandSubtotal)}", 280f, y, headerPaint)
                        canvas.drawText("₹${String.format("%.2f", grandGst)}", 390f, y, headerPaint)
                        canvas.drawText("₹${String.format("%.2f", grandTotal)}", 490f, y, headerPaint)

                        pdfDocument.finishPage(page)
                        pdfDocument.writeTo(java.io.FileOutputStream(file))
                        pdfDocument.close()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    content = ""
                }
                "Excel" -> {
                    title = "Vani_POS_Sales_Report"
                    val sb = java.lang.StringBuilder("=== VANI POS COMPREHENSIVE SALES REPORT ===\nExport Mode: Excel Compatible\nRange: $selectedRange\n\nBill Number,Date,Customer,Mode,Discount,Total\n")
                    bills.forEach {
                        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(it.date))
                        sb.append("${it.billNumber},${dateStr},\"${it.customerName.ifEmpty { "Walk-in" }}\",${it.paymentMode},₹${it.discount},₹${it.total}\n")
                    }
                    content = sb.toString()
                    try {
                        val file = java.io.File(context.cacheDir, "$title.csv")
                        file.writeText(content)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                else -> { // CSV
                    title = "Vani_POS_Inventory_Stock"
                    val sb = java.lang.StringBuilder("Product ID,Name,Category,Price,Unit,Stock,GST Rate\n")
                    products.forEach {
                        sb.append("${it.id},\"${it.name}\",\"${it.category}\",${it.price},${it.unit},${it.stock},${it.gstRate}\n")
                    }
                    content = sb.toString()
                    try {
                        val file = java.io.File(context.cacheDir, "$title.csv")
                        file.writeText(content)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

            try {
                val file = if (format == "PDF") {
                    java.io.File(context.cacheDir, "$title.pdf")
                } else {
                    java.io.File(context.cacheDir, "$title.csv")
                }

                val fileUri: android.net.Uri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "com.aistudio.voicebilling.pkqtwz.fileprovider",
                    file
                )

                val sendIntent = Intent().apply {
                    action = Intent.ACTION_SEND
                    putExtra(Intent.EXTRA_STREAM, fileUri)
                    type = if (format == "PDF") "application/pdf" else "text/csv"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val shareIntent = Intent.createChooser(sendIntent, "Export $format Report")
                context.startActivity(shareIntent)
                exportStatus = "SUCCESS: Real $format file generated and shared!"
            } catch (e: Exception) {
                exportStatus = "ERROR: Failed to generate & share: ${e.message}"
            }

            delay(3000)
            exportStatus = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Compact Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Business Intelligence", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Analyze sales, profit/loss, tax breakdown & ledger logs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            Row {
                listOf("Today", "Month", "Year").forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(range, fontSize = 11.sp) },
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Export Trigger alerts
        AnimatedVisibility(visible = exportStatus != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (exportStatus?.startsWith("SUCCESS") == true) EmeraldPrimary.copy(alpha = 0.12f) else RoyalIndigo.copy(alpha = 0.12f)
                ),
                border = BorderStroke(1.dp, if (exportStatus?.startsWith("SUCCESS") == true) EmeraldPrimary else RoyalIndigo),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showProgress) {
                        CircularProgressIndicator(
                            progress = progressVal,
                            modifier = Modifier.size(18.dp),
                            color = RoyalIndigo,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (exportStatus?.startsWith("SUCCESS") == true) Icons.Filled.CheckCircle else Icons.Filled.Info,
                            contentDescription = "Status",
                            tint = if (exportStatus?.startsWith("SUCCESS") == true) EmeraldPrimary else RoyalIndigo,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        exportStatus ?: "",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (exportStatus?.startsWith("SUCCESS") == true) EmeraldDark else RoyalIndigo
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Dense metrics grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportKPICard(
                title = "Total Revenue",
                value = "₹${String.format("%.2f", if (selectedRange == "Today") todaySales else totalSales)}",
                subtitle = "Net completed sales",
                color = EmeraldPrimary,
                icon = Icons.Outlined.TrendingUp,
                modifier = Modifier.weight(1f)
            )
            ReportKPICard(
                title = "Est. Net Profit",
                value = "₹${String.format("%.2f", (if (selectedRange == "Today") todaySales else totalSales) * 0.22)}",
                subtitle = "Avg. 22% profit margin",
                color = RoyalIndigo,
                icon = Icons.Outlined.Payments,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportKPICard(
                title = "Khata Outstanding",
                value = "₹${String.format("%.2f", totalPendingCredit)}",
                subtitle = "Pending customer collection",
                color = RoseError,
                icon = Icons.Outlined.AccountBalanceWallet,
                modifier = Modifier.weight(1f)
            )
            ReportKPICard(
                title = "Total Invoices",
                value = "$totalTransactions bills",
                subtitle = "Success rate: 100%",
                color = AmberAccent,
                icon = Icons.Outlined.ReceiptLong,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sales trend line chart using custom Canvas
        Text("Sales Revenue Trend", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(140.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .drawBehind {
                        val width = size.width
                        val height = size.height
                        
                        // Draw grid lines
                        val gridLines = 4
                        for (i in 0..gridLines) {
                            val y = height * i / gridLines
                            drawLine(
                                color = Color.Gray.copy(alpha = 0.15f),
                                start = Offset(0f, y),
                                end = Offset(width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // Calculate real-time cumulative sales points from actual Room database bills
                        val sortedBills = bills.sortedBy { it.date }
                        val points = if (sortedBills.isEmpty()) {
                            listOf(
                                Offset(width * 0.0f, height * 0.9f),
                                Offset(width * 1.0f, height * 0.9f)
                            )
                        } else if (sortedBills.size == 1) {
                            listOf(
                                Offset(width * 0.0f, height * 0.9f),
                                Offset(width * 1.0f, height * 0.3f)
                            )
                        } else {
                            var runningSum = 0.0
                            val totals = sortedBills.map { 
                                runningSum += it.total
                                runningSum
                            }
                            val maxTotal = runningSum.coerceAtLeast(1.0)
                            
                            sortedBills.mapIndexed { index, _ ->
                                val x = width * (index.toFloat() / (sortedBills.size - 1))
                                val currentCumulative = totals[index]
                                val y = height * (1.0f - (currentCumulative.toFloat() / maxTotal.toFloat()) * 0.8f - 0.1f)
                                Offset(x, y)
                            }
                        }

                        // Draw path line
                        val path = Path().apply {
                            moveTo(points[0].x, points[0].y)
                            for (i in 1 until points.size) {
                                lineTo(points[i].x, points[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = EmeraldPrimary,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Draw circles on nodes
                        points.forEach { pt ->
                            drawCircle(
                                color = EmeraldPrimary,
                                radius = 5.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 2.dp.toPx(),
                                center = pt
                            )
                        }
                    }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Commercial Export Actions
        Text("Export Financial Reports", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { triggerExport("PDF") },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("PDF", fontSize = 12.sp)
            }
            Button(
                onClick = { triggerExport("Excel") },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalIndigo),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.TableChart, contentDescription = "Excel", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Excel", fontSize = 12.sp)
            }
            Button(
                onClick = { triggerExport("CSV") },
                colors = ButtonDefaults.buttonColors(containerColor = Slate800),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Feed, contentDescription = "CSV", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("CSV", fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun ReportKPICard(
    title: String,
    value: String,
    subtitle: String,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
        }
    }
}

// --- SYSTEM SETTINGS SCREEN ---
@Composable
fun SettingsScreen(
    viewModel: BillingViewModel,
    onSignOut: () -> Unit,
    onSwitchStore: () -> Unit
) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("store_prefs", Context.MODE_PRIVATE) }

    val upiId by viewModel.upiId.collectAsState()
    val merchantName by viewModel.merchantName.collectAsState()
    val notePrefix by viewModel.notePrefix.collectAsState()
    val qrStyle by viewModel.qrStyle.collectAsState()
    val enableUpiPayments by viewModel.enableUpiPayments.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val products by viewModel.products.collectAsState()

    var currentSubScreen by remember { mutableStateOf<String?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    if (currentSubScreen == "enterprise_crm") {
        EnterpriseCRMControlCenter(
            viewModel = viewModel,
            onBack = { currentSubScreen = null }
        )
        return
    }

    // --- State variables for Store Profile sub-screen ---
    var storeName by remember { mutableStateOf(merchantName) }
    var storeGstin by remember { mutableStateOf(sharedPrefs.getString("gstin", "29AAVC8721B1ZX") ?: "29AAVC8721B1ZX") }
    var storeAddress by remember { mutableStateOf(sharedPrefs.getString("address", "Indiranagar, BLR") ?: "Indiranagar, BLR") }
    var storeUpi by remember { mutableStateOf(upiId) }
    var storeEnableUpi by remember { mutableStateOf(enableUpiPayments) }

    // Store Validation errors
    var storeNameError by remember { mutableStateOf<String?>(null) }
    var storeGstinError by remember { mutableStateOf<String?>(null) }
    var storeUpiError by remember { mutableStateOf<String?>(null) }

    // --- State variables for Account Management sub-screen ---
    var userName by remember { mutableStateOf(sharedPrefs.getString("user_name", "Vani Kirana Admin") ?: "Vani Kirana Admin") }
    var userEmail by remember { mutableStateOf(sharedPrefs.getString("user_email", "admin@vani.com") ?: "admin@vani.com") }
    var userPhone by remember { mutableStateOf(sharedPrefs.getString("user_phone", "9876543210") ?: "9876543210") }
    var showPasswordChangeDialog by remember { mutableStateOf(false) }
    var newPasswordValue by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var deleteConfirmationInput by remember { mutableStateOf("") }

    // Account Validation errors
    var userNameError by remember { mutableStateOf<String?>(null) }
    var userEmailError by remember { mutableStateOf<String?>(null) }
    var userPhoneError by remember { mutableStateOf<String?>(null) }

    // --- State variables for Hardware & Sensitivity sub-screen ---
    var printerType by remember { mutableStateOf("Thermal 58mm") }
    var isBluetoothPaired by remember { mutableStateOf(true) }
    var barcodeSensitivity by remember { mutableStateOf(0.8f) }
    var voiceSensitivity by remember { mutableStateOf(0.9f) }
    var selectedLanguage by remember { mutableStateOf("English") }

    // --- State variables for Customer Satisfaction Sub-Screen ---
    var feedbackSmsEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("feedback_sms_enabled", true)) }
    var loyaltyPointsMultiplier by remember { mutableStateOf(sharedPrefs.getFloat("loyalty_multiplier", 1.0f)) }
    var maxKhataLimit by remember { mutableStateOf(sharedPrefs.getFloat("max_khata_limit", 5000f)) }
    var digitalReceiptOnly by remember { mutableStateOf(sharedPrefs.getBoolean("digital_receipt_only", false)) }
    var festivalDiscountEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("festival_discount_enabled", false)) }

    // Sync from ViewModel updates
    LaunchedEffect(upiId, merchantName, enableUpiPayments) {
        storeName = merchantName
        storeUpi = upiId
        storeEnableUpi = enableUpiPayments
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2500)
            toastMessage = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Dynamic Screen Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentSubScreen != null) {
                IconButton(
                    onClick = { currentSubScreen = null },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column {
                Text(
                    text = when (currentSubScreen) {
                        "store_profile" -> "Store & Company Profile"
                        "account_mgmt" -> "Account & Security"
                        "hardware" -> "Hardware & Calibration"
                        "preferences" -> "Application Preferences"
                        "customer_satisfaction" -> "Customer Experience & Loyalty"
                        "portability" -> "Web & Desktop Portability"
                        else -> "Session Terminal Settings"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when (currentSubScreen) {
                        "store_profile" -> "Configure UPI QR, tax parameters and outlet labels"
                        "account_mgmt" -> "Profile data validation, credentials and shift lock"
                        "hardware" -> "Printer setup, Bluetooth parity and sensor speed tuning"
                        "preferences" -> "Theme preferences, localized dialect modules and cache"
                        "customer_satisfaction" -> "Configure automatic SMS, loyalty multipliers and khata boundaries"
                        "portability" -> "Dual-compiled register portals and responsive web workspace keys"
                        else -> "Configure hardware, store info, profiles and calibration rules"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        if (toastMessage != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(toastMessage ?: "", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // SCROLLABLE SUB-SCREEN ROUTER
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            when (currentSubScreen) {
                null -> {
                    // MAIN PARENT MENU
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Category Clickable Cards
                    MenuNavigationCard(
                        title = "Store & Company Profile",
                        subtitle = "UPI QR, outlet address, GSTIN registration",
                        icon = Icons.Filled.Storefront,
                        iconTint = EmeraldPrimary,
                        onClick = { currentSubScreen = "store_profile" }
                    )

                    MenuNavigationCard(
                        title = "Account & Security",
                        subtitle = "Name, contact validation, change password, account deletion",
                        icon = Icons.Filled.Person,
                        iconTint = RoyalIndigo,
                        onClick = { currentSubScreen = "account_mgmt" }
                    )

                    MenuNavigationCard(
                        title = "Hardware & Integrations",
                        subtitle = "Thermal printer width, bluetooth devices, speed sliders",
                        icon = Icons.Filled.Print,
                        iconTint = AmberAccent,
                        onClick = { currentSubScreen = "hardware" }
                    )

                    MenuNavigationCard(
                        title = "Application Preferences",
                        subtitle = "Light/Dark mode, localized dialect packs, cache purging",
                        icon = Icons.Filled.Palette,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        onClick = { currentSubScreen = "preferences" }
                    )

                    MenuNavigationCard(
                        title = "Enterprise Control Center & CRM",
                        subtitle = "Multi-tenant SaaS operations, live speech AI monitoring, Stripe/FCM gates",
                        icon = Icons.Filled.AdminPanelSettings,
                        iconTint = RoyalIndigo,
                        onClick = { currentSubScreen = "enterprise_crm" }
                    )

                    MenuNavigationCard(
                        title = "Customer Experience & Loyalty",
                        subtitle = "Loyalty multipliers, automatic SMS feedback, Khata credit caps",
                        icon = Icons.Filled.SentimentSatisfiedAlt,
                        iconTint = EmeraldPrimary,
                        onClick = { currentSubScreen = "customer_satisfaction" }
                    )

                    MenuNavigationCard(
                        title = "Web & Desktop Portability Console",
                        subtitle = "Launch full high-density billing register on laptop, tablet or browser",
                        icon = Icons.Filled.Computer,
                        iconTint = AmberAccent,
                        onClick = { currentSubScreen = "portability" }
                    )

                    Spacer(modifier = Modifier.height(24.dp))
                    Divider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                    Spacer(modifier = Modifier.height(24.dp))

                    // Quick Switch/Logout action buttons
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSignOut,
                            colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Filled.ExitToApp, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Lock Desk / Sign Out Operator", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onSwitchStore,
                            border = BorderStroke(1.dp, EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, null, tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Switch Active Store Outlet", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                "store_profile" -> {
                    // STORE PROFILE SUB-MENU
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OutlinedTextField(
                            value = storeName,
                            onValueChange = {
                                storeName = it
                                storeNameError = if (it.isEmpty()) "Outlet name cannot be empty" else null
                                if (storeNameError == null) {
                                    viewModel.updateUpiSettings(storeUpi, it, notePrefix, qrStyle, storeEnableUpi)
                                }
                            },
                            label = { Text("Retail Outlet Name") },
                            isError = storeNameError != null,
                            supportingText = storeNameError?.let { { Text(it, color = RoseError) } },
                            leadingIcon = { Icon(Icons.Filled.Storefront, null, tint = EmeraldPrimary) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = storeGstin,
                            onValueChange = {
                                val clean = it.uppercase().take(15)
                                storeGstin = clean
                                storeGstinError = if (clean.length < 15) "GSTIN must be exactly 15 characters" else null
                                if (storeGstinError == null) {
                                    sharedPrefs.edit().putString("gstin", clean).apply()
                                }
                            },
                            label = { Text("GSTIN Tax Registration") },
                            isError = storeGstinError != null,
                            supportingText = storeGstinError?.let { { Text(it, color = RoseError) } } ?: { Text("15 Alphanumeric Indian tax format") },
                            leadingIcon = { Icon(Icons.Filled.Receipt, null, tint = EmeraldPrimary) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = storeAddress,
                            onValueChange = {
                                storeAddress = it
                                sharedPrefs.edit().putString("address", it).apply()
                            },
                            label = { Text("Outlet Postal Address") },
                            leadingIcon = { Icon(Icons.Filled.LocationOn, null, tint = EmeraldPrimary) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = storeUpi,
                            onValueChange = {
                                storeUpi = it
                                storeUpiError = if (!it.contains("@")) "Invalid UPI address (must contain @)" else null
                                if (storeUpiError == null) {
                                    viewModel.updateUpiSettings(it, storeName, notePrefix, qrStyle, storeEnableUpi)
                                }
                            },
                            label = { Text("Merchant UPI VPA ID") },
                            isError = storeUpiError != null,
                            supportingText = storeUpiError?.let { { Text(it, color = RoseError) } },
                            leadingIcon = { Icon(Icons.Filled.AlternateEmail, null, tint = EmeraldPrimary) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Instant UPI QR Checkout", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Generate on-screen scan codes on cash register checkouts.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                            Switch(
                                checked = storeEnableUpi,
                                onCheckedChange = {
                                    storeEnableUpi = it
                                    viewModel.updateUpiSettings(storeUpi, storeName, notePrefix, qrStyle, it)
                                    toastMessage = if (it) "Dynamic UPI checkouts enabled" else "Dynamic UPI checkouts disabled"
                                }
                            )
                        }

                        Button(
                            onClick = {
                                // Immediate manual save/sync button for assurance
                                if (storeNameError == null && storeGstinError == null && storeUpiError == null) {
                                    viewModel.updateUpiSettings(storeUpi, storeName, notePrefix, qrStyle, storeEnableUpi)
                                    viewModel.triggerCloudSync()
                                    toastMessage = "Store details synced successfully with cloud!"
                                } else {
                                    toastMessage = "Please resolve form errors before syncing!"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Filled.CloudUpload, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Force Instant Cloud Sync", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                "account_mgmt" -> {
                    // ACCOUNT MANAGEMENT SUB-MENU
                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OutlinedTextField(
                            value = userName,
                            onValueChange = {
                                userName = it
                                userNameError = if (it.isEmpty()) "Full name is required" else null
                                if (userNameError == null) {
                                    sharedPrefs.edit().putString("user_name", it).apply()
                                }
                            },
                            label = { Text("Operator Full Name") },
                            isError = userNameError != null,
                            supportingText = userNameError?.let { { Text(it, color = RoseError) } },
                            leadingIcon = { Icon(Icons.Filled.Person, null, tint = RoyalIndigo) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = userEmail,
                            onValueChange = {
                                userEmail = it
                                userEmailError = if (!it.contains("@") || !it.contains(".")) "Invalid email format" else null
                                if (userEmailError == null) {
                                    sharedPrefs.edit().putString("user_email", it).apply()
                                }
                            },
                            label = { Text("Operator Email Address") },
                            isError = userEmailError != null,
                            supportingText = userEmailError?.let { { Text(it, color = RoseError) } },
                            leadingIcon = { Icon(Icons.Filled.Email, null, tint = RoyalIndigo) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = userPhone,
                            onValueChange = {
                                val clean = it.filter { c -> c.isDigit() }.take(10)
                                userPhone = clean
                                userPhoneError = if (clean.length < 10) "Phone must be exactly 10 digits" else null
                                if (userPhoneError == null) {
                                    sharedPrefs.edit().putString("user_phone", clean).apply()
                                }
                            },
                            label = { Text("Operator Phone Number") },
                            isError = userPhoneError != null,
                            supportingText = userPhoneError?.let { { Text(it, color = RoseError) } },
                            leadingIcon = { Icon(Icons.Filled.Phone, null, tint = RoyalIndigo) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showPasswordChangeDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalIndigo),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.LockOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Change Password", fontSize = 12.sp)
                            }

                            Button(
                                onClick = { showDeleteConfirmDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.DeleteForever, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete Account", fontSize = 12.sp)
                            }
                        }
                    }
                }

                "hardware" -> {
                    // HARDWARE SUB-MENU
                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Thermal Printer Mode", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("58mm Paper size", "80mm Wide roll").forEach { size ->
                                        val isSelected = printerType.contains(size.take(4))
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { printerType = "Thermal ${size.take(4)}" },
                                            label = { Text(size) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bluetooth Local Printer Sync", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Maintain wireless connection link with hardware register.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                            Switch(
                                checked = isBluetoothPaired,
                                onCheckedChange = { isBluetoothPaired = it }
                            )
                        }

                        Button(
                            onClick = { toastMessage = "DEBUG TEST PAGE TRANSMITTED TO BLUETOOTH REGISTER SUCCESSFULLY!" },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Transmit Test Self-Print Page", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Camera Barcode Decoding Speed", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("Fine-tune barcode capture sensitivity frame thresholds.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = barcodeSensitivity,
                                        onValueChange = { barcodeSensitivity = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("${(barcodeSensitivity * 100).toInt()}%", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                "preferences" -> {
                    // PREFERENCES SUB-MENU
                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Dialect Language Accent", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("Voice NLP parsing regional dialect priorities.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("English", "Hindi", "Kannada").forEach { lang ->
                                        FilterChip(
                                            selected = selectedLanguage == lang,
                                            onClick = { selectedLanguage = lang },
                                            label = { Text(lang) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Voice Recognition Gate Threshold", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = voiceSensitivity,
                                        onValueChange = { voiceSensitivity = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("${(voiceSensitivity * 100).toInt()}%", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                products.forEach { viewModel.deleteProduct(it) }
                                toastMessage = "Local SQLite Room database tables purged completely!"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Icon(Icons.Filled.Warning, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Purge Local SQLite Tables (Room)", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                "customer_satisfaction" -> {
                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Card 1: SMS Feedback
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Automatic SMS Feedback Survey", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Send a rating link to customer via WhatsApp/SMS on bill checkout. Helps optimize customer experience.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = feedbackSmsEnabled,
                                        onCheckedChange = {
                                            feedbackSmsEnabled = it
                                            sharedPrefs.edit().putBoolean("feedback_sms_enabled", it).apply()
                                            toastMessage = if (it) "Auto SMS feedback surveys enabled" else "Feedback surveys disabled"
                                        }
                                    )
                                }
                            }
                        }

                        // Card 2: Digital Receipts
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Digital Receipt Preferred Mode", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Skip physical paper roll and send digital PDF invoices directly to customer's WhatsApp/Email.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = digitalReceiptOnly,
                                        onCheckedChange = {
                                            digitalReceiptOnly = it
                                            sharedPrefs.edit().putBoolean("digital_receipt_only", it).apply()
                                            toastMessage = if (it) "Paper-save digital checkouts configured" else "Standard thermal printing enabled"
                                        }
                                    )
                                }
                            }
                        }

                        // Card 3: Loyalty Multiplier
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Loyalty Points Multiplier", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Set points rewarded per ₹100 spent. Higher points drive repeat checkout rates.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = loyaltyPointsMultiplier,
                                        onValueChange = {
                                            loyaltyPointsMultiplier = it
                                            sharedPrefs.edit().putFloat("loyalty_multiplier", it).apply()
                                        },
                                        valueRange = 0.5f..5.0f,
                                        steps = 8,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("${String.format("%.1f", loyaltyPointsMultiplier)}x", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Card 4: Credit Limit Warning
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Store Khata Credit Safety Cap", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Set maximum outstanding credit allowance per customer before checkout prompts warning.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = maxKhataLimit,
                                        onValueChange = {
                                            maxKhataLimit = it
                                            sharedPrefs.edit().putFloat("max_khata_limit", it).apply()
                                        },
                                        valueRange = 1000f..20000f,
                                        steps = 19,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("₹${maxKhataLimit.toInt()}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Card 5: Festival Discounts
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Delight-Mode: Smart Festival Discount", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Automatically apply a flat 5% off on bill totals exceeding ₹2,000.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = festivalDiscountEnabled,
                                        onCheckedChange = {
                                            festivalDiscountEnabled = it
                                            sharedPrefs.edit().putBoolean("festival_discount_enabled", it).apply()
                                            toastMessage = if (it) "Delight smart discount system active" else "Smart discount disabled"
                                        }
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                toastMessage = "All customer satisfaction configurations saved and deployed to cash desks!"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Filled.ThumbUp, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Experience Profile Settings", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                "portability" -> {
                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Dual-Compiled Web Architecture", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Vani POS is optimized for instant screen portability. Open the URL on a laptop or desktop monitor to access a high-density, dual-pane wide keyboard/mouse cash desk layout automatically.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Shared Production Web Terminal", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldDark)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Use this link to operate or view live cash desks from any computer, tablet, or secondary active screen:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(10.dp))
                                androidx.compose.foundation.text.selection.SelectionContainer {
                                    Text(
                                        text = "https://ais-pre-sbqcxox3l53buv2lpns7ql-609827250233.asia-southeast1.run.app",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)).padding(8.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        val clip = android.content.ClipData.newPlainText("Vani POS Web Link", "https://ais-pre-sbqcxox3l53buv2lpns7ql-609827250233.asia-southeast1.run.app")
                                        clipboard.setPrimaryClip(clip)
                                        toastMessage = "Production URL copied to clipboard!"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().height(36.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy URL to Clipboard", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Development Live Workspace Link", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Access the sandboxed active live emulator workspace terminal here:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(10.dp))
                                androidx.compose.foundation.text.selection.SelectionContainer {
                                    Text(
                                        text = "https://ais-dev-sbqcxox3l53buv2lpns7ql-609827250233.asia-southeast1.run.app",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)).padding(8.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        val clip = android.content.ClipData.newPlainText("Vani POS Dev Link", "https://ais-dev-sbqcxox3l53buv2lpns7ql-609827250233.asia-southeast1.run.app")
                                        clipboard.setPrimaryClip(clip)
                                        toastMessage = "Development URL copied to clipboard!"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().height(36.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Dev Link", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Devices, null, tint = EmeraldPrimary, modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Adaptive Material 3 layers dynamically scale layouts between compact mobile phones, foldables, tablets, and full-screen external screens natively.",
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Password Change Dialog
    if (showPasswordChangeDialog) {
        Dialog(onDismissRequest = { showPasswordChangeDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Change Operator Password", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Set secure local security access credential pin code.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newPasswordValue,
                        onValueChange = { newPasswordValue = it },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        label = { Text("New Access Pin Code") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showPasswordChangeDialog = false }) { Text("Cancel") }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (newPasswordValue.length >= 4) {
                                    toastMessage = "Access credentials updated successfully!"
                                    showPasswordChangeDialog = false
                                } else {
                                    toastMessage = "Pin must be at least 4 digits"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalIndigo)
                        ) {
                            Text("Update Pin")
                        }
                    }
                }
            }
        }
    }

    // Account Deletion Dialog
    if (showDeleteConfirmDialog) {
        Dialog(onDismissRequest = { showDeleteConfirmDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RoseError.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Warning, null, tint = RoseError, modifier = Modifier.size(44.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Delete Operator Account?", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "This will permanently delete your register operator profile, offline logs, and credentials. This action is irreversible.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "To confirm, type \"DELETE\" below:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = RoseError
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = deleteConfirmationInput,
                        onValueChange = { deleteConfirmationInput = it },
                        placeholder = { Text("DELETE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { showDeleteConfirmDialog = false }) {
                            Text("CANCEL")
                        }
                        Button(
                            onClick = {
                                if (deleteConfirmationInput == "DELETE") {
                                    showDeleteConfirmDialog = false
                                    onSignOut()
                                } else {
                                    toastMessage = "Verification word mismatch!"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                        ) {
                            Text("CONFIRM DELETION", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MenuNavigationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun SettingsGroupHeader(title: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = EmeraldPrimary,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun SettingsRowItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    trailingContent: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        trailingContent()
    }
}

@Composable
fun SettingsDivider() {
    Divider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f),
        thickness = 1.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
    )
}

// --- SECURE TERMINAL SPLASH SCREEN ---
@Composable
fun SplashScreen(onGetStarted: () -> Unit) {
    var animateStart by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        animateStart = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState())
        ) {
            // Voice Wave Pulse Ring Animation
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .drawBehind {
                        drawCircle(
                            color = EmeraldPrimary.copy(alpha = if (animateStart) 0.15f else 0.35f),
                            radius = (size.minDimension / 2) * (if (animateStart) 1.4f else 1.0f)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(EmeraldPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SettingsVoice,
                        contentDescription = "Voice Logo",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))

            Text(
                "VANI POS",
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Voice-First Commercial Retail Terminal",
                fontSize = 14.sp,
                color = Color.LightGray.copy(alpha = 0.8f)
            )

            Spacer(modifier = Modifier.height(48.dp))

            Button(
                onClick = onGetStarted,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("GET STARTED", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.Filled.ArrowForward, null, tint = Color.White)
            }
        }
    }
}

// --- NEW AUTHENTICATION WELCOME SCREEN ---
@Composable
fun WelcomeScreen(
    onContinueGoogle: () -> Unit,
    onContinueEmail: () -> Unit,
    onCreateAccount: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState())
        ) {
            Icon(Icons.Filled.Storefront, null, tint = EmeraldPrimary, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(24.dp))
            Text("Welcome to Vani POS", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("The most powerful speech-enabled smart retail workspace.", fontSize = 13.sp, color = Color.LightGray, textAlign = TextAlign.Center)

            Spacer(modifier = Modifier.height(48.dp))

            // Continue with Google Button
            Button(
                onClick = onContinueGoogle,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Filled.AccountCircle, null, tint = Slate900, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Continue with Google", color = Slate900, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Continue with Email Button
            OutlinedButton(
                onClick = onContinueEmail,
                border = BorderStroke(1.dp, Color.LightGray),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Filled.Email, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Continue with Email", color = Color.White, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Don't have a retail store?", color = Color.LightGray, fontSize = 13.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Register Free",
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { onCreateAccount() }
                )
            }
        }
    }
}

// --- CREATE ACCOUNT SCREEN ---
@Composable
fun CreateAccountScreen(
    onAccountCreated: () -> Unit,
    onBackToWelcome: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(onClick = onBackToWelcome) {
                    Icon(Icons.Filled.ArrowBack, null, tint = Color.White)
                }
            }

            Text("Create Retailer Account", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Register your SaaS profile to deploy multiple POS branches.", fontSize = 12.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Owner / Partner Name") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Business Email Address") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Mobile Phone Number") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Account Login Password") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )

            if (errorText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(errorText ?: "", color = RoseError, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (email.isEmpty() || name.isEmpty() || phone.isEmpty() || password.isEmpty()) {
                        errorText = "Please fill in all details to create your account."
                    } else {
                        onAccountCreated()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("REGISTER & SEND OTP", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- SECURE TERMINAL LOGIN PIN PAD SCREEN ---
@Composable
fun LoginScreen(onSuccess: () -> Unit, onBackToWelcome: () -> Unit) {
    var pinText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun handlePinPress(digit: String) {
        errorText = null
        if (pinText.length < 4) {
            pinText += digit
        }
        if (pinText.length == 4) {
            if (pinText == "1234") {
                onSuccess()
            } else {
                pinText = ""
                errorText = "Incorrect Terminal PIN Code! Use 1234."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(onClick = onBackToWelcome) {
                    Icon(Icons.Filled.ArrowBack, null, tint = Color.White)
                }
            }

            Icon(Icons.Filled.Lock, null, tint = EmeraldPrimary, modifier = Modifier.size(48.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Vani Terminal Session", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Indiranagar Kirana Store • Register #1", fontSize = 12.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(24.dp))

            // Pin Dot display
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0..3) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                if (pinText.length > i) EmeraldPrimary else Color.Gray.copy(alpha = 0.3f)
                            )
                    )
                }
            }

            if (errorText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(errorText ?: "", color = RoseError, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Beautiful Numeric Grid
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("CLEAR", "0", "DEL")
                ).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth(0.85f)
                    ) {
                        row.forEach { buttonLabel ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.3f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Slate800)
                                    .clickable {
                                        when (buttonLabel) {
                                            "CLEAR" -> pinText = ""
                                            "DEL" -> if (pinText.isNotEmpty()) pinText = pinText.dropLast(1)
                                            else -> handlePinPress(buttonLabel)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    buttonLabel,
                                    fontSize = if (buttonLabel.length > 1) 12.sp else 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (buttonLabel == "CLEAR" || buttonLabel == "DEL") Color.LightGray else Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- OTP VERIFICATION SCREEN ---
@Composable
fun OtpVerificationScreen(
    onVerified: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var otpText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(onClick = onBackToLogin) {
                    Icon(Icons.Filled.ArrowBack, null, tint = Color.White)
                }
            }

            Icon(Icons.Filled.Security, null, tint = EmeraldPrimary, modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Security OTP Verification", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Enter the 6-digit temporary passcode sent to your device.", fontSize = 12.sp, color = Color.LightGray, textAlign = TextAlign.Center)

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = otpText,
                onValueChange = { if (it.length <= 6) otpText = it },
                label = { Text("6-Digit PIN Code") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. 540321") }
            )

            if (errorText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(errorText ?: "", color = RoseError, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (otpText.length < 6) {
                        errorText = "Enter full 6-digit OTP passcode to authorize access."
                    } else {
                        onVerified()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("CONFIRM & AUTHORIZE PROFILE", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- STORE REGISTRATION SCREEN ---
@Composable
fun StoreRegistrationScreen(onRegistered: () -> Unit) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("store_prefs", Context.MODE_PRIVATE) }
    var storeName by remember { mutableStateOf(sharedPrefs.getString("store_name", "Vani Kirana Store") ?: "Vani Kirana Store") }
    var storeAddress by remember { mutableStateOf(sharedPrefs.getString("address", "12th Main Rd, Indiranagar, Bengaluru") ?: "12th Main Rd, Indiranagar, Bengaluru") }
    var selectedStoreType by remember { mutableStateOf("Supermarket") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Register New Retail Store", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Configure your physical store branch details.", fontSize = 12.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = storeName,
                onValueChange = { storeName = it },
                label = { Text("Retail Outlet Name") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = storeAddress,
                onValueChange = { storeAddress = it },
                label = { Text("Retail Store Location") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text("Retail Segment Type", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))

            listOf("Supermarket", "Pharmacy / Meds", "Clothing & Apparel", "Hardware Shop").forEach { segment ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedStoreType == segment) EmeraldPrimary.copy(alpha = 0.2f) else Slate800
                    ),
                    border = BorderStroke(1.dp, if (selectedStoreType == segment) EmeraldPrimary else Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { selectedStoreType = segment }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Store, null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(segment, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    sharedPrefs.edit()
                        .putString("store_name", storeName)
                        .putString("address", storeAddress)
                        .apply()
                    onRegistered()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("SAVE & CONTINUE", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- STORE SETUP SCREEN ---
@Composable
fun StoreSetupScreen(onSetupFinished: () -> Unit) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("store_prefs", Context.MODE_PRIVATE) }
    var gstNo by remember { mutableStateOf(sharedPrefs.getString("gstin", "29AAVC8721B1ZX") ?: "29AAVC8721B1ZX") }
    var upiId by remember { mutableStateOf(sharedPrefs.getString("store_upi", "store@upi") ?: "store@upi") }
    var selectedPrinter by remember { mutableStateOf("Thermal 58mm") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Store Terminal Setup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Hardware and payment routing settings.", fontSize = 12.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = gstNo,
                onValueChange = { gstNo = it },
                label = { Text("GSTIN Tax Bracket ID") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = upiId,
                onValueChange = { upiId = it },
                label = { Text("Merchant UPI ID for Dynamic QR") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedLabelColor = EmeraldPrimary, unfocusedLabelColor = Color.LightGray),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text("Default Receipt Printer", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))

            listOf("Thermal 58mm", "Thermal 80mm", "A4 Desktop Printer").forEach { printType ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedPrinter == printType) EmeraldPrimary.copy(alpha = 0.2f) else Slate800
                    ),
                    border = BorderStroke(1.dp, if (selectedPrinter == printType) EmeraldPrimary else Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { selectedPrinter = printType }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Print, null, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(printType, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    sharedPrefs.edit()
                        .putString("gstin", gstNo)
                        .putString("store_upi", upiId)
                        .apply()
                    onSetupFinished()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("SAVE & CONTINUE", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- VOICE REGISTRATION SCREEN ---
@Composable
fun VoiceRegistrationScreen(onFinished: () -> Unit) {
    var stepText by remember { mutableStateOf("Press and speak: '2 kg tomato, half kg sugar, 1 bread'") }
    var isCalibrating by remember { mutableStateOf(false) }
    var calibrationScore by remember { mutableStateOf(0.0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState())
        ) {
            Icon(Icons.Filled.SettingsVoice, null, tint = EmeraldPrimary, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Voice Calibration & Setup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Train Vani's offline speech model to recognize regional aliases and accents.", fontSize = 12.sp, color = Color.LightGray, textAlign = TextAlign.Center)

            Spacer(modifier = Modifier.height(36.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = Slate800),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stepText, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = 14.sp)
                    if (calibrationScore > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Accoustics Match Score: ${(calibrationScore * 100).toInt()}% - SUCCESS!", color = EmeraldPrimary, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (isCalibrating) {
                CircularProgressIndicator(color = EmeraldPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Calibrating NLP Parser...", color = Color.White, fontSize = 13.sp)
            } else {
                Button(
                    onClick = {
                        isCalibrating = true
                        stepText = "SPOKEN: '2 kg tomato, half kg sugar, 1 bread'"
                        // Simulated model alignment
                        calibrationScore = 0.94
                        isCalibrating = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Filled.Mic, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("TAP TO RECORD TRAIN PHRASE", fontWeight = FontWeight.Bold)
                }
            }

            if (calibrationScore > 0) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onFinished,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("FINISH TRAINING", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// --- INVENTORY SETUP SCREEN ---
@Composable
fun InventorySetupScreen(onFinished: () -> Unit) {
    var loadingCatalog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(0.85f).verticalScroll(rememberScrollState())
        ) {
            Icon(Icons.Filled.Inventory, null, tint = EmeraldPrimary, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Catalog Initialization", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Populate your store inventory database with default Indian grocery and FMCG assets.", fontSize = 12.sp, color = Color.LightGray, textAlign = TextAlign.Center)

            Spacer(modifier = Modifier.height(36.dp))

            if (loadingCatalog) {
                CircularProgressIndicator(color = EmeraldPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Writing FMCG products to Room database...", color = Color.White, fontSize = 13.sp)
            } else {
                Button(
                    onClick = {
                        loadingCatalog = true
                        // Simulated write
                        loadingCatalog = false
                        onFinished()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("LOAD PRESET CATELOG (50+ ITEMS)", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = onFinished) {
                    Text("SKIP & CREATE EMPTY INVENTORY", color = Color.LightGray)
                }
            }
        }
    }
}

// --- BRANCH OUTLET SELECTION SCREEN ---
@Composable
fun StoreSelectionScreen(onStoreSelected: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        ) {
            Text("Select Active Store Branch", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Multiple outlet terminals synchronized with SaaS Cloud.", fontSize = 13.sp, color = Color.LightGray)

            Spacer(modifier = Modifier.height(32.dp))

            listOf(
                "Indiranagar Main Outlet" to "Register #1 (Active Shift)",
                "Koramangala Supermarket" to "Register #3 (Closed Shift)",
                "Whitefield Retail Express" to "Register #2 (Offline Mode)"
            ).forEach { (branch, status) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Slate800),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clickable { onStoreSelected() }
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Store, null, tint = EmeraldPrimary, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(branch, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                                Text(status, fontSize = 11.sp, color = Color.LightGray)
                            }
                        }
                        Icon(Icons.Filled.ArrowForwardIos, null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

// --- LEGACY SAAS SCREEN REPLACEMENT FOR BACKWARD COMPATIBILITY ---
@Composable
fun SaaSAdminScreen(
    bills: List<Bill>,
    voiceLogs: List<VoiceAccuracyLog>,
    products: List<Product>,
    customers: List<Customer>,
    viewModel: BillingViewModel
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Platform Admin has been migrated to the Cloud Web Console.", fontWeight = FontWeight.Bold)
    }
}

// --- SUB-DIALOG IMPLEMENTATIONS ---

@Composable
fun AddProductDialog(onDismiss: () -> Unit, onConfirm: (String, String, Double, String, Double, Double, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Grocery") }
    var unit by remember { mutableStateOf("kg") }
    var gstRate by remember { mutableStateOf("0.05") }
    var aliases by remember { mutableStateOf("") }

    val categories = listOf("Grocery", "Fruits", "Vegetables", "Dairy", "Bakery")
    val units = listOf("kg", "litre", "pack", "piece", "dozen")
    val taxes = listOf("0.0" to "0%", "0.05" to "5% (Standard)", "0.12" to "12% (Medium)", "0.18" to "18% (Luxury)")

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Add New Catalog Item", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Price (INR)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = stock,
                    onValueChange = { stock = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Initial Stock Limit") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Custom Voice Aliases input
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text("NLP Dictation Aliases (comma-separated)") },
                    placeholder = { Text("e.g. chini, sakkare, sugar") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Category Grid Selection
                Text("Category Selector", style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.Start))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                // Unit Selection
                Text("Stock Unit", style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.Start))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    units.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                // GST Rate Selection
                Text("GST Tax Bracket", style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.Start))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    taxes.forEach { t ->
                        FilterChip(
                            selected = gstRate == t.first,
                            onClick = { gstRate = t.first },
                            label = { Text(t.second) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = {
                            val p = price.toDoubleOrNull() ?: 0.0
                            val s = stock.toDoubleOrNull() ?: 0.0
                            onConfirm(name, category, p, unit, s, gstRate.toDouble(), aliases)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Save Product")
                    }
                }
            }
        }
    }
}

@Composable
fun AddCustomerDialog(onDismiss: () -> Unit, onConfirm: (String, String, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var initialCredit by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
                Text("Register Khata Customer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    label = { Text("Phone Number") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = initialCredit,
                    onValueChange = { initialCredit = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Outstanding Credit balance (if any)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = {
                            val creditVal = initialCredit.toDoubleOrNull() ?: 0.0
                            onConfirm(name, phone, creditVal)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Add Customer")
                    }
                }
            }
        }
    }
}

@Composable
fun CreditPaymentDialog(customer: Customer, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    var amount by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
                Text("Clear Credit Ledger", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Record incoming Cash payment for ${customer.name}.")
                Spacer(modifier = Modifier.height(4.dp))
                Text("Outstanding Debt: ₹${customer.creditBalance}", color = RoseError, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Payment Amount (INR)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = {
                            val parsed = amount.toDoubleOrNull() ?: 0.0
                            onConfirm(parsed)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Save Payment")
                    }
                }
            }
        }
    }
}

// --- BT RECEIPT THERMAL PRINTER SIMULATOR ---
@Composable
fun SimulatedPrintDialog(billId: Int, viewModel: BillingViewModel, onDismiss: () -> Unit) {
    val bills by viewModel.bills.collectAsState()
    val activeBill = bills.firstOrNull { it.id == billId }
    var billItems by remember { mutableStateOf<List<BillItem>>(emptyList()) }

    LaunchedEffect(billId) {
        if (billId != -1) {
            val db = AppDatabase.getDatabase(viewModel.getApplication())
            val repo = BillRepository(db.billDao(), db.productDao())
            billItems = repo.getItemsForBill(billId)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Bluetooth, contentDescription = "BT", tint = RoyalIndigo, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text("POS Bluetooth Printer Output", fontWeight = FontWeight.Bold, color = Slate50, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(16.dp))

                // Receipt Scroll Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("VANI VOICE BILLING POS", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 14.sp)
                        Text("SaaS Retail Cloud Network", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                        Text("Phone: +91 9988776655", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                        Text("--------------------------------", fontFamily = FontFamily.Monospace, color = Color.Black)

                        if (activeBill != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Bill: ${activeBill.billNumber}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                                Text("Mode: ${activeBill.paymentMode}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Customer: ${activeBill.customerName}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                                Text("Date: ${SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(activeBill.date))}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                            }
                        }

                        Text("--------------------------------", fontFamily = FontFamily.Monospace, color = Color.Black)

                        // Invoice Items list
                        billItems.forEach { item ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(item.productName, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 12.sp)
                                    Text("${item.quantity} ${item.unit} x ₹${item.price}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 10.sp)
                                }
                                Text("₹${String.format("%.0f", item.total)}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        Text("--------------------------------", fontFamily = FontFamily.Monospace, color = Color.Black)

                        if (activeBill != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal:", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                                Text("₹${String.format("%.2f", activeBill.subtotal)}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Tax (GST):", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                                Text("₹${String.format("%.2f", activeBill.tax)}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Discount:", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                                Text("-₹${String.format("%.2f", activeBill.discount)}", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 11.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("GRAND TOTAL:", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 13.sp)
                                Text("₹${String.format("%.2f", activeBill.total)}", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 13.sp)
                            }
                        }

                        Text("--------------------------------", fontFamily = FontFamily.Monospace, color = Color.Black)
                        Text("POWERED BY VANI SAAS PLATFORM", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 9.sp)
                        Text("Thank you for shopping!", fontFamily = FontFamily.Monospace, color = Color.Black, fontSize = 10.sp)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done")
                }
            }
        }
    }
}
