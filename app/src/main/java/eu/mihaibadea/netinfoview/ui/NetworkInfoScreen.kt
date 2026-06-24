@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package eu.mihaibadea.netinfoview.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.tooling.preview.Preview
import eu.mihaibadea.netinfoview.R
import eu.mihaibadea.netinfoview.ui.theme.AppTheme
import eu.mihaibadea.netinfoview.ui.theme.extended
import eu.mihaibadea.netinfoview.ui.theme.spacing
import eu.mihaibadea.netinfoview.network.DNSDiagnostics
import eu.mihaibadea.netinfoview.network.NetworkInfoState
import eu.mihaibadea.netinfoview.network.NetworkMonitor
import eu.mihaibadea.netinfoview.network.PingRunner
import eu.mihaibadea.netinfoview.network.TracerouteRunner
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.content.ContextCompat
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.blur

private enum class MainTab { Info, Ping, Trace, DNS, About }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkInfoScreen(
    modifier: Modifier = Modifier,
    isDark: Boolean = false,
    onToggleTheme: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val monitor = remember(context) { NetworkMonitor(context.applicationContext as Context) }

    var state by remember { mutableStateOf(monitor.current()) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Show SpeedGauge fill animation only once per app start
    var gaugeAnimated by rememberSaveable { mutableStateOf(false) }

    // Location permission state and launcher
    var skipPermissionPrompt by rememberSaveable { mutableStateOf(false) }
    val locationGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val requestLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            state = monitor.current()
            scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_refreshed)) }
        } else {
            skipPermissionPrompt = true
        }
    }

    LaunchedEffect(Unit) {
        monitor.observe().collectLatest { state = it }
    }

    var pingHost by rememberSaveable { mutableStateOf("") }
    var traceHost by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.Info) }

    val infoListState = rememberLazyListState()
    val pingListState = rememberLazyListState()
    val traceListState = rememberLazyListState()
    val dnsListState = rememberLazyListState()

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier,
        topBar = {
            Box(modifier = Modifier.zIndex(1f)) {
                FrostedBarBackground(isDark = isDark)
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.title_network_info),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {},
                    actions = {
                        IconButton(onClick = {
                            state = monitor.current()
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_refreshed)) }
                        }) { Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_refresh)) }
                        IconButton(onClick = onToggleTheme) {
                            if (isDark) {
                                Icon(Icons.Filled.Brightness7, contentDescription = stringResource(R.string.action_toggle_light_theme))
                            } else {
                                Icon(Icons.Filled.Brightness4, contentDescription = stringResource(R.string.action_toggle_dark_theme))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    scrollBehavior = scrollBehavior
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (selectedTab == MainTab.Info) {
                FloatingActionButton(
                    onClick = {
                        val shareText = buildShareText(context, state)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        val chooser = Intent.createChooser(shareIntent, context.getString(R.string.share_chooser_title)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(chooser)
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                NavigationBarItem(
                    selected = selectedTab == MainTab.Info,
                    onClick = { selectedTab = MainTab.Info },
                    icon = { Icon(Icons.Filled.SignalWifi4Bar, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_info)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.Ping,
                    onClick = { selectedTab = MainTab.Ping },
                    icon = { Icon(Icons.Filled.NetworkCheck, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_ping)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.Trace,
                    onClick = { selectedTab = MainTab.Trace },
                    icon = { Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_trace)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.DNS,
                    onClick = { selectedTab = MainTab.DNS },
                    icon = { Icon(Icons.Filled.Dns, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_dns)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.About,
                    onClick = { selectedTab = MainTab.About },
                    icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_about)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val spacing = MaterialTheme.spacing
            val avgItemPx = with(density) { 180.dp.toPx() }
            val listState = when (selectedTab) {
                MainTab.Info -> infoListState
                MainTab.Ping -> pingListState
                MainTab.Trace -> traceListState
                MainTab.DNS -> dnsListState
                MainTab.About -> infoListState // Parallax baseline
            }
            val parallax by remember(listState, density) {
                derivedStateOf {
                    val totalScroll = listState.firstVisibleItemScrollOffset + listState.firstVisibleItemIndex * avgItemPx
                    -totalScroll * 0.05f
                }
            }
            AnimatedBackground(
                isDark = isDark,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { translationY = parallax }
            )

            when (selectedTab) {
                MainTab.Info -> {
                    LazyColumn(
                        state = infoListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.screenHorizontal,
                            end = spacing.screenHorizontal,
                            top = innerPadding.calculateTopPadding() + spacing.screenVertical,
                            bottom = innerPadding.calculateBottomPadding() + spacing.screenVertical
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.listItem)
                    ) {
                        item { HeroHeader(state, animateGauge = !gaugeAnimated, onGaugeAnimated = { gaugeAnimated = true }) }
                        item { ConnectionCard(state) }
                        // Show location permission prompt when on Wi‑Fi and details are missing
                        val onWifi = state.transports.contains("Wi‑Fi")
                        val wifiDetailsMissing = state.wifiSsid == null && state.wifiSecurity == null && state.wifiEncryption == null
                        if (onWifi && !locationGranted && !skipPermissionPrompt && wifiDetailsMissing) {
                            item {
                                PermissionCard(
                                    onGrant = { requestLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
                                    onDismiss = { skipPermissionPrompt = true }
                                )
                            }
                        }
                        item { SecurityCard(state) }
                        item { BandwidthCard(state) }
                        item { TransportsCard(state) }
                        item {
                            AddressesCard(
                                state,
                                onCopy = { ip ->
                                    clipboard.setText(AnnotatedString(ip))
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_copied_ip, ip)) }
                                },
                                onPing = { ip ->
                                    pingHost = ip
                                    selectedTab = MainTab.Ping
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_ping_host_set, ip)) }
                                },
                                onTrace = { ip ->
                                    traceHost = ip
                                    selectedTab = MainTab.Trace
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_trace_host_set, ip)) }
                                }
                            )
                        }
                    }
                }
                MainTab.Ping -> {
                    LazyColumn(
                        state = pingListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.screenHorizontal,
                            end = spacing.screenHorizontal,
                            top = innerPadding.calculateTopPadding() + spacing.screenVertical,
                            bottom = innerPadding.calculateBottomPadding() + spacing.screenVertical
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.listItem)
                    ) {
                        item {
                            PingToolCard(
                                host = pingHost,
                                onHostChange = { pingHost = it },
                                onCopy = { text ->
                                    clipboard.setText(AnnotatedString(text))
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_copied)) }
                                }
                            )
                        }
                    }
                }
                MainTab.Trace -> {
                    LazyColumn(
                        state = traceListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.screenHorizontal,
                            end = spacing.screenHorizontal,
                            top = innerPadding.calculateTopPadding() + spacing.screenVertical,
                            bottom = innerPadding.calculateBottomPadding() + spacing.screenVertical
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.listItem)
                    ) {
                        item {
                            TraceToolCard(
                                host = traceHost,
                                onHostChange = { traceHost = it },
                                onCopy = { text ->
                                    clipboard.setText(AnnotatedString(text))
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_copied)) }
                                }
                            )
                        }
                    }
                }
                MainTab.DNS -> {
                    LazyColumn(
                        state = dnsListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.screenHorizontal,
                            end = spacing.screenHorizontal,
                            top = innerPadding.calculateTopPadding() + spacing.screenVertical,
                            bottom = innerPadding.calculateBottomPadding() + spacing.screenVertical
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.listItem)
                    ) {
                        item {
                            DNSToolCard(onCopy = { text ->
                                clipboard.setText(AnnotatedString(text))
                                scope.launch { snackbar.showSnackbar(context.getString(R.string.snackbar_copied)) }
                            })
                        }
                    }
                }
                MainTab.About -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.screenHorizontal,
                            end = spacing.screenHorizontal,
                            top = innerPadding.calculateTopPadding() + spacing.screenVertical,
                            bottom = innerPadding.calculateBottomPadding() + spacing.screenVertical
                        ),
                        verticalArrangement = Arrangement.spacedBy(spacing.listItem)
                    ) {
                        item { AboutCard() }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrostedBarBackground(isDark: Boolean, modifier: Modifier = Modifier) {
    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val height = 64.dp + topPadding
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        AnimatedBackground(
            isDark = isDark,
            modifier = Modifier
                .matchParentSize()
                .blur(20.dp)
                .graphicsLayer { alpha = 0.95f }
        )
    }
}

/**
 * Single ambient backdrop for the whole app. Colors are derived from theme roles
 * (never raw hex) so light/dark adapt for free, and it stays surface-dominant so
 * body text remains legible. Slow drift is disabled under reduced motion.
 */
@Composable
private fun AnimatedBackground(isDark: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    // Surface-dominant gradient nudged toward primary/tertiary containers.
    val base = listOf(
        lerp(scheme.surface, scheme.primaryContainer, 0.40f),
        scheme.surface,
        lerp(scheme.surface, scheme.tertiaryContainer, 0.30f),
    )
    val blob1 = scheme.primary
    val blob2 = scheme.secondary
    val blob3 = scheme.tertiary
    val patternColor = scheme.onSurface

    val reduceMotion = respectsReducedMotion()
    val infinite = rememberInfiniteTransition(label = "bg2")
    val a1 by infinite.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(24000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "t1"
    )
    val a2 by infinite.animateFloat(
        initialValue = (PI / 2).toFloat(), targetValue = (2.5f * PI).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(32000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "t2"
    )
    val a3 by infinite.animateFloat(
        initialValue = (PI).toFloat(), targetValue = (3f * PI).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(28000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "t3"
    )
    // Freeze phases at their start value under reduced motion.
    val t1 = if (reduceMotion) 0f else a1
    val t2 = if (reduceMotion) (PI / 2).toFloat() else a2
    val t3 = if (reduceMotion) (PI).toFloat() else a3
    val shift = if (reduceMotion) 0f else infinite.animateFloat(
        initialValue = 0f, targetValue = 1200f,
        animationSpec = infiniteRepeatable(animation = tween(36000, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "shift"
    ).value

    Box(modifier = modifier.background(
        Brush.linearGradient(
            colors = base,
            start = androidx.compose.ui.geometry.Offset(0f, shift),
            end = androidx.compose.ui.geometry.Offset(shift, 0f)
        )
    ))

    // Subtle domain motif: a staggered grid of faint reticle marks. Static (reads no
    // animated state) so it draws once rather than every frame.
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val step = 48.dp.toPx()
        val arm = 2.5.dp.toPx()
        val strokeW = 1.dp.toPx()
        val markColor = patternColor.copy(alpha = 0.06f)
        var y = step / 2f
        var row = 0
        while (y < size.height) {
            val rowOffset = if (row % 2 == 0) 0f else step / 2f
            var x = step / 2f + rowOffset
            while (x < size.width) {
                drawLine(markColor, androidx.compose.ui.geometry.Offset(x - arm, y), androidx.compose.ui.geometry.Offset(x + arm, y), strokeWidth = strokeW)
                drawLine(markColor, androidx.compose.ui.geometry.Offset(x, y - arm), androidx.compose.ui.geometry.Offset(x, y + arm), strokeWidth = strokeW)
                x += step
            }
            y += step
            row++
        }
    }

    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx1 = w * (0.5f + 0.25f * cos(t1))
        val cy1 = h * (0.45f + 0.25f * sin(t1 * 0.8f))
        val r1 = size.minDimension * 0.55f

        val cx2 = w * (0.3f + 0.35f * cos(t2 * 0.9f))
        val cy2 = h * (0.6f + 0.25f * sin(t2))
        val r2 = size.minDimension * 0.45f

        val cx3 = w * (0.7f + 0.25f * cos(t3 * 1.1f))
        val cy3 = h * (0.35f + 0.3f * sin(t3))
        val r3 = size.minDimension * 0.4f

        // Faint radial washes — kept low-alpha so they read as ambient depth only.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob1.copy(alpha = BackdropBlobAlpha), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(cx1, cy1),
                radius = r1
            ),
            radius = r1,
            center = androidx.compose.ui.geometry.Offset(cx1, cy1)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob2.copy(alpha = BackdropBlobAlpha), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(cx2, cy2),
                radius = r2
            ),
            radius = r2,
            center = androidx.compose.ui.geometry.Offset(cx2, cy2)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob3.copy(alpha = BackdropBlobAlpha), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(cx3, cy3),
                radius = r3
            ),
            radius = r3,
            center = androidx.compose.ui.geometry.Offset(cx3, cy3)
        )
    }
}

/** Decorative magnitude token for the ambient backdrop washes. */
private const val BackdropBlobAlpha = 0.08f

/** True when the system animator scale is 0 (user disabled animations). */
@Composable
private fun respectsReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
}

@Composable
private fun HeroHeader(state: NetworkInfoState, animateGauge: Boolean, onGaugeAnimated: () -> Unit) {
    val primaryIcon = when {
        state.transports.contains("Wi‑Fi") -> Icons.Filled.SignalWifi4Bar
        state.transports.contains("Cellular") -> Icons.Filled.NetworkCell
        state.hasVpn -> Icons.Filled.VpnKey
        else -> Icons.Filled.SignalWifi4Bar
    }
    val title = when {
        state.isConnected -> stringResource(R.string.status_online)
        else -> stringResource(R.string.status_offline)
    }
    val sub = when {
        state.transports.isNotEmpty() -> state.transports.joinToString(" • ")
        else -> stringResource(R.string.transport_none)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 1.dp
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(32.dp))
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                }
                StatusDot(connected = state.isConnected, size = 12.dp)
            }
            SpeedGauge(downKbps = state.downstreamKbps, upKbps = state.upstreamKbps, animate = animateGauge, onAnimated = onGaugeAnimated)
        }
    }
}

@Composable
private fun ConnectionCard(state: NetworkInfoState) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(connected = state.isConnected)
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (state.isConnected) stringResource(R.string.connected_label_connected) else stringResource(R.string.connected_label_offline),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.weight(1f))
                if (state.isCaptivePortal) Badge(text = stringResource(R.string.badge_captive_portal))
                if (state.hasVpn) Badge(text = stringResource(R.string.badge_vpn))
                when (state.isMetered) {
                    true -> Badge(text = stringResource(R.string.badge_metered))
                    false -> Badge(text = stringResource(R.string.badge_unmetered))
                    null -> Badge(text = stringResource(R.string.badge_unknown))
                }
            }
        }
    }
}

@Composable
private fun SecurityCard(state: NetworkInfoState) {
    val context = LocalContext.current
    val hasAny = state.wifiSsid != null || state.wifiSecurity != null || state.wifiEncryption != null
    if (!hasAny) return
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.section_wifi_security), style = MaterialTheme.typography.titleMedium)
            val ssid = state.wifiSsid ?: context.getString(R.string.value_unknown)
            val sec = state.wifiSecurity ?: context.getString(R.string.value_unknown)
            val enc = state.wifiEncryption ?: context.getString(R.string.value_unknown)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LabeledValue(label = stringResource(R.string.label_ssid), value = ssid)
                Spacer(Modifier.size(12.dp))
                LabeledValue(label = stringResource(R.string.label_security), value = sec)
                Spacer(Modifier.size(12.dp))
                LabeledValue(label = stringResource(R.string.label_encryption), value = enc)
            }
        }
    }
}

@Composable
private fun TransportsCard(state: NetworkInfoState) {
    if (state.transports.isEmpty()) return
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.section_transports), style = MaterialTheme.typography.titleMedium)
            FlowChips(items = state.transports)
        }
    }
}

@Composable
private fun BandwidthCard(state: NetworkInfoState) {
    val context = LocalContext.current
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.section_bandwidth), style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LabeledValue(label = stringResource(R.string.label_down), value = formatKbps(context, state.downstreamKbps))
                LabeledValue(label = stringResource(R.string.label_up), value = formatKbps(context, state.upstreamKbps))
            }
        }
    }
}

@Composable
private fun AddressesCard(state: NetworkInfoState, onCopy: (String) -> Unit, onPing: (String) -> Unit, onTrace: (String) -> Unit) {
    if (state.ipAddresses.isEmpty()) return
    var showIPv4 by rememberSaveable { mutableStateOf(true) }
    var showIPv6 by rememberSaveable { mutableStateOf(true) }
    val filtered = state.ipAddresses.distinct().filter { ip ->
        val v6 = ":" in ip
        (v6 && showIPv6) || (!v6 && showIPv4)
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.section_ip_addresses), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showIPv4,
                    onClick = { showIPv4 = !showIPv4 },
                    label = { Text(stringResource(R.string.filter_ipv4)) }
                )
                FilterChip(
                    selected = showIPv6,
                    onClick = { showIPv6 = !showIPv6 },
                    label = { Text(stringResource(R.string.filter_ipv6)) }
                )
            }
            filtered.forEach { ip ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ip, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onCopy(ip) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.content_description_copy_ip, ip))
                    }
                    IconButton(onClick = { onPing(ip) }) {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = stringResource(R.string.content_description_ping_ip, ip))
                    }
                    IconButton(onClick = { onTrace(ip) }) {
                        Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = stringResource(R.string.content_description_trace_ip, ip))
                    }
                }
            }
            if (filtered.isEmpty()) {
                Text(stringResource(R.string.empty_addresses_for_filters), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun StatusDot(connected: Boolean, size: Dp = 12.dp) {
    val infinite = rememberInfiniteTransition(label = "dot")
    val scale by infinite.animateFloat(
        initialValue = if (connected) 0.9f else 1f,
        targetValue = if (connected) 1.15f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    val color = if (connected) MaterialTheme.extended.success else MaterialTheme.colorScheme.error
    Box(
        modifier = Modifier
            .size((size.value * scale).dp)
            .background(color = color, shape = MaterialTheme.shapes.small)
    )
}

@Composable
private fun Badge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 1.dp
    ) {
        Text(text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun FlowChips(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { Badge(it) }
            }
        }
    }
}

@Composable
private fun SpeedGauge(downKbps: Int?, upKbps: Int?, animate: Boolean, onAnimated: () -> Unit) {
    val context = LocalContext.current
    val down = (downKbps ?: 0).coerceAtLeast(0)
    val up = (upKbps ?: 0).coerceAtLeast(0)
    val denom = 100_000 // 100 Mbps
    val targetDownPct = (down.toFloat() / denom).coerceIn(0f, 1f)
    val targetUpPct = (up.toFloat() / denom).coerceIn(0f, 1f)

    val downAnim = remember { Animatable(0f) }
    val upAnim = remember { Animatable(0f) }

    LaunchedEffect(animate, targetDownPct, targetUpPct) {
        if (animate) {
            downAnim.snapTo(0f)
            upAnim.snapTo(0f)
            // Animate in parallel
            kotlinx.coroutines.coroutineScope {
                val d = launch { downAnim.animateTo(targetDownPct, animationSpec = tween(durationMillis = 900)) }
                val u = launch { upAnim.animateTo(targetUpPct, animationSpec = tween(durationMillis = 900, delayMillis = 120)) }
                d.join(); u.join()
            }
            onAnimated()
        } else {
            downAnim.snapTo(targetDownPct)
            upAnim.snapTo(targetUpPct)
        }
    }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val downColor = MaterialTheme.colorScheme.primary
    val upColor = MaterialTheme.colorScheme.tertiary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val labelBgColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)

    val downLabelText = context.getString(R.string.speed_down_label, formatKbps(context, downKbps))
    val upLabelText = context.getString(R.string.speed_up_label, formatKbps(context, upKbps))

    androidx.compose.foundation.Canvas(modifier = Modifier
        .fillMaxWidth()
        .padding(top = 8.dp)
        .height(220.dp)
    ) {
        val stroke = 18.dp.toPx()
        val radius = size.minDimension / 2f
        val startAngle = -210f
        val sweep = 240f
        val center = this.center

        // Track
        drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(center.x - radius, center.y - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Downstream arc
        drawArc(
            color = downColor,
            startAngle = startAngle,
            sweepAngle = sweep * downAnim.value,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(center.x - radius, center.y - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Upstream arc (inner)
        val innerOffset = stroke * 0.9f
        val innerRadius = radius - innerOffset
        drawArc(
            color = upColor,
            startAngle = startAngle,
            sweepAngle = sweep * upAnim.value,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(center.x - innerRadius, center.y - innerRadius),
            size = androidx.compose.ui.geometry.Size(innerRadius * 2, innerRadius * 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * 0.7f, cap = StrokeCap.Round)
        )

        // Labels with padded background
        val canvas = drawContext.canvas.nativeCanvas
        val textPaint = android.graphics.Paint().apply {
            color = onSurfaceColor.toArgb()
            textSize = 16.sp.toPx()
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val bgPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = labelBgColor.toArgb()
        }
        fun drawCenteredLabel(text: String, cx: Float, baselineY: Float) {
            val bounds = android.graphics.Rect()
            textPaint.getTextBounds(text, 0, text.length, bounds)
            val padH = 12.dp.toPx()
            val padV = 6.dp.toPx()
            val left = cx - bounds.width() / 2f - padH
            val right = cx + bounds.width() / 2f + padH
            val top = baselineY + bounds.top - padV
            val bottom = baselineY + bounds.bottom + padV
            val rect = android.graphics.RectF(left, top, right, bottom)
            canvas.drawRoundRect(rect, 10.dp.toPx(), 10.dp.toPx(), bgPaint)
            canvas.drawText(text, cx, baselineY, textPaint)
        }
        val firstLineY = center.y + 18.dp.toPx()
        val secondLineY = center.y + 44.dp.toPx()
        drawCenteredLabel(downLabelText, center.x, firstLineY)
        drawCenteredLabel(upLabelText, center.x, secondLineY)
    }
}

private fun formatKbps(context: Context, value: Int?): String = when {
    value == null -> context.getString(R.string.dash)
    value >= 1_000_000 -> String.format(Locale.getDefault(), "%.1f %s", value / 1_000_000f, context.getString(R.string.unit_gbps))
    value >= 1_000 -> String.format(Locale.getDefault(), "%.1f %s", value / 1_000f, context.getString(R.string.unit_mbps))
    else -> String.format(Locale.getDefault(), "%d %s", value, context.getString(R.string.unit_kbps))
}

private fun buildShareText(context: Context, s: NetworkInfoState): String = buildString {
    appendLine(context.getString(R.string.title_network_info))
    appendLine(context.getString(R.string.share_status, if (s.isConnected) context.getString(R.string.connected_label_connected) else context.getString(R.string.connected_label_offline)))
    val transports = if (s.transports.isEmpty()) context.getString(R.string.dash) else s.transports.joinToString()
    appendLine(context.getString(R.string.share_transports, transports))
    appendLine(context.getString(R.string.share_vpn, if (s.hasVpn) context.getString(R.string.yes) else context.getString(R.string.no)))
    val metered = when (s.isMetered) { true -> context.getString(R.string.yes); false -> context.getString(R.string.no); else -> context.getString(R.string.badge_unknown) }
    appendLine(context.getString(R.string.share_metered, metered))
    val downStr = formatKbps(context, s.downstreamKbps)
    val upStr = formatKbps(context, s.upstreamKbps)
    appendLine(context.getString(R.string.share_down_up, downStr, upStr))
    // Wi‑Fi security details
    if (s.wifiSsid != null || s.wifiSecurity != null || s.wifiEncryption != null) {
        appendLine(context.getString(R.string.section_wifi_security))
        appendLine(" • ${context.getString(R.string.label_ssid)}: ${s.wifiSsid ?: context.getString(R.string.value_unknown)}")
        appendLine(" • ${context.getString(R.string.label_security)}: ${s.wifiSecurity ?: context.getString(R.string.value_unknown)}")
        appendLine(" • ${context.getString(R.string.label_encryption)}: ${s.wifiEncryption ?: context.getString(R.string.value_unknown)}")
    }
    if (s.isCaptivePortal) {
        appendLine(" • ${context.getString(R.string.badge_captive_portal)}")
    }
    appendLine(context.getString(R.string.share_ips_header))
    s.ipAddresses.forEach { appendLine(" • $it") }
}

@Composable
private fun PermissionCard(onGrant: () -> Unit, onDismiss: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.permission_location_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.permission_location_message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_not_now)) }
                Spacer(Modifier.size(8.dp))
                Button(onClick = onGrant) { Text(stringResource(R.string.action_grant)) }
            }
        }
    }
}

@Composable
private fun PingToolCard(host: String, onHostChange: (String) -> Unit, onCopy: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by rememberSaveable { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var result by remember { mutableStateOf<PingRunner.Result?>(null) }

    LaunchedEffect(host) { result = null }

    val suggestions = listOf("1.1.1.1", "8.8.8.8", "google.com", "cloudflare.com")

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.section_ping_tool), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = host,
                onValueChange = { onHostChange(it) },
                label = { Text(stringResource(R.string.ping_host_hint)) },
                leadingIcon = { Icon(Icons.Filled.NetworkCheck, contentDescription = null) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ping_suggestions), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                if (!running) {
                    TextButton(onClick = { onHostChange("") }) { Text(stringResource(R.string.action_cancel)) }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { s ->
                    AssistChip(
                        onClick = { onHostChange(s) },
                        label = { Text(s) },
                        leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null) },
                        colors = AssistChipDefaults.assistChipColors()
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        result = null
                        running = true
                        job = scope.launch {
                            val target = host.ifBlank { "8.8.8.8" }
                            val res = PingRunner.ping(target)
                            result = res
                            running = false
                        }
                    },
                    enabled = !running && host.isNotBlank(),
                ) { Icon(Icons.Filled.PlayArrow, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_ping)) }
                OutlinedButton(
                    onClick = {
                        job?.cancel()
                        running = false
                    },
                    enabled = running
                ) { Icon(Icons.Filled.Stop, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_cancel)) }
                if (running) {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.ping_running), modifier = Modifier.padding(start = 8.dp))
                }
            }
            result?.let { res ->
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val stats = res.stats
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        stats.resolvedIp?.let { ip -> LabeledValue(label = stringResource(R.string.ping_label_resolved_ip), value = ip) }
                        if (stats.transmitted != null) LabeledValue(label = stringResource(R.string.ping_label_transmitted), value = stats.transmitted.toString())
                        if (stats.received != null) LabeledValue(label = stringResource(R.string.ping_label_received), value = stats.received.toString())
                        if (stats.lossPercent != null) LabeledValue(label = stringResource(R.string.ping_label_loss), value = String.format(Locale.getDefault(), "%.1f%%", stats.lossPercent))
                    }
                    if (stats.minMs != null && stats.avgMs != null && stats.maxMs != null) {
                        Text(stringResource(R.string.ping_label_latency), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.ping_latency_values, stats.minMs, stats.avgMs, stats.maxMs))
                    }
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Output", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { onCopy(res.output) }) { Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.content_description_copy_ping)) }
                            }
                            Text(res.output.ifBlank { "(no output)" }, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DNSToolCard(onCopy: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var host by rememberSaveable { mutableStateOf("example.com") }
    var running by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<DNSDiagnostics.DNSResult?>(null) }

    val currentServers = remember { DNSDiagnostics.currentDnsServers(context) }
    val suggestions = listOf("example.com", "google.com", "cloudflare.com", "wikipedia.org")

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.section_dns_diag), style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.dns_label_current), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (currentServers.isEmpty()) {
                    Text(stringResource(R.string.dash), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    currentServers.forEach { s -> Text(s, fontFamily = FontFamily.Monospace) }
                }
            }
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text(stringResource(R.string.dns_label_query_host)) },
                placeholder = { Text(stringResource(R.string.dns_hint_query_host)) },
                leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ping_suggestions), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestions.forEach { domain ->
                        AssistChip(
                            onClick = { host = domain },
                            enabled = !running,
                            label = { Text(domain) },
                            leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null) }
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        running = true; result = null
                        scope.launch {
                            val r = DNSDiagnostics.systemLookup(host.trim().ifBlank { "example.com" })
                            result = r; running = false
                        }
                    },
                    enabled = !running && host.isNotBlank(),
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_dns_test_system))
                }
                if (running) {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
            result?.let { r ->
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.dns_duration_ms, r.durationMs))
                    if (r.error != null) Text("${stringResource(R.string.dns_error)}: ${r.error}", color = MaterialTheme.colorScheme.error)
                    if (r.answers.isNotEmpty()) {
                        Text(stringResource(R.string.dns_answers), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        r.answers.forEach { a -> Text(a, fontFamily = FontFamily.Monospace) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onCopy(buildString {
                            appendLine("DNS ${if (r.server != null) "server: ${r.server}" else "system"}")
                            appendLine("Duration: ${r.durationMs} ms")
                            if (r.error != null) appendLine("Error: ${r.error}")
                            if (r.answers.isNotEmpty()) {
                                appendLine("Answers:")
                                r.answers.forEach { appendLine(" • $it") }
                            }
                        }) }) { Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.content_description_copy_dns)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceToolCard(host: String, onHostChange: (String) -> Unit, onCopy: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var running by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<TracerouteRunner.Result?>(null) }
    val suggestions = listOf("1.1.1.1", "8.8.8.8", "google.com", "cloudflare.com")

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.section_traceroute), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = host,
                onValueChange = { onHostChange(it) },
                label = { Text(stringResource(R.string.traceroute_host_hint)) },
                leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { s ->
                    AssistChip(onClick = { onHostChange(s) }, label = { Text(s) }, leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null) })
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        running = true
                        result = null
                        scope.launch {
                            val res = TracerouteRunner.trace(host.ifBlank { "8.8.8.8" })
                            result = res
                            running = false
                        }
                    },
                    enabled = !running && host.isNotBlank(),
                ) { Icon(Icons.Filled.PlayArrow, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_trace)) }
                if (running) {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.traceroute_running), modifier = Modifier.padding(start = 8.dp))
                }
            }
            result?.let { res ->
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (res.success) stringResource(R.string.traceroute_reached) else stringResource(R.string.traceroute_unreached), color = if (res.success) MaterialTheme.extended.success else MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.traceroute_hops), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    res.hops.forEach { hop ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${hop.hop}", modifier = Modifier.width(28.dp))
                            Text(hop.address ?: "*", fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                            Text(hop.rttMs?.let { "$it ms" } ?: stringResource(R.string.dash))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onCopy(buildString {
                            appendLine("Traceroute ${res.host}")
                            appendLine(if (res.success) "Reached" else "Unreached")
                            res.hops.forEach { h ->
                                appendLine("${h.hop}\t${h.address ?: "*"}\t${h.rttMs ?: "-"} ms")
                            }
                        }) }) { Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.content_description_copy_trace)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutCard() {
    val context = LocalContext.current
    val pm = context.packageManager
    val pkg = context.packageName
    val versionName = try {
        pm.getPackageInfo(pkg, 0).versionName ?: ""
    } catch (t: Throwable) { "" }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.about_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.about_version) + ": ")
                Text(versionName.ifBlank { "—" }, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    val uri = Uri.parse("market://details?id=$pkg")
                    val web = Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, web))
                    }
                }) {
                    Icon(Icons.Filled.StarRate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.about_rate))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Previews — stateless Info-tab content over the ambient backdrop, in light,
// dark, and offline/empty states (design-system requirement).
// ---------------------------------------------------------------------------

/** Stateless rendering of the Info tab's cards, drivable from a fixed state. */
@Composable
private fun InfoTabContent(state: NetworkInfoState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(MaterialTheme.spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.listItem)
    ) {
        HeroHeader(state, animateGauge = false, onGaugeAnimated = {})
        ConnectionCard(state)
        SecurityCard(state)
        BandwidthCard(state)
        TransportsCard(state)
        AddressesCard(state, onCopy = {}, onPing = {}, onTrace = {})
    }
}

private val SampleConnectedState = NetworkInfoState(
    isConnected = true,
    transports = listOf("Wi‑Fi"),
    isMetered = false,
    hasVpn = true,
    downstreamKbps = 75_000,
    upstreamKbps = 20_000,
    ipAddresses = listOf("192.168.1.42", "2001:db8::1a2b"),
    wifiSsid = "HomeNetwork",
    wifiSecurity = "WPA2",
    wifiEncryption = "CCMP",
    isCaptivePortal = false
)

private val SampleOfflineState = NetworkInfoState(
    isConnected = false,
    transports = emptyList(),
    isMetered = null,
    hasVpn = false,
    downstreamKbps = null,
    upstreamKbps = null,
    ipAddresses = emptyList(),
    wifiSsid = null,
    wifiSecurity = null,
    wifiEncryption = null,
    isCaptivePortal = false
)

@Composable
private fun InfoTabPreviewScaffold(isDark: Boolean, state: NetworkInfoState) {
    AppTheme(darkTheme = isDark) {
        Box {
            AnimatedBackground(isDark = isDark, modifier = Modifier.matchParentSize())
            InfoTabContent(state)
        }
    }
}

@Preview(name = "Info — Light, connected", showBackground = true)
@Composable
private fun InfoTabPreviewLight() = InfoTabPreviewScaffold(isDark = false, state = SampleConnectedState)

@Preview(name = "Info — Dark, connected", showBackground = true)
@Composable
private fun InfoTabPreviewDark() = InfoTabPreviewScaffold(isDark = true, state = SampleConnectedState)

@Preview(name = "Info — Offline / empty", showBackground = true)
@Composable
private fun InfoTabPreviewOffline() = InfoTabPreviewScaffold(isDark = false, state = SampleOfflineState)
