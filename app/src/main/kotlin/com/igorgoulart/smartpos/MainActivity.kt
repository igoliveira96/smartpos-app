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
                authViewModel.maintainSession()
            }
        }
        setContent {
            val state by authViewModel.state.collectAsStateWithLifecycle()
            val session by authViewModel.session.collectAsStateWithLifecycle()
            val homeState by homeViewModel.state.collectAsStateWithLifecycle()
            val salesState by salesViewModel.state.collectAsStateWithLifecycle()
            val commerceState by commerceViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(homeState.profile?.id, homeState.selectedUnit) {
                commerceViewModel.bindContext(homeState.profile?.id, homeState.selectedUnit)
                salesViewModel.bindContext(homeState.profile?.id, homeState.selectedUnit)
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
                        if (salesState.page != SalesPage.CLOSED) {
                            SalesRoot(salesState, salesViewModel) { commerceViewModel.clearDraft(); commerceViewModel.openDraft() }
                        } else {
                            CommerceRoot(commerceState, commerceViewModel, onCheckout = { salesViewModel.review(commerceState.draft) }) {
                                HomeScreen(homeState, state, homeViewModel::refresh, homeViewModel::selectUnit, authViewModel::logout,
                                    commerceViewModel::openDraft, commerceViewModel::openProducts, salesViewModel::openHistory)
                            }
                        }
                    }
                )
            }
        }
    }
}
