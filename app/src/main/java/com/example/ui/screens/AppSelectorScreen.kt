package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.BaseDeConhecimento
import com.example.data.SolidconApp
import com.example.ui.theme.ModuleComercialAccent
import com.example.ui.theme.ModuleComercialBorder
import com.example.ui.theme.ModuleComercialSoftBg
import com.example.ui.theme.ModuleFinanceiroAccent
import com.example.ui.theme.ModuleFinanceiroBorder
import com.example.ui.theme.ModuleFinanceiroSoftBg
import com.example.ui.theme.ModuleLojaAccent
import com.example.ui.theme.ModuleLojaBorder
import com.example.ui.theme.ModuleLojaSoftBg
import com.example.ui.theme.ModulePdvAccent
import com.example.ui.theme.ModulePdvBorder
import com.example.ui.theme.ModulePdvSoftBg
import com.example.ui.theme.ModuleWmsAccent
import com.example.ui.theme.ModuleWmsBorder
import com.example.ui.theme.ModuleWmsSoftBg
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.PureWhite

private data class ModuleColorPalette(
    val softBg: Color,
    val border: Color,
    val accent: Color
)

@Composable
fun AppSelectorScreen(
    onSelectApp: (SolidconApp) -> Unit,
    onSignOut: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colorScheme.surfaceContainerLow,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                // Clean Red & White Top Header
                Surface(
                    color = colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.avatar_ti_redeeconomia),
                                    contentDescription = stringResource(R.string.cd_robot_avatar),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, colorScheme.primary, CircleShape)
                                )
                                Column {
                                    Text(
                                        text = BaseDeConhecimento.NOME_DO_ASSISTENTE,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(OnlineGreen)
                                        )
                                        Text(
                                            text = BaseDeConhecimento.SUBTITULO_STATUS,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (onSignOut != null) {
                                IconButton(
                                    onClick = onSignOut,
                                    modifier = Modifier.testTag("selector_sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = stringResource(R.string.cd_sign_out),
                                        tint = colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = colorScheme.outlineVariant, thickness = 1.dp)
                    }
                }

                // Minimalist 5-Module Colored Selector List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "selector_header") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.selector_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.selector_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    itemsIndexed(
                        items = SolidconApp.entries,
                        key = { _, app -> app.name }
                    ) { index, app ->
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(tween(durationMillis = 280, delayMillis = index * 55)) +
                                slideInVertically(
                                    animationSpec = tween(durationMillis = 320, delayMillis = index * 55),
                                    initialOffsetY = { it / 4 }
                                )
                        ) {
                            SolidconAppCard(
                                app = app,
                                icon = iconForApp(app),
                                palette = paletteForApp(app),
                                onClick = { onSelectApp(app) }
                            )
                        }
                    }

                    item(key = "selector_bottom_spacer") {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                Text(
                    text = stringResource(R.string.app_version_format, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 4.dp, bottom = 10.dp)
                        .testTag("app_version_text")
                )
            }
        }
    }
}

@Composable
private fun SolidconAppCard(
    app: SolidconApp,
    icon: ImageVector,
    palette: ModuleColorPalette,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 78.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(palette.softBg, PureWhite)
                )
            )
            .border(1.2.dp, palette.border, shape)
            .clickable(onClick = onClick)
            .testTag("select_app_${app.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = palette.accent,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = app.nomeAmigavel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Text(
                    text = app.descricaoCurta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                if (app.baseReforcada) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PureWhite.copy(alpha = 0.92f),
                        modifier = Modifier
                            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .testTag("reinforced_badge_${app.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.badge_reinforced_kb),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private fun paletteForApp(app: SolidconApp): ModuleColorPalette = when (app) {
    SolidconApp.COMERCIAL -> ModuleColorPalette(
        softBg = ModuleComercialSoftBg,
        border = ModuleComercialBorder,
        accent = ModuleComercialAccent
    )
    SolidconApp.WMS -> ModuleColorPalette(
        softBg = ModuleWmsSoftBg,
        border = ModuleWmsBorder,
        accent = ModuleWmsAccent
    )
    SolidconApp.FINANCEIRO -> ModuleColorPalette(
        softBg = ModuleFinanceiroSoftBg,
        border = ModuleFinanceiroBorder,
        accent = ModuleFinanceiroAccent
    )
    SolidconApp.LOJA2 -> ModuleColorPalette(
        softBg = ModuleLojaSoftBg,
        border = ModuleLojaBorder,
        accent = ModuleLojaAccent
    )
    SolidconApp.PDVSERVIDOR -> ModuleColorPalette(
        softBg = ModulePdvSoftBg,
        border = ModulePdvBorder,
        accent = ModulePdvAccent
    )
}

private fun iconForApp(app: SolidconApp): ImageVector = when (app) {
    SolidconApp.COMERCIAL -> Icons.Filled.Storefront
    SolidconApp.WMS -> Icons.Filled.Warehouse
    SolidconApp.FINANCEIRO -> Icons.Filled.AccountBalanceWallet
    SolidconApp.LOJA2 -> Icons.Filled.LocalOffer
    SolidconApp.PDVSERVIDOR -> Icons.Filled.PointOfSale
}
