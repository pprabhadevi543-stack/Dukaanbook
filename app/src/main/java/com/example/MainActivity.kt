package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ShopRepository
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.i18n.LanguagePreferences
import com.example.i18n.StringProvider
import com.example.model.StockItem
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BillingScreen
import com.example.ui.screens.BillsAndLedgerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguageToggleChip
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShopSetupScreen
import com.example.ui.screens.StockScreen
import com.example.ui.screens.signOutUser
import com.example.ui.theme.DukaanBookTheme
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.PaidGreenContainer
import com.example.ui.theme.PartialAmber
import com.example.ui.theme.PartialAmberContainer
import com.example.util.observeConnectivity
import com.example.viewmodel.ShopViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

enum class MainTab {
    HOME, STOCK, BILLING, HISTORY, SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val langPrefs = remember { LanguagePreferences(context.applicationContext) }
            val language by langPrefs.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.EN)
            val strings = remember(language) { StringProvider.forLanguage(language) }

            DukaanBookTheme(isHindi = language == AppLanguage.HI) {
                DukaanBookRoot(
                    strings = strings,
                    language = language,
                    onToggleLanguage = {
                        scope.launch {
                            val next = if (language == AppLanguage.EN) AppLanguage.HI else AppLanguage.EN
                            langPrefs.setLanguage(next)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DukaanBookRoot(
    strings: AppStrings,
    language: AppLanguage,
    onToggleLanguage: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            strings = strings,
            language = language,
            onToggleLanguage = onToggleLanguage,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        val email = user.email.orEmpty().lowercase()
        val displayName = user.displayName.orEmpty().ifBlank { email.substringBefore("@") }
        key(uid) {
            AuthenticatedShopShell(
                strings = strings,
                language = language,
                currentUserId = uid,
                currentUserEmail = email,
                currentUserName = displayName,
                onToggleLanguage = onToggleLanguage
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShopShell(
    strings: AppStrings,
    language: AppLanguage,
    currentUserId: String,
    currentUserEmail: String,
    currentUserName: String,
    onToggleLanguage: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                ShopViewModel(
                    repository = ShopRepository(app),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val shopsState by viewModel.shopsState.collectAsStateWithLifecycle()
    val selectedShop by viewModel.selectedShop.collectAsStateWithLifecycle()
    val role by viewModel.userRole.collectAsStateWithLifecycle()
    val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
    val customersState by viewModel.customersState.collectAsStateWithLifecycle()
    val billsState by viewModel.billsState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffState.collectAsStateWithLifecycle()
    val dailySummary by viewModel.dailySummary.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val isOnline by remember { observeConnectivity(context) }.collectAsStateWithLifecycle(initialValue = true)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val signOutAction = {
        signOutUser(credentialManager, scope)
    }

    when (val sState = shopsState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            ShopSetupScreen(
                strings = strings,
                language = language,
                userEmail = currentUserEmail,
                isBusy = isBusy,
                onToggleLanguage = onToggleLanguage,
                onCreateShop = viewModel::createShop,
                onRefreshCheck = viewModel::refreshShops,
                onSignOut = signOutAction
            )
        }
        is UiState.Success -> {
            val activeShop = selectedShop
            if (activeShop == null) {
                ShopSetupScreen(
                    strings = strings,
                    language = language,
                    userEmail = currentUserEmail,
                    isBusy = isBusy,
                    onToggleLanguage = onToggleLanguage,
                    onCreateShop = viewModel::createShop,
                    onRefreshCheck = viewModel::refreshShops,
                    onSignOut = signOutAction
                )
            } else {
                var currentTab by remember { mutableStateOf(MainTab.HOME) }
                var historyInitialTab by remember { mutableIntStateOf(0) }
                var pendingStockInItem by remember { mutableStateOf<StockItem?>(null) }

                if (currentTab != MainTab.HOME) {
                    BackHandler { currentTab = MainTab.HOME }
                }

                val items = (itemsState as? UiState.Success)?.data.orEmpty()
                val customers = (customersState as? UiState.Success)?.data.orEmpty()
                val bills = (billsState as? UiState.Success)?.data.orEmpty()
                val staffList = (staffState as? UiState.Success)?.data.orEmpty()

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            title = {
                                Column {
                                    Text(
                                        text = activeShop.shopName,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (role == UserRole.OWNER) strings.ownerBadge else strings.staffBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            color = if (isOnline) PaidGreenContainer else PartialAmberContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                                    contentDescription = null,
                                                    tint = if (isOnline) PaidGreen else PartialAmber,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = if (isOnline) strings.onlineLabel else strings.offlineLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isOnline) PaidGreen else PartialAmber
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            actions = {
                                LanguageToggleChip(
                                    language = language,
                                    onToggle = onToggleLanguage,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NavigationBarItem(
                                selected = currentTab == MainTab.HOME,
                                onClick = { currentTab = MainTab.HOME },
                                icon = { Icon(Icons.Default.Home, contentDescription = strings.navHome) },
                                label = { Text(strings.navHome, maxLines = 1) },
                                modifier = Modifier.testTag("nav_home")
                            )
                            NavigationBarItem(
                                selected = currentTab == MainTab.STOCK,
                                onClick = { currentTab = MainTab.STOCK },
                                icon = { Icon(Icons.Default.Inventory2, contentDescription = strings.navStock) },
                                label = { Text(strings.navStock, maxLines = 1) },
                                modifier = Modifier.testTag("nav_stock")
                            )
                            NavigationBarItem(
                                selected = currentTab == MainTab.BILLING,
                                onClick = { currentTab = MainTab.BILLING },
                                icon = {
                                    Icon(
                                        Icons.Default.ShoppingCartCheckout,
                                        contentDescription = strings.navBilling
                                    )
                                },
                                label = {
                                    val count = cart.size
                                    Text(
                                        if (count > 0) "${strings.navBilling} ($count)" else strings.navBilling,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("nav_billing")
                            )
                            NavigationBarItem(
                                selected = currentTab == MainTab.HISTORY,
                                onClick = { currentTab = MainTab.HISTORY },
                                icon = { Icon(Icons.Default.ReceiptLong, contentDescription = strings.navBills) },
                                label = { Text(strings.navBills, maxLines = 1) },
                                modifier = Modifier.testTag("nav_history")
                            )
                            NavigationBarItem(
                                selected = currentTab == MainTab.SETTINGS,
                                onClick = { currentTab = MainTab.SETTINGS },
                                icon = { Icon(Icons.Default.MoreHoriz, contentDescription = strings.navSettings) },
                                label = { Text(strings.navSettings, maxLines = 1) },
                                modifier = Modifier.testTag("nav_settings")
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            MainTab.HOME -> HomeScreen(
                                strings = strings,
                                role = role,
                                summary = dailySummary,
                                items = items,
                                customers = customers,
                                onGoToBilling = { currentTab = MainTab.BILLING },
                                onGoToStock = { currentTab = MainTab.STOCK },
                                onGoToLedger = {
                                    historyInitialTab = 1
                                    currentTab = MainTab.HISTORY
                                },
                                onQuickStockIn = { item ->
                                    pendingStockInItem = item
                                    currentTab = MainTab.STOCK
                                }
                            )
                            MainTab.STOCK -> StockScreen(
                                strings = strings,
                                language = language,
                                role = role,
                                items = items,
                                initialStockInItem = pendingStockInItem,
                                onConsumeInitialStockIn = { pendingStockInItem = null },
                                onSaveItem = { existingId, name, category, barcode, purchase, selling, qty, unit, alert ->
                                    viewModel.saveStockItem(
                                        existingId = existingId,
                                        name = name,
                                        category = category,
                                        barcode = barcode,
                                        purchasePrice = purchase,
                                        sellingPrice = selling,
                                        quantity = qty,
                                        unit = unit,
                                        lowStockAlert = alert,
                                        onDone = {}
                                    )
                                },
                                onDeleteItem = viewModel::deleteStockItem,
                                onStockIn = { item, addedQty, note ->
                                    viewModel.recordStockIn(item, addedQty, note) {}
                                }
                            )
                            MainTab.BILLING -> BillingScreen(
                                strings = strings,
                                language = language,
                                shop = activeShop,
                                items = items,
                                customers = customers,
                                cart = cart,
                                isBusy = isBusy,
                                onAddToCart = { viewModel.addToCart(it) },
                                onUpdateCartQty = viewModel::updateCartQty,
                                onCreateCustomer = viewModel::createCustomer,
                                onSaveBill = viewModel::saveBill
                            )
                            MainTab.HISTORY -> BillsAndLedgerScreen(
                                strings = strings,
                                language = language,
                                shop = activeShop,
                                bills = bills,
                                customers = customers,
                                initialTab = historyInitialTab,
                                onCollectUdhaar = { customer, amt ->
                                    viewModel.recordUdhaarPayment(customer, amt) {}
                                }
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                strings = strings,
                                language = language,
                                role = role,
                                userEmail = currentUserEmail,
                                shop = activeShop,
                                staffList = staffList,
                                items = items,
                                bills = bills,
                                customers = customers,
                                isBusy = isBusy,
                                onToggleLanguage = onToggleLanguage,
                                onSaveShopSettings = { name, addr, phone, gst, logo, waAuto, waPhoneId, waToken ->
                                    viewModel.updateShopSettings(
                                        shopName = name,
                                        address = addr,
                                        phone = phone,
                                        gstNumber = gst,
                                        logoBase64 = logo,
                                        whatsappAutoEnabled = waAuto,
                                        whatsappPhoneNumberId = waPhoneId,
                                        whatsappAccessToken = waToken,
                                        successMsg = strings.settingsSaved
                                    )
                                },
                                onAddStaff = viewModel::addStaffMember,
                                onRemoveStaff = viewModel::removeStaffMember,
                                onSignOut = signOutAction
                            )
                        }
                    }
                }
            }
        }
    }
}
