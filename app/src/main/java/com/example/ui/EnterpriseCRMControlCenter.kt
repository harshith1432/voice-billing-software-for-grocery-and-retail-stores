package com.example.ui

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

// High-fidelity data models for SaaS operations
data class EnterpriseTenant(
    val id: String,
    val name: String,
    val owner: String,
    val storesCount: Int,
    val devicesCount: Int,
    val status: String, // Active, Suspended
    val plan: String,
    val mrr: Double,
    val healthScore: Int,
    val syncStatus: String,
    val backupStatus: String,
    val connectedDevices: List<String>,
    val lastLogin: String,
    val notes: String = ""
)

data class SupportTicket(
    val id: String,
    val tenantName: String,
    val title: String,
    val priority: String, // Critical, High, Medium, Low
    val status: String, // Open, In Progress, Resolved
    val assignee: String,
    val timeAgo: String
)

data class AuditLogEntry(
    val timestamp: String,
    val actor: String,
    val action: String,
    val target: String,
    val ipAddress: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseCRMControlCenter(
    viewModel: BillingViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Tab state: dashboard, crm, subscriptions, ai, marketing, security
    var selectedTab by remember { mutableStateOf("dashboard") }

    // State collections
    var tenantsList by remember {
        mutableStateOf(
            listOf(
                EnterpriseTenant("TENT-01", "Star Supermarket", "K. Raghavan", 4, 12, "Active", "Enterprise Yearly", 45000.0, 98, "Synchronized", "Completed (2h ago)", listOf("Terminal BLR-A1", "Terminal BLR-A2", "Handheld MYS-B1"), "Live Now", "Key regional partner in Karnataka. Demands high uptime and fast local dialect offline caching."),
                EnterpriseTenant("TENT-02", "Modern Kirana & Store", "Amit Sharma", 1, 2, "Active", "Growth Monthly", 4999.0, 85, "Synchronized", "Completed (5h ago)", listOf("Terminal DEL-X1"), "2 hours ago", "Steady performance. Needs assistance setting up printer margin calibrations."),
                EnterpriseTenant("TENT-03", "Lulu Daily Retail", "Yusuf Ali", 18, 72, "Active", "Enterprise Custom", 280000.0, 99, "Synchronized", "Completed (15m ago)", listOf("Terminal LULU-COK-01", "Terminal LULU-COK-02", "Warehouse HYD-W3"), "Live Now", "High volume multi-tenant supermarket chain. Highly customized GST tax rules active."),
                EnterpriseTenant("TENT-04", "Fresh Veg Corner", "R. Deshpande", 2, 3, "Suspended", "Starter Monthly", 1999.0, 35, "Suspended", "Failed (Overdue)", listOf("Terminal PNE-Z1"), "4 days ago", "Suspended due to failed billing auto-renewals. Outstanding balance overdue."),
                EnterpriseTenant("TENT-05", "Apex Hypermarket", "Vikram Rathore", 5, 15, "Active", "Enterprise Yearly", 52000.0, 92, "Synchronized", "Completed (1d ago)", listOf("Terminal AMD-1", "Terminal AMD-2"), "1 day ago", "Standard yearly premium tenant. No support history."),
                EnterpriseTenant("TENT-06", "Nilgiris Franchise Depot", "S. Swaminathan", 8, 24, "Active", "Growth Monthly", 39999.0, 94, "Synchronized", "Completed (3h ago)", listOf("Terminal CHN-01", "Terminal CHN-02"), "1 hour ago", "Active in Chennai. Heavily utilizes Tamil speech aliases.")
            )
        )
    }

    var ticketsList by remember {
        mutableStateOf(
            listOf(
                SupportTicket("TKT-892", "Star Supermarket", "Kannada dialect custom voice alias not resolving in offline state", "High", "Open", "Rohan S.", "12 mins ago"),
                SupportTicket("TKT-891", "Fresh Veg Corner", "Failed subscription auto-debit retry schedule missing", "Critical", "In Progress", "Nisha M.", "1 hour ago"),
                SupportTicket("TKT-889", "Modern Kirana & Store", "Printer print-margin calibration offset requested", "Low", "Resolved", "Abhishek K.", "1 day ago"),
                SupportTicket("TKT-884", "Lulu Daily Retail", "Custom bulk product template JSON importer timeout", "High", "In Progress", "Siddharth P.", "3 hours ago")
            )
        )
    }

    var auditLogs by remember {
        mutableStateOf(
            listOf(
                AuditLogEntry("2026-07-17 12:20:15", "System Daemon", "Backup Synchronized", "DB Replica US-EAST-1", "10.0.0.45"),
                AuditLogEntry("2026-07-17 11:42:09", "Operations Admin", "Update Remote Config", "Model weights deployed v3.2", "192.168.1.112"),
                AuditLogEntry("2026-07-17 10:15:32", "Finance Team", "Invoice Processed", "TENT-03 - Lulu Retail (₹2,80,000)", "192.168.2.5"),
                AuditLogEntry("2026-07-17 08:05:44", "Security Monitor", "Remote Session Locked", "Terminal PNE-Z1 (TENT-04)", "10.0.4.88")
            )
        )
    }

    // Filter states
    var tenantSearchQuery by remember { mutableStateOf("") }
    var tenantStatusFilter by remember { mutableStateOf("All") }
    var selectedTenantForDetail by remember { mutableStateOf<EnterpriseTenant?>(null) }

    // Dialog states
    var showCouponDialog by remember { mutableStateOf(false) }
    var showBroadcastDialog by remember { mutableStateOf(false) }
    var showLogDetailsDialog by remember { mutableStateOf<AuditLogEntry?>(null) }

    // Metrics state
    var totalMrr by remember { mutableStateOf(423998.0) }
    var activeStoresCount by remember { mutableStateOf(38) }
    var voiceAccuracyRate by remember { mutableStateOf(97.8f) }
    var systemCpuLoad by remember { mutableStateOf(24f) }

    // AI Deployment progress state
    var aiDeployProgress by remember { mutableStateOf(0f) }
    var isAiDeploying by remember { mutableStateOf(false) }
    var aiDeployStatusText by remember { mutableStateOf("Ready") }
    val aiLogsList = remember { mutableStateListOf<String>() }

    // Real-time ticking simulation
    LaunchedEffect(Unit) {
        while (true) {
            delay(15000)
            totalMrr += Random.nextDouble(-100.0, 300.0)
            voiceAccuracyRate = (voiceAccuracyRate + Random.nextFloat() * 0.4f - 0.2f).coerceIn(95f, 99.9f)
            systemCpuLoad = Random.nextFloat() * 15f + 15f

            val randomTenant = tenantsList.random()
            val actions = listOf("Access Token Rotated", "Sync Ping Received", "Cache Purged", "Offline Bill Generated")
            auditLogs = listOf(
                AuditLogEntry(
                    timestamp = "2026-07-17 12:23:42",
                    actor = "Terminal ${randomTenant.id}",
                    action = actions.random(),
                    target = randomTenant.name,
                    ipAddress = "10.0.1.${Random.nextInt(10, 250)}"
                )
            ) + auditLogs.take(15)
        }
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = RoyalIndigo,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Vani Platform Control Center",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Text(
                            "Enterprise SaaS Operations, Tenant CRM & Voice AI Infrastructure Dashboard",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Exit CRM")
                    }
                },
                actions = {
                    Badge(
                        containerColor = EmeraldPrimary,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            "LIVE OPERATIONS",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                )
            )
        }
    ) { paddingValues ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isWideScreen = LocalContext.current.resources.configuration.screenWidthDp >= 720

            if (isWideScreen) {
                NavigationDrawerRail(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    totalMrr = totalMrr,
                    activeStores = activeStoresCount
                )
                Divider(modifier = Modifier.fillMaxHeight().width(1.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (!isWideScreen) {
                    ScrollableTabRow(
                        selectedTabIndex = when (selectedTab) {
                            "dashboard" -> 0
                            "crm" -> 1
                            "subscriptions" -> 2
                            "ai" -> 3
                            "marketing" -> 4
                            "security" -> 5
                            else -> 0
                        },
                        edgePadding = 16.dp,
                        containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                    ) {
                        val mobileTabs = listOf(
                            "dashboard" to "Dashboard",
                            "crm" to "CRM & Stores",
                            "subscriptions" to "Billing Engine",
                            "ai" to "Voice AI Ops",
                            "marketing" to "Announcements",
                            "security" to "Infra & Audit"
                        )
                        mobileTabs.forEach { (tabId, label) ->
                            Tab(
                                selected = selectedTab == tabId,
                                onClick = { selectedTab = tabId },
                                text = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedTab) {
                        "dashboard" -> DashboardView(
                            mrr = totalMrr,
                            storesCount = activeStoresCount,
                            voiceAccuracy = voiceAccuracyRate,
                            cpu = systemCpuLoad,
                            auditLogs = auditLogs,
                            tickets = ticketsList
                        )
                        "crm" -> CRMView(
                            tenants = tenantsList,
                            searchQuery = tenantSearchQuery,
                            onSearchQueryChanged = { tenantSearchQuery = it },
                            statusFilter = tenantStatusFilter,
                            onStatusFilterChanged = { tenantStatusFilter = it },
                            onSuspendToggle = { tenantId ->
                                tenantsList = tenantsList.map {
                                    if (it.id == tenantId) {
                                        val newStatus = if (it.status == "Suspended") "Active" else "Suspended"
                                        val newHealth = if (newStatus == "Suspended") 35 else 90
                                        it.copy(status = newStatus, healthScore = newHealth)
                                    } else it
                                }
                                Toast.makeText(context, "Tenant status updated successfully", Toast.LENGTH_SHORT).show()
                            },
                            onRemoteLock = { tenantId ->
                                Toast.makeText(context, "Dispatched Secure Remote Lock to all active devices on Tenant $tenantId", Toast.LENGTH_LONG).show()
                                auditLogs = listOf(
                                    AuditLogEntry("2026-07-17 12:24:00", "Platform Admin", "Dispatched Remote Lock", "Tenant $tenantId Devices", "192.168.1.11")
                                ) + auditLogs
                            },
                            onTriggerBackup = { tenantId ->
                                Toast.makeText(context, "Initiated on-demand backup for tenant $tenantId. Syncing S3...", Toast.LENGTH_SHORT).show()
                                tenantsList = tenantsList.map {
                                    if (it.id == tenantId) it.copy(backupStatus = "Completed (Just Now)") else it
                                }
                            },
                            selectedTenant = selectedTenantForDetail,
                            onSelectTenant = { selectedTenantForDetail = it }
                        )
                        "subscriptions" -> SubscriptionsView(
                            mrr = totalMrr,
                            onOpenCouponDialog = { showCouponDialog = true }
                        )
                        "ai" -> VoiceAIOpsView(
                            voiceAccuracy = voiceAccuracyRate,
                            isDeploying = isAiDeploying,
                            deployProgress = aiDeployProgress,
                            statusText = aiDeployStatusText,
                            logs = aiLogsList,
                            onStartDeployment = {
                                isAiDeploying = true
                                aiDeployProgress = 0f
                                scope.launch {
                                    aiLogsList.clear()
                                    val logs = listOf(
                                        "Initializing cloud build environment on Kubernetes cluster...",
                                        "Pulling pipeline source branch main/ml-voice-models...",
                                        "Validating regional vocabulary models (Kannada, Tamil, Telugu, Hindi)...",
                                        "Compiling multi-dialect phoneme dataset...",
                                        "Running visual accuracy and bias regression unit tests...",
                                        "Generating unified GZIP binary distribution package (Size: 142.4 MB)...",
                                        "Rolling update initiated across edge billing terminals...",
                                        "SaaS Remote Config variables synchronized automatically.",
                                        "Model v3.3-Production deployed successfully! Traffic weight = 100%."
                                    )
                                    for (i in logs.indices) {
                                        aiDeployStatusText = "Deploying Step ${i + 1}/${logs.size}"
                                        aiDeployProgress = (i + 1).toFloat() / logs.size
                                        aiLogsList.add("[INFO] ${logs[i]}")
                                        delay(1000)
                                    }
                                    isAiDeploying = false
                                    aiDeployStatusText = "Deploy Completed"
                                    voiceAccuracyRate = 99.2f
                                    Toast.makeText(context, "Speech AI model v3.3-production hot-deployed!", Toast.LENGTH_LONG).show()
                                }
                            }
                        )
                        "marketing" -> MarketingView(
                            onOpenBroadcastDialog = { showBroadcastDialog = true }
                        )
                        "security" -> SecurityView(
                            auditLogs = auditLogs,
                            cpu = systemCpuLoad,
                            onSelectLog = { showLogDetailsDialog = it }
                        )
                    }
                }
            }
        }
    }

    // Coupon Builder Dialog
    if (showCouponDialog) {
        var promoCode by remember { mutableStateOf("") }
        var discountPct by remember { mutableStateOf("15") }
        AlertDialog(
            onDismissRequest = { showCouponDialog = false },
            title = { Text("Generate Promo Coupon Code", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Create a global discount token applicable on Stripe or Razorpay invoice gates.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                    OutlinedTextField(
                        value = promoCode,
                        onValueChange = { promoCode = it.uppercase() },
                        label = { Text("Promo/Coupon Code") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = discountPct,
                        onValueChange = { discountPct = it },
                        label = { Text("Discount Percentage (%)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (promoCode.isNotEmpty()) {
                            Toast.makeText(context, "Promo Code $promoCode ($discountPct% Off) successfully active on gateway servers!", Toast.LENGTH_LONG).show()
                            showCouponDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalIndigo)
                ) {
                    Text("Activate Coupon")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCouponDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Announcements/Broadcasts Dialog
    if (showBroadcastDialog) {
        var alertTitle by remember { mutableStateOf("") }
        var alertBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBroadcastDialog = false },
            title = { Text("Compose Platform Broadcast", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text("Broadcast real-time push alerts, release notes, or maintenance schedules instantly.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(0.6f))
                    OutlinedTextField(
                        value = alertTitle,
                        onValueChange = { alertTitle = it },
                        label = { Text("Broadcast Heading") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = alertBody,
                        onValueChange = { alertBody = it },
                        label = { Text("Alert message") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (alertTitle.isNotEmpty()) {
                            Toast.makeText(context, "Broadcast queued! Dispatched.", Toast.LENGTH_LONG).show()
                            auditLogs = listOf(
                                AuditLogEntry("2026-07-17 12:23:55", "Marketing Admin", "Queued Broadcast", alertTitle, "192.168.1.11")
                            ) + auditLogs
                            showBroadcastDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Dispatch Blast")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBroadcastDialog = false }) {
                    Text("Dismiss")
                }
            }
        )
    }

    // Audit Log Detail Dialog
    showLogDetailsDialog?.let { log ->
        AlertDialog(
            onDismissRequest = { showLogDetailsDialog = null },
            title = { Text("Security Audit Ledger Detail", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Timestamp:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(log.timestamp, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Actor Entity:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(log.actor, fontSize = 13.sp, color = RoyalIndigo, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Dispatched Action:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(log.action, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Affected Target:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(log.target, fontSize = 13.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Caller IP Node:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(log.ipAddress, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDetailsDialog = null }) {
                    Text("Close Ledger")
                }
            }
        )
    }
}

@Composable
fun DashboardView(
    mrr: Double,
    storesCount: Int,
    voiceAccuracy: Float,
    cpu: Float,
    auditLogs: List<AuditLogEntry>,
    tickets: List<SupportTicket>
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KPIMetricCard(
                modifier = Modifier.weight(1f),
                title = "Monthly Recurring Revenue",
                value = "₹${"%,.2f".format(mrr)}",
                change = "+12.4% MoM",
                icon = Icons.Filled.Payments,
                color = EmeraldPrimary
            )
            KPIMetricCard(
                modifier = Modifier.weight(1f),
                title = "Active Cloud Sync Stores",
                value = "$storesCount Stores",
                change = "48 Devices Active",
                icon = Icons.Filled.Storefront,
                color = RoyalIndigo
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KPIMetricCard(
                modifier = Modifier.weight(1f),
                title = "AI Voice Accuracy Rate",
                value = "${"%.1f".format(voiceAccuracy)}%",
                change = "920k Audio Inferences",
                icon = Icons.Filled.RecordVoiceOver,
                color = AmberAccent
            )
            KPIMetricCard(
                modifier = Modifier.weight(1f),
                title = "SaaS Infrastructure Load",
                value = "${"%.1f".format(cpu)}% CPU",
                change = "All systems healthy",
                icon = Icons.Filled.Dns,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Active Platform Transaction Volumes", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Live transaction values processed through Razorpay API integrations.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Badge(containerColor = EmeraldPrimary.copy(alpha = 0.12f)) {
                        Text("₹8.4L Total Volume", color = EmeraldPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                SaaSTrendLineChart()
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.weight(1.2f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Urgent Help Desk Tickets (SLA Queue)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    tickets.take(3).forEach { tkt ->
                        SupportTicketRowItem(tkt)
                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Realtime Platform Activity Stream", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    auditLogs.take(3).forEach { log ->
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(if (log.action.contains("Lock")) RoseError else EmeraldPrimary, CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(log.action, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("By ${log.actor} on ${log.target}", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(start = 16.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CRMView(
    tenants: List<EnterpriseTenant>,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    statusFilter: String,
    onStatusFilterChanged: (String) -> Unit,
    onSuspendToggle: (String) -> Unit,
    onRemoteLock: (String) -> Unit,
    onTriggerBackup: (String) -> Unit,
    selectedTenant: EnterpriseTenant?,
    onSelectTenant: (EnterpriseTenant?) -> Unit
) {
    val filteredTenants = tenants.filter {
        (statusFilter == "All" || it.status.equals(statusFilter, ignoreCase = true)) &&
                (it.name.contains(searchQuery, ignoreCase = true) || it.owner.contains(searchQuery, ignoreCase = true))
    }

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(modifier = Modifier.weight(1.3f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = { Text("Search star organizations, owners, branches...") },
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true
                )

                listOf("All", "Active", "Suspended").forEach { f ->
                    FilterChip(
                        selected = statusFilter == f,
                        onClick = { onStatusFilterChanged(f) },
                        label = { Text(f) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(modifier = Modifier.fillMaxSize()) {
                LazyColumn(modifier = Modifier.padding(12.dp)) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp)
                        ) {
                            Text("ORGANIZATION / OWNER", modifier = Modifier.weight(1.2f), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("SUITE / BILLS", modifier = Modifier.weight(0.8f), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center)
                            Text("HEALTH SCORE", modifier = Modifier.weight(0.7f), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center)
                            Text("STATUS", modifier = Modifier.weight(0.6f), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center)
                        }
                    }

                    if (filteredTenants.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.FolderOpen, null, tint = Color.Gray, modifier = Modifier.size(48.dp))
                                    Text("No matching operational tenants in CRM record", color = Color.Gray)
                                }
                            }
                        }
                    } else {
                        items(filteredTenants) { tenant ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTenant(tenant) }
                                    .background(
                                        if (selectedTenant?.id == tenant.id) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                                        else Color.Transparent
                                    )
                                    .padding(vertical = 12.dp, horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1.2f)) {
                                    Text(tenant.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(tenant.owner, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(modifier = Modifier.size(4.dp).background(Color.Gray, CircleShape))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tenant.id, fontSize = 10.sp, color = RoyalIndigo, fontFamily = FontFamily.Monospace)
                                    }
                                }

                                Column(modifier = Modifier.weight(0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(tenant.plan, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${tenant.storesCount} outlets", fontSize = 10.sp, color = Color.Gray)
                                }

                                Box(modifier = Modifier.weight(0.7f), contentAlignment = Alignment.Center) {
                                    Badge(
                                        containerColor = when {
                                            tenant.healthScore > 90 -> EmeraldPrimary.copy(alpha = 0.12f)
                                            tenant.healthScore > 60 -> AmberAccent.copy(alpha = 0.12f)
                                            else -> RoseError.copy(alpha = 0.12f)
                                        }
                                    ) {
                                        Text(
                                            "${tenant.healthScore}%",
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                tenant.healthScore > 90 -> EmeraldPrimary
                                                tenant.healthScore > 60 -> AmberAccent
                                                else -> RoseError
                                            },
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Box(modifier = Modifier.weight(0.6f), contentAlignment = Alignment.Center) {
                                    Badge(
                                        containerColor = if (tenant.status == "Active") EmeraldPrimary else RoseError
                                    ) {
                                        Text(tenant.status, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                    }
                                }
                            }
                            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
        ) {
            if (selectedTenant == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(Icons.Filled.AccountTree, null, tint = RoyalIndigo.copy(alpha = 0.4f), modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Select an Organization Tenant to view live devices, active storage synchronization, health parameters, and execute operational control commands.", textAlign = TextAlign.Center, fontSize = 12.sp, color = Color.Gray)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(selectedTenant.name, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("Lead Owner: ${selectedTenant.owner}", fontSize = 12.sp, color = Color.Gray)
                        }
                        IconButton(onClick = { onSelectTenant(null) }) {
                            Icon(Icons.Filled.Close, "Deselect")
                        }
                    }

                    Divider()

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DetailIndicator("Monthly Rev", "₹${"%,.0f".format(selectedTenant.mrr)}", Icons.Filled.TrendingUp, Modifier.weight(1f))
                        DetailIndicator("Backup Status", selectedTenant.backupStatus, Icons.Filled.CloudDone, Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DetailIndicator("Cloud Sync", selectedTenant.syncStatus, Icons.Filled.Sync, Modifier.weight(1f))
                        DetailIndicator("Last Operator", selectedTenant.lastLogin, Icons.Filled.History, Modifier.weight(1f))
                    }

                    Text("Connected Android Terminal Devices (${selectedTenant.devicesCount}):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            selectedTenant.connectedDevices.forEach { dev ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.PhoneAndroid, null, tint = RoyalIndigo, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(dev, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(modifier = Modifier.weight(1f))
                                    Badge(containerColor = EmeraldPrimary.copy(alpha = 0.15f)) {
                                        Text("ONLINE", color = EmeraldPrimary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Text("Operational Memo & Compliance:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = AmberAccent.copy(alpha = 0.05f)),
                        border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedTenant.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(10.dp))
                    }

                    Divider()

                    Text("Tenant Remote Administrative Actions", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSuspendToggle(selectedTenant.id) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedTenant.status == "Suspended") EmeraldPrimary else RoseError
                            ),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Icon(
                                if (selectedTenant.status == "Suspended") Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (selectedTenant.status == "Suspended") "Re-Activate" else "Suspend", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { onTriggerBackup(selectedTenant.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalIndigo),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Icon(Icons.Filled.Backup, null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Force Sync", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = { onRemoteLock(selectedTenant.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray),
                        modifier = Modifier.fillMaxWidth().height(40.dp)
                    ) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(14.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Remote Lock Terminal Desks", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionsView(
    mrr: Double,
    onOpenCouponDialog: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vani SaaS Billing & Payments Core", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Automated recurring billing cycles via Stripe checkout webhooks.", color = Color.White.copy(0.8f), fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Current MRR: ₹${"%,.2f".format(mrr)} | ARR: ₹${"%,.2f".format(mrr * 12)}", color = EmeraldLight, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onOpenCouponDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = RoyalIndigo),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Filled.Discount, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate Coupon", fontWeight = FontWeight.Bold)
                }
            }
        }

        Text("Active Billing Plan Packages Configured:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlanCard(
                name = "SaaS Starter Pack",
                price = "₹1,999 / mo",
                features = listOf("1 Store Terminal", "Unlimited Local Offline Bills", "Basic Speech AI Aliases", "Local Printer Config", "Weekly Cloud Sync Backups"),
                modifier = Modifier.weight(1f),
                badgeColor = Color.Gray
            )

            PlanCard(
                name = "Merchant Growth Pack",
                price = "₹4,999 / mo",
                features = listOf("3 Synced Terminals", "Continuous Voice Billing mode", "Advanced Gemini Speech learning", "Live SMS/WhatsApp invoices", "Daily Automated S3 replica"),
                modifier = Modifier.weight(1f),
                badgeColor = EmeraldPrimary
            )

            PlanCard(
                name = "Enterprise Enterprise Pack",
                price = "₹12,000 / mo",
                features = listOf("Unlimited Multi-Outlet Sync", "SaaS Admin Dashboard", "Custom regional accent tuning", "Direct GST accounting portal", "SLA Support and Hardware lock"),
                modifier = Modifier.weight(1f),
                badgeColor = RoyalIndigo
            )
        }
    }
}

@Composable
fun VoiceAIOpsView(
    voiceAccuracy: Float,
    isDeploying: Boolean,
    deployProgress: Float,
    statusText: String,
    logs: List<String>,
    onStartDeployment: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            Card(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Edge Voice Recognition Accuracy", fontSize = 12.sp, color = Color.Gray)
                    Text("${"%.2f".format(voiceAccuracy)}%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Text("Benchmark target is > 95%", fontSize = 11.sp, color = Color.Gray)
                }
            }
            Card(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("SaaS Speech Inference Latency", fontSize = 12.sp, color = Color.Gray)
                    Text("142 ms", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = RoyalIndigo)
                    Text("98.5% responses sub-150ms", fontSize = 11.sp, color = Color.Gray)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("SaaS Speech AI Model Hot-Deployment Console", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Remotely trigger an incremental update to language packs, region phonemes, and offline vocabulary weights.", fontSize = 11.sp, color = Color.Gray)
                    }

                    Button(
                        onClick = onStartDeployment,
                        enabled = !isDeploying,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalIndigo)
                    ) {
                        if (isDeploying) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Filled.CloudUpload, null)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Deploy Model v3.3")
                    }
                }

                if (isDeploying || logs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Deployment Progress: $statusText", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    LinearProgressIndicator(
                        progress = deployProgress,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        color = EmeraldPrimary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Infrastructure Deployment Console Pipeline Logs:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .background(Color.Black, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(logs) { log ->
                                Text(
                                    log,
                                    color = Color.Green,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(bottom = 4.dp)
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
fun MarketingView(
    onOpenBroadcastDialog: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = AmberAccent.copy(alpha = 0.08f)),
            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Broadcast & Notification Campaigns", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AmberAccent)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Push transactional maintenance notifications, alerts, features release bulletins, and billing alerts to all merchant accounts.", fontSize = 12.sp)
                }
                Button(
                    onClick = onOpenBroadcastDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent)
                ) {
                    Icon(Icons.Filled.Campaign, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch Campaign", fontWeight = FontWeight.Bold)
                }
            }
        }

        Text("Campaign Analytics Performance", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            CampaignStatCard("Notification Open Rate", "94.2%", "Benchmark targets > 90%", Modifier.weight(1f))
            CampaignStatCard("In-App Banner CTR", "68.5%", "High contextual clickthrough", Modifier.weight(1f))
            CampaignStatCard("SMS / WhatsApp Delivered", "99.8%", "Multi-region fallback online", Modifier.weight(1f))
        }
    }
}

@Composable
fun SecurityView(
    auditLogs: List<AuditLogEntry>,
    cpu: Float,
    onSelectLog: (AuditLogEntry) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Vani Platform Multi-Region Health & Compliance", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("All regional databases, Redis nodes and background Celery engines reporting optimal status.", fontSize = 12.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    InfraStatusBadge("Main PostgreSQL DB", "ONLINE (0ms lag)", true)
                    InfraStatusBadge("Redis In-Memory Node", "ONLINE (2ms delay)", true)
                    InfraStatusBadge("Celery Workers queue", "IDLE (0 tasks queued)", true)
                }
            }
        }

        Text("Security System Audit Ledger:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp)
                ) {
                    Text("TIMESTAMP", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("ACTOR ENTITY", modifier = Modifier.weight(1.2f), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("DISPATCHED ACTION", modifier = Modifier.weight(1.5f), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("IP ADDRESS", modifier = Modifier.weight(0.8f), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center)
                }

                auditLogs.forEach { log ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLog(log) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(log.timestamp.split(" ")[1], modifier = Modifier.weight(1f), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text(log.actor, modifier = Modifier.weight(1.2f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RoyalIndigo)
                        Text(log.action, modifier = Modifier.weight(1.5f), fontSize = 12.sp)
                        Text(log.ipAddress, modifier = Modifier.weight(0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                    }
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
                }
            }
        }
    }
}

// --- SUPPORTING REUSABLE CRM COMPOSABLES ---

@Composable
fun NavigationDrawerRail(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    totalMrr: Double,
    activeStores: Int
) {
    Column(
        modifier = Modifier
            .width(260.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("COMMAND CENTER", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))

            listOf(
                Triple("dashboard", "Dashboard Hub", Icons.Filled.Dashboard),
                Triple("crm", "CRM & Tenants", Icons.Filled.AccountTree),
                Triple("subscriptions", "Stripe Billing Engine", Icons.Filled.Payments),
                Triple("ai", "Voice AI Infrastructure", Icons.Filled.SettingsVoice),
                Triple("marketing", "Notification Broadcasts", Icons.Filled.Campaign),
                Triple("security", "Security & System Logs", Icons.Filled.Shield)
            ).forEach { (id, label, icon) ->
                NavigationRailRowItem(
                    selected = selectedTab == id,
                    label = label,
                    icon = icon,
                    onClick = { onTabSelected(id) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("SAAS STATS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total ARR:", fontSize = 11.sp)
                    Text("₹${"%,.0f".format(totalMrr * 12)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tenants:", fontSize = 11.sp)
                    Text("$activeStores Online", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun NavigationRailRowItem(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp)),
        color = if (selected) RoyalIndigo.copy(alpha = 0.15f) else Color.Transparent,
        onClick = onClick
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) RoyalIndigo else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) RoyalIndigo else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun KPIMetricCard(
    title: String,
    value: String,
    change: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(6.dp))
                Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(change, fontSize = 11.sp, color = color, fontWeight = FontWeight.Bold)
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(color.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun SupportTicketRowItem(ticket: SupportTicket) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    when (ticket.priority) {
                        "Critical" -> RoseError.copy(alpha = 0.1f)
                        "High" -> AmberAccent.copy(alpha = 0.1f)
                        else -> RoyalIndigo.copy(alpha = 0.1f)
                    },
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                ticket.priority.take(1),
                fontWeight = FontWeight.Bold,
                color = when (ticket.priority) {
                    "Critical" -> RoseError
                    "High" -> AmberAccent
                    else -> RoyalIndigo
                }
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(ticket.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ticket.tenantName, fontSize = 11.sp, color = Color.Gray)
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.size(3.dp).background(Color.Gray, CircleShape))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ID: ${ticket.id}", fontSize = 10.sp, color = RoyalIndigo, fontFamily = FontFamily.Monospace)
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Badge(
                containerColor = when (ticket.status) {
                    "Open" -> RoseError.copy(alpha = 0.12f)
                    "In Progress" -> AmberAccent.copy(alpha = 0.12f)
                    else -> EmeraldPrimary.copy(alpha = 0.12f)
                }
            ) {
                Text(
                    ticket.status,
                    color = when (ticket.status) {
                        "Open" -> RoseError
                        "In Progress" -> AmberAccent
                        else -> EmeraldPrimary
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            Text(ticket.timeAgo, fontSize = 10.sp, color = Color.Gray)
        }
    }
}

@Composable
fun DetailIndicator(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = RoyalIndigo, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(label, fontSize = 10.sp, color = Color.Gray)
                Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun PlanCard(
    name: String,
    price: String,
    features: List<String>,
    badgeColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Box(modifier = Modifier.size(8.dp).background(badgeColor, CircleShape))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(price, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = badgeColor)

            Spacer(modifier = Modifier.height(12.dp))
            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(12.dp))

            features.forEach { feat ->
                Row(modifier = Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(feat, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
fun CampaignStatCard(label: String, value: String, benchmark: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 11.sp, color = Color.Gray)
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = RoyalIndigo)
            Text(benchmark, fontSize = 10.sp, color = Color.LightGray)
        }
    }
}

@Composable
fun InfraStatusBadge(label: String, statusText: String, active: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).background(if (active) EmeraldPrimary else RoseError, CircleShape))
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(statusText, fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
}

@Composable
fun SaaSTrendLineChart() {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .padding(top = 10.dp)
    ) {
        val width = size.width
        val height = size.height

        val points = listOf(
            Offset(0f, height * 0.85f),
            Offset(width * 0.15f, height * 0.72f),
            Offset(width * 0.3f, height * 0.78f),
            Offset(width * 0.45f, height * 0.45f),
            Offset(width * 0.6f, height * 0.55f),
            Offset(width * 0.75f, height * 0.25f),
            Offset(width * 0.9f, height * 0.35f),
            Offset(width, height * 0.15f)
        )

        for (i in 1..4) {
            val y = height * (i * 0.2f)
            drawLine(
                color = Color.Gray.copy(alpha = 0.1f),
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val pathArea = Path().apply {
            moveTo(0f, height)
            lineTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                val pPrev = points[i - 1]
                val pCurr = points[i]
                cubicTo(
                    (pPrev.x + pCurr.x) / 2, pPrev.y,
                    (pPrev.x + pCurr.x) / 2, pCurr.y,
                    pCurr.x, pCurr.y
                )
            }
            lineTo(width, height)
            close()
        }

        drawPath(
            path = pathArea,
            brush = Brush.verticalGradient(
                colors = listOf(RoyalIndigo.copy(alpha = 0.25f), Color.Transparent),
                startY = 0f,
                endY = height
            )
        )

        val pathLine = Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                val pPrev = points[i - 1]
                val pCurr = points[i]
                cubicTo(
                    (pPrev.x + pCurr.x) / 2, pPrev.y,
                    (pPrev.x + pCurr.x) / 2, pCurr.y,
                    pCurr.x, pCurr.y
                )
            }
        }

        drawPath(
            path = pathLine,
            color = RoyalIndigo,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        points.forEach { pt ->
            drawCircle(
                color = EmeraldPrimary,
                radius = 4.dp.toPx(),
                center = pt
            )
            drawCircle(
                color = Color.White,
                radius = 2.dp.toPx(),
                center = pt
            )
        }
    }
}
