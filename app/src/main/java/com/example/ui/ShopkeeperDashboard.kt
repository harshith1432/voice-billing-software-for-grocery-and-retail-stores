package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ShopkeeperDashboard(
    viewModel: BillingViewModel,
    bills: List<Bill>,
    customers: List<Customer>,
    products: List<Product>,
    onNewBillClick: () -> Unit,
    onViewReceipt: (Int) -> Unit,
    onNavigateToKhata: () -> Unit
) {
    var showUpiConfig by remember { mutableStateOf(false) }

    val upiId by viewModel.upiId.collectAsState()
    val merchantName by viewModel.merchantName.collectAsState()
    val notePrefix by viewModel.notePrefix.collectAsState()
    val qrStyle by viewModel.qrStyle.collectAsState()
    val enableUpiPayments by viewModel.enableUpiPayments.collectAsState()

    var tempUpiId by remember { mutableStateOf(upiId) }
    var tempMerchantName by remember { mutableStateOf(merchantName) }
    var tempNotePrefix by remember { mutableStateOf(notePrefix) }
    var tempQrStyle by remember { mutableStateOf(qrStyle) }
    var tempEnableUpi by remember { mutableStateOf(enableUpiPayments) }

    // Synchronize UI values when state updates from backing VM
    LaunchedEffect(upiId, merchantName, notePrefix, qrStyle, enableUpiPayments) {
        tempUpiId = upiId
        tempMerchantName = merchantName
        tempNotePrefix = notePrefix
        tempQrStyle = qrStyle
        tempEnableUpi = enableUpiPayments
    }

    val todayRevenue = bills.filter {
        val billDate = Calendar.getInstance().apply { timeInMillis = it.date }
        val today = Calendar.getInstance()
        billDate.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                billDate.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    }.sumOf { it.total }

    val totalSynced = bills.count { it.isSynced }
    val totalPending = bills.count { !it.isSynced }

    val currentTimeString = remember {
        val sdf = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault())
        sdf.format(Date())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // --- 1. HERO BRAND CONTAINER ---
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(EmeraldDark, Slate800)
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .border(
                        1.dp,
                        EmeraldPrimary.copy(alpha = 0.3f),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "VANI VOICE POS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                letterSpacing = 2.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Welcome back, Shopkeeper",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Slate50
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Store,
                            contentDescription = "Store icon",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = currentTimeString,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Slate50.copy(alpha = 0.7f)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // 3-Column metrics summary
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Today's Sales",
                                fontSize = 11.sp,
                                color = Slate50.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "₹${String.format("%.2f", todayRevenue)}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                        Column {
                            Text(
                                text = "Cloud Sync Feed",
                                fontSize = 11.sp,
                                color = Slate50.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "$totalSynced / ${bills.size} Synced",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate50
                            )
                        }
                        Column {
                            Text(
                                text = "Out. Credit",
                                fontSize = 11.sp,
                                color = Slate50.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "₹${String.format("%.0f", customers.sumOf { it.creditBalance })}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = RoseError
                            )
                        }
                    }
                }
            }
        }

        // --- 2. PRIMARY "NEW BILL" CTA BUTTON ---
        item {
            Button(
                onClick = onNewBillClick,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AddShoppingCart,
                    contentDescription = "New Bill",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "CREATE NEW INVOICE",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                    Text(
                        text = "Tap to launch Manual, Voice, or Quick checkouts",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }

        // --- 3. DYNAMIC UPI PAYMENT GATEWAY CONFIG ---
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showUpiConfig = !showUpiConfig },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = "UPI Settings",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Dynamic UPI QR Gateway",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Merchant ID: $upiId",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showUpiConfig) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Expand",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }

                    AnimatedVisibility(visible = showUpiConfig) {
                        Column {
                            Spacer(modifier = Modifier.height(16.dp))
                            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                "Store Owner Gateway Settings",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = EmeraldPrimary
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = tempUpiId,
                                onValueChange = { tempUpiId = it },
                                label = { Text("Store VPA (UPI ID)") },
                                placeholder = { Text("e.g. store@upi") },
                                leadingIcon = { Icon(Icons.Filled.AlternateEmail, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = tempMerchantName,
                                onValueChange = { tempMerchantName = it },
                                label = { Text("Merchant Name") },
                                placeholder = { Text("e.g. Vani Kirana Store") },
                                leadingIcon = { Icon(Icons.Filled.AccountBox, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = tempNotePrefix,
                                onValueChange = { tempNotePrefix = it },
                                label = { Text("Invoice prefix (for payment notes)") },
                                placeholder = { Text("e.g. VANI-POS") },
                                leadingIcon = { Icon(Icons.Filled.Label, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Enable Dynamic UPI Payments", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Switch(
                                    checked = tempEnableUpi,
                                    onCheckedChange = { tempEnableUpi = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary, checkedTrackColor = EmeraldLight)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    viewModel.updateUpiSettings(
                                        tempUpiId,
                                        tempMerchantName,
                                        tempNotePrefix,
                                        tempQrStyle,
                                        tempEnableUpi
                                    )
                                    showUpiConfig = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Save Gateway Parameters", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // --- 4. RECENT INVOICES LIST (TRANSACTIONS) ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Cash/UPI Invoices",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                if (bills.isNotEmpty()) {
                    Text(
                        text = "Total: ${bills.size} Bills",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
        }

        if (bills.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = "Empty",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "No transactions today.",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            fontSize = 13.sp
                        )
                        Text(
                            "Click 'Create New Invoice' above to make one.",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            items(bills.take(5)) { bill ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "INV-${bill.billNumber}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (bill.paymentMode == "UPI") EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
                                    ),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = bill.paymentMode,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (bill.paymentMode == "UPI") EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Customer: ${bill.customerName.ifEmpty { "Walk-in" }}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "₹${String.format("%.2f", bill.total)}",
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = { onViewReceipt(bill.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Print,
                                    contentDescription = "Print receipt",
                                    tint = RoyalIndigo,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DynamicQRCode(data: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sizePx = size.minDimension
        val cells = 21
        val cellSize = sizePx / cells

        // Draw background white
        drawRect(color = Color.White, size = size)

        // Draw 3 Corner finder patterns
        val finderPositions = listOf(
            Offset(0f, 0f),
            Offset((cells - 7) * cellSize, 0f),
            Offset(0f, (cells - 7) * cellSize)
        )

        // Draw corner finder blocks
        for (pos in finderPositions) {
            // Outer black square (7x7)
            drawRect(
                color = Color.Black,
                topLeft = pos,
                size = Size(7 * cellSize, 7 * cellSize)
            )
            // Inner white square (5x5)
            drawRect(
                color = Color.White,
                topLeft = Offset(pos.x + cellSize, pos.y + cellSize),
                size = Size(5 * cellSize, 5 * cellSize)
            )
            // Central black block (3x3)
            drawRect(
                color = Color.Black,
                topLeft = Offset(pos.x + 2 * cellSize, pos.y + 2 * cellSize),
                size = Size(3 * cellSize, 3 * cellSize)
            )
        }

        // Generate pseudo-random deterministic body cells from data hash
        val random = java.util.Random(data.hashCode().toLong())
        for (row in 0 until cells) {
            for (col in 0 until cells) {
                // Skip finder patterns
                if ((row < 8 && col < 8) || (row < 8 && col >= cells - 8) || (row >= cells - 8 && col < 8)) {
                    continue
                }
                // Timing patterns
                if (row == 6 || col == 6) {
                    if ((row + col) % 2 == 0) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(col * cellSize, row * cellSize),
                            size = Size(cellSize, cellSize)
                        )
                    }
                    continue
                }
                // Pseudo-random bit
                if (random.nextBoolean()) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(col * cellSize, row * cellSize),
                        size = Size(cellSize, cellSize)
                    )
                }
            }
        }
    }
}
