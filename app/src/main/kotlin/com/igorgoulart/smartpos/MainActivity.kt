package com.igorgoulart.smartpos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.igorgoulart.smartpos.ui.commerce.CommercePage
import com.igorgoulart.smartpos.ui.commerce.SaleDraft
import com.igorgoulart.smartpos.ui.home.HomeCatalogUiState
import com.igorgoulart.smartpos.ui.sales.SalesViewModel
import com.igorgoulart.smartpos.ui.sales.SalesRoot
import com.igorgoulart.smartpos.ui.sales.SalesPage
import com.igorgoulart.smartpos.ui.commerce.CommerceRoot
import com.igorgoulart.smartpos.ui.commerce.CommerceViewModel
import com.igorgoulart.smartpos.ui.home.HomeScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.igorgoulart.smartpos.ui.assistant.AssistantScreen
import com.igorgoulart.smartpos.ui.assistant.AssistantViewModel
import com.igorgoulart.smartpos.ui.AuthViewModel
import com.igorgoulart.smartpos.ui.SmartPosScreen
import com.igorgoulart.smartpos.ui.home.HomeViewModel
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val authViewModel: AuthViewModel by viewModels()
    private val homeViewModel: HomeViewModel by viewModels()
    private val salesViewModel: SalesViewModel by viewModels()
    private val commerceViewModel: CommerceViewModel by viewModels()
    private val assistantViewModel: AssistantViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                homeViewModel.refresh()
                if (commerceViewModel.state.value.page == CommercePage.HOME && salesViewModel.state.value.page == SalesPage.CLOSED) {
                    commerceViewModel.refreshProducts()
                }
                authViewModel.maintainSession()
            }
        }
        setContent {
            val state by authViewModel.state.collectAsStateWithLifecycle()
            val session by authViewModel.session.collectAsStateWithLifecycle()
            val homeState by homeViewModel.state.collectAsStateWithLifecycle()
            val salesState by salesViewModel.state.collectAsStateWithLifecycle()
            val commerceState by commerceViewModel.state.collectAsStateWithLifecycle()
            val assistantState by assistantViewModel.state.collectAsStateWithLifecycle()
            val assistantOwner = homeState.profile?.takeIf { it.active && it.email.equals(session?.email, ignoreCase = true) }?.id
            val assistantAvailable = assistantOwner != null && homeState.selectedUnit?.active == true &&
                assistantState.ownerId == assistantOwner && assistantState.unit?.id == homeState.selectedUnitId
            LaunchedEffect(assistantOwner, homeState.selectedUnit) {
                assistantViewModel.bindContext(assistantOwner, homeState.selectedUnit)
            }
            LaunchedEffect(assistantState.open, assistantState.completedRequests, assistantAvailable) {
                if (!assistantState.open && assistantAvailable && assistantState.completedRequests > 0) {
                    commerceViewModel.refreshProducts()
                }
            }
            LaunchedEffect(homeState.profile?.id, homeState.selectedUnit) {
                commerceViewModel.bindContext(homeState.profile?.id, homeState.selectedUnit)
                salesViewModel.bindContext(homeState.profile?.id, homeState.selectedUnit)
            }
            val homeNavigation = key(session?.email) { rememberSaveableStateHolder() }
            LaunchedEffect(commerceState.ownerId, commerceState.unit?.id, commerceState.page, salesState.page) {
                if (commerceState.page == CommercePage.HOME && salesState.page == SalesPage.CLOSED) {
                    commerceViewModel.refreshProducts()
                }
            }
            LaunchedEffect(salesState.consumeDraft) {
                if (salesState.consumeDraft) { commerceViewModel.clearDraft(); salesViewModel.acknowledgeDraft() }
            }
            SmartPOSTheme {
                SmartPosScreen(
                    state, session?.email,
                    authViewModel::emailChanged, authViewModel::passwordChanged, authViewModel::login, authViewModel::logout,
                    homeState, homeViewModel::refresh, homeViewModel::selectUnit,
                    authenticatedContent = {
                        if (assistantState.open && assistantAvailable) {
                            AssistantScreen(
                                state = assistantState,
                                onBack = {
                                    assistantViewModel.close()
                                    if (assistantState.completedRequests == 0) commerceViewModel.refreshProducts()
                                },
                                onEdit = assistantViewModel::edit,
                                onSend = assistantViewModel::send,
                                onClear = assistantViewModel::clearConversation
                            )
                        } else if (salesState.page != SalesPage.CLOSED) {
                            SalesRoot(salesState, salesViewModel) {
                                commerceViewModel.clearDraft()
                                homeNavigation.removeState("home")
                            }
                        } else {
                            CommerceRoot(commerceState, commerceViewModel, onCheckout = { salesViewModel.review(commerceState.draft) }) {
                                val catalogBound = commerceState.ownerId == homeState.profile?.id &&
                                    commerceState.unit != null && commerceState.unit?.id == homeState.selectedUnitId
                                val catalog = if (catalogBound) {
                                    HomeCatalogUiState(
                                        products = commerceState.filteredProducts,
                                        query = commerceState.query,
                                        draft = SaleDraft(lines = commerceState.selectedLines),
                                        loading = commerceState.loading,
                                        error = commerceState.error,
                                        available = true,
                                        catalogLoadFailed = commerceState.catalogLoadFailed
                                    )
                                } else HomeCatalogUiState(loading = homeState.selectedUnit != null)
                                homeNavigation.SaveableStateProvider("home") {
                                    HomeScreen(
                                        homeState, state,
                                        onRefresh = {
                                            homeViewModel.refresh()
                                            if (catalogBound) commerceViewModel.refreshProducts()
                                        },
                                        onUnitSelected = homeViewModel::selectUnit,
                                        onLogout = authViewModel::logout,
                                        onProducts = if (catalogBound) commerceViewModel::openProducts else null,
                                        onSales = if (salesState.unit?.id == homeState.selectedUnitId && salesState.ownerId == homeState.profile?.id)
                                            salesViewModel::openHistory else null,
                                        catalog = catalog,
                                        onSearch = commerceViewModel::search,
                                        onQuantityChange = commerceViewModel::changeQuantity,
                                        onCheckout = { commerceViewModel.homeDraftForCheckout()?.let(salesViewModel::review) },
                                        onRefreshCatalog = commerceViewModel::refreshProducts,
                                        onAssistant = if (assistantAvailable) assistantViewModel::open else null
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}
