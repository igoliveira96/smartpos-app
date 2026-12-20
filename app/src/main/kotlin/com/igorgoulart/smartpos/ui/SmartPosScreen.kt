package com.igorgoulart.smartpos.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.UserProfile
import com.igorgoulart.smartpos.data.products.ProductDto
import com.igorgoulart.smartpos.data.products.SaleProduct
import com.igorgoulart.smartpos.data.products.UnitProductDto
import com.igorgoulart.smartpos.ui.home.HomeCatalogUiState
import java.math.BigDecimal
import com.igorgoulart.smartpos.BuildConfig
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import com.igorgoulart.smartpos.ui.theme.WindowsBlue
import com.igorgoulart.smartpos.ui.home.HomeScreen
import com.igorgoulart.smartpos.ui.home.HomeUiState

@Composable
fun SmartPosScreen(
    state: AuthUiState,
    email: String?,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    homeState: HomeUiState = HomeUiState(loading = false),
    onHomeRefresh: () -> Unit = {},
    onUnitSelected: (String) -> Unit = {},
    authenticatedContent: (@Composable () -> Unit)? = null
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        if (state.initializing) {
            StartupScreen()
        } else {
            Box {
                FluentBackground()
                if (email != null) {
                    if (authenticatedContent != null) authenticatedContent()
                    else HomeScreen(homeState, state, onHomeRefresh, onUnitSelected, onLogout)
                } else {
                    LoginContent(state, onEmailChanged, onPasswordChanged, onLogin)
                }
            }
        }
    }
}

@Composable
private fun StartupScreen() {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        SmartPosLogo(size = 160.dp, shape = CircleShape)
        CircularProgressIndicator(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).size(24.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp
        )
    }
}

@Composable
private fun FluentBackground() {
    Canvas(Modifier.fillMaxWidth().height(240.dp)) {
        val width = size.width
        val height = size.height
        drawPath(Path().apply {
            moveTo(width * 0.22f, 0f)
            lineTo(width, 0f)
            lineTo(width, height * 0.76f)
            cubicTo(width * 0.68f, height * 0.80f, width * 0.46f, height * 0.32f, width * 0.22f, 0f)
            close()
        }, Color(0xFFE3EFFF))
        drawPath(Path().apply {
            moveTo(width * 0.48f, 0f)
            lineTo(width, 0f)
            lineTo(width, height * 0.28f)
            cubicTo(width * 0.83f, height * 0.32f, width * 0.69f, height * 0.60f, width * 0.48f, 0f)
            close()
        }, Color(0xFFCCE2FF).copy(alpha = 0.65f))
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun LoginPreview() {
    SmartPOSTheme { SmartPosScreen(AuthUiState(initializing = false), null, {}, {}, {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun HomePreview() {
    val unit = StoreUnit("preview-unit", "Loja Centro", "CTR-001", true)
    val home = HomeUiState(
        loading = false,
        profile = UserProfile("preview-user", "Alex Example", "alex@example.com", true),
        units = listOf(unit),
        selectedUnitId = unit.id
    )
    val products = listOf(
        "Café especial" to "19.90", "Chocolate" to "12.50",
        "Água mineral" to "3.50", "Suco de laranja" to "8.00",
        "Biscoito" to "5.90", "Pão de queijo" to "6.00",
        "Refrigerante" to "7.00", "Sanduíche" to "14.90"
    ).mapIndexed { index, (name, price) ->
        val product = ProductDto("preview-$index", name, "SKU-$index", true)
        SaleProduct(UnitProductDto("assignment-$index", unit.id, product, BigDecimal(price), true), BigDecimal.TEN)
    }
    val auth = AuthUiState(initializing = false)
    SmartPOSTheme {
        SmartPosScreen(auth, home.profile?.email, {}, {}, {}, {}, home, authenticatedContent = {
            HomeScreen(home, auth, {}, {}, {}, catalog = HomeCatalogUiState(products = products, available = true))
        })
    }
}
