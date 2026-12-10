package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.CloudSyncStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalShiftPalette
import com.example.ui.theme.OlimpicoGold
import com.example.ui.theme.OlimpicoGoldBright
import com.example.ui.theme.OlimpicoNightDeep
import com.example.ui.theme.OutfitFontFamily

/**
 * Official institutional Stadio Olimpico di Roma 24H emblem loaded from the user-provided icon asset.
 */
@Composable
fun StadioOlimpicoLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val shape = RoundedCornerShape(percent = 22)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(
                width = 0.75.dp,
                color = OlimpicoGold.copy(alpha = 0.65f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_olimpico_official_icon),
            contentDescription = "Logo Sala Turni Stadio Olimpico",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun OlimpicoBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val stadiumBitmap = rememberAsyncImageBitmap(R.drawable.img_stadio_olimpico_bg_1796853435782)
    val baseBg = if (isDark) OlimpicoNightDeep else Color(0xFFF4F7FB)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg),
    ) {
        if (stadiumBitmap != null) {
            val imgModifier = Modifier
                .fillMaxSize()
                .alpha(if (isDark) 0.50f else 0.14f)
                .let { base ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        base.blur(3.dp)
                    } else {
                        base
                    }
                }
            Image(
                bitmap = stadiumBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imgModifier,
            )
        }

        // Atmospheric twilight veil keeping stadium silhouette subtly visible while ensuring high text contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isDark) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xB8091124),
                                Color(0xCC0B132B),
                                Color(0xDB091124),
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xE0F4F7FB),
                                Color(0xEEF4F7FB),
                            )
                        )
                    }
                ),
        )

        content()
    }
}

@Composable
fun OlimpicoGoldPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val gradient = if (enabled) {
        Brush.horizontalGradient(listOf(OlimpicoGold, OlimpicoGoldBright))
    } else {
        Brush.horizontalGradient(
            listOf(OlimpicoGold.copy(alpha = 0.35f), OlimpicoGoldBright.copy(alpha = 0.35f))
        )
    }

    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(brush = gradient, shape = shape)
            .border(
                width = 1.dp,
                color = if (enabled) Color(0xFFFDE047) else Color(0x44D4AF37),
                shape = shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides if (enabled) {
                    OlimpicoNightDeep
                } else {
                    OlimpicoNightDeep.copy(alpha = 0.55f)
                },
            ) {
                ProvideTextStyle(
                    MaterialTheme.typography.labelLarge.copy(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun OlimpicoNavySecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalShiftPalette.current
    val shape = RoundedCornerShape(12.dp)

    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = shape,
        color = if (enabled) palette.secondaryBtnBg else palette.secondaryBtnBg.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) palette.secondaryBtnBorder else palette.secondaryBtnBorder.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides if (enabled) {
                    palette.secondaryBtnContent
                } else {
                    palette.secondaryBtnContent.copy(alpha = 0.55f)
                },
            ) {
                ProvideTextStyle(
                    MaterialTheme.typography.labelLarge.copy(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.7.sp,
                    )
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun OlimpicoHeaderBar(
    useNavRail: Boolean,
    syncStatus: CloudSyncStatus,
    pendingSwaps: Int,
    badgeAlpha: Float,
    onOpenSwaps: () -> Unit,
    onOpenPdfExport: () -> Unit,
    onExportCsv: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalShiftPalette.current
    val headerBg = if (palette.isDark) Color(0xEB0B132B) else Color(0xF50B132B)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBg)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Institutional Emblem + SALA TURNI / STADIO OLIMPICO — ROMA
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StadioOlimpicoLogo(size = if (useNavRail) 46.dp else 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SALA TURNI",
                        style = (if (useNavRail) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.titleMedium
                        }).copy(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "STADIO OLIMPICO — ROMA",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        ),
                        color = OlimpicoGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right: H24 CONTROLLO badge + Firebase sync + Theme/Settings (and action pills on tablet)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (useNavRail) {
                    OlimpicoGoldPrimaryButton(
                        onClick = onOpenSwaps,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("open_swaps_button"),
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Cambi Turno", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Cambi Turno",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (pendingSwaps > 0) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFDC2626),
                                modifier = Modifier
                                    .graphicsLayer { alpha = badgeAlpha }
                                    .testTag("pending_swaps_badge"),
                            ) {
                                Text(
                                    text = pendingSwaps.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    OlimpicoNavySecondaryButton(
                        onClick = onOpenPdfExport,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("topbar_pdf_share_button"),
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Esporta PDF", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Esporta PDF",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    OlimpicoNavySecondaryButton(
                        onClick = onExportCsv,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("topbar_export_csv_button"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "CSV",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                // H24 CONTROLLO institutional badge with gold border
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OlimpicoNightDeep,
                    border = BorderStroke(1.dp, OlimpicoGold),
                ) {
                    Text(
                        text = if (useNavRail) "H24 CONTROLLO" else "H24",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = OlimpicoGold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                }

                // Firebase Sync badge
                val (syncBg, syncFg, syncIcon, syncLabel) = when (syncStatus) {
                    CloudSyncStatus.Online -> TriplePlus(
                        Color(0x334ADE80),
                        Color(0xFF4ADE80),
                        Icons.Filled.CloudDone,
                        "Online",
                    )
                    CloudSyncStatus.Connecting -> TriplePlus(
                        Color(0x3394A3B8),
                        Color(0xFFCBD5E1),
                        Icons.Filled.CloudSync,
                        "Sync",
                    )
                    is CloudSyncStatus.Error -> TriplePlus(
                        Color(0x44EF4444),
                        Color(0xFFFCA5A5),
                        Icons.Filled.CloudOff,
                        "Offline",
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = syncBg,
                    border = BorderStroke(1.dp, syncFg.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = syncIcon,
                            contentDescription = syncLabel,
                            tint = syncFg,
                            modifier = Modifier.size(14.dp),
                        )
                        if (useNavRail) {
                            Text(
                                text = syncLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = syncFg,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Theme Light/Dark switch (light mode for printing)
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_theme_button"),
                ) {
                    val isDarkTheme = palette.isDark
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = if (isDarkTheme) "Tema chiaro per stampa" else "Tema scuro Olimpico",
                        tint = OlimpicoGold,
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Gestione Squadra e Cloud",
                        tint = Color.White,
                    )
                }
            }
        }

        // Compact phone sub-bar: prominent gold & midnight-blue action buttons + H24 CONTROLLO label
        if (!useNavRail) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OlimpicoGoldPrimaryButton(
                    onClick = onOpenSwaps,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("open_swaps_button"),
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Cambi Turno",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                    if (pendingSwaps > 0) {
                        Spacer(Modifier.width(5.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFDC2626),
                            modifier = Modifier
                                .graphicsLayer { alpha = badgeAlpha }
                                .testTag("pending_swaps_badge"),
                        ) {
                            Text(
                                text = pendingSwaps.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }

                OlimpicoNavySecondaryButton(
                    onClick = onOpenPdfExport,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("topbar_pdf_share_button"),
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Esporta PDF",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }

                OlimpicoNavySecondaryButton(
                    onClick = onExportCsv,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("topbar_export_csv_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "CSV",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OlimpicoNightDeep,
                    border = BorderStroke(1.dp, OlimpicoGold.copy(alpha = 0.7f)),
                ) {
                    Text(
                        text = "H24 CONTROLLO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = OlimpicoGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = 1.2.dp,
            color = OlimpicoGold.copy(alpha = 0.65f),
        )
    }
}

private data class TriplePlus<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
