package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import space.arwndoprtma.ibooth.dash.editor.TemplateEditorScreen
import space.arwndoprtma.ibooth.dash.platform.BackHandler

enum class Tab(val label: String, val icon: ImageVector, val fullLabel: String = label) {
    Overview("nav.items.overview", Icons.Outlined.Dashboard),
    Devices("nav.items.devices", Icons.Outlined.Devices),
    Transactions("nav.items.transactions", Icons.AutoMirrored.Outlined.ReceiptLong),
    Outputs("mobile.outputsTab", Icons.Outlined.PhotoLibrary, "nav.items.outputs"),
    More("nav.menu", Icons.Outlined.Menu),
}

sealed class Route(val title: String) {
    data class Device(val id: String) : Route("mobile.deviceDetail")
    data object Vouchers : Route("nav.items.vouchers")
    data object Logs : Route("nav.items.logs")
    data object Templates : Route("nav.items.templatesShort")
    data object Merchant : Route("nav.items.merchant")
    data object Payment : Route("nav.items.payment")
    data object Alerts : Route("nav.items.alerts")
    data object Team : Route("nav.items.team")
    data object Kiosk : Route("nav.items.kiosk")
    data object Branding : Route("nav.items.branding")
    data object Terms : Route("nav.items.terms")
    data object Legal : Route("common.legalDocs")
    data class Editor(val scope: String, val id: String?) : Route("nav.items.templates")
}

class Navigator {
    var tab by mutableStateOf(Tab.Overview)
        private set
    val stack = mutableStateListOf<Route>()
    /** True when the first route was opened straight from the sidebar. */
    var rooted by mutableStateOf(false)
        private set
    fun open(route: Route) { stack.add(route) }
    fun back() { stack.removeLastOrNull(); if (stack.isEmpty()) rooted = false }
    fun tab(tab: Tab) { stack.clear(); rooted = false; this.tab = tab }
    fun show(route: Route) { stack.clear(); stack.add(route); tab = Tab.Overview; rooted = true }
}

/** Entry point shared by every platform host. */
@Composable
fun App(vm: AppViewModel) {
    val dark = when (vm.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalStrings provides vm.strings) {
        IDashTheme(dark) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalLayout provides WindowLayout(maxWidth, maxHeight)) { AppRoot(vm) }
            }
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    val t = LocalStrings.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collectLatest { snackbar.showSnackbar(it) }
    }
    when (val state = vm.state) {
        is AppState.Ready -> key(state.tenant.id) { Dashboard(vm, state, snackbar) }
        else -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                when (state) {
                    AppState.SignedOut -> LoginScreen(vm)
                    AppState.NeedsLegal -> LegalScreen(vm)
                    is AppState.Failed -> Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        ErrorState(state.message, vm::boot)
                        TextButton(onClick = vm::signOut, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp)) {
                            Text(t("common.logout"))
                        }
                    }
                    else -> LoadingState()
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().widthIn(max = 560.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dashboard(vm: AppViewModel, state: AppState.Ready, snackbar: SnackbarHostState) {
    val t = LocalStrings.current
    val layout = LocalLayout.current
    val nav = vm.navigator ?: Navigator().also { vm.navigator = it }
    val tab = nav.tab
    val holder = rememberSaveableStateHolder()
    val route = nav.stack.lastOrNull()

    BackHandler(enabled = route != null || tab != Tab.Overview) {
        if (route != null) nav.back() else nav.tab(Tab.Overview)
    }

    if (route is Route.Editor) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                TemplateEditorScreen(vm, route, nav)
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).widthIn(max = 560.dp))
            }
        }
        return
    }

    val canGoBack = route != null && !(layout.expanded && nav.rooted && nav.stack.size == 1)
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (layout.medium) {
            if (layout.expanded) Sidebar(nav, state) else Rail(nav)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Scaffold(
            modifier = Modifier.weight(1f).then(
                if (layout.medium) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier,
            ),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar, Modifier.widthIn(max = 560.dp)) },
            topBar = {
                TopAppBar(
                    modifier = if (layout.medium && !canGoBack) Modifier.padding(start = 8.dp) else Modifier,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    navigationIcon = {
                        if (canGoBack) IconButton(onClick = nav::back) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, t("mobile.back"))
                        }
                    },
                    title = {
                        Column {
                            Text(
                                t(route?.title ?: if (layout.expanded) (if (tab == Tab.More) "mobile.preferences" else tab.fullLabel) else tab.label),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (route == null && !layout.expanded) Muted(state.tenant.merchantName, maxLines = 1)
                        }
                    },
                    actions = {
                        if (layout.medium) IconButton(onClick = vm::refresh, Modifier.padding(end = 8.dp)) {
                            Icon(Icons.Outlined.Refresh, t("mobile.refresh"))
                        }
                    },
                )
            },
            bottomBar = {
                if (route == null && !layout.medium) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { nav.tab(item) },
                            icon = { Icon(item.icon, null) },
                            label = { Text(t(item.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                Screen(vm, nav, route, holder)
            }
        }
    }
}

@Composable
private fun Screen(vm: AppViewModel, nav: Navigator, route: Route?, holder: SaveableStateHolder) {
    if (route == null) {
        val tab = nav.tab
        holder.SaveableStateProvider(tab.name) {
            when (tab) {
                Tab.Overview -> OverviewScreen(vm, nav)
                Tab.Devices -> DevicesScreen(vm, nav)
                Tab.Transactions -> TransactionsScreen(vm)
                Tab.Outputs -> OutputsScreen(vm)
                Tab.More -> MoreScreen(vm, nav)
            }
        }
    } else key(route) {
        when (route) {
            is Route.Device -> DeviceDetailScreen(vm, route.id, nav)
            Route.Vouchers -> VouchersScreen(vm)
            Route.Logs -> LogsScreen(vm)
            Route.Templates -> holder.SaveableStateProvider("templates") { TemplatesScreen(vm, nav) }
            Route.Kiosk -> KioskOptionsScreen(vm, nav)
            Route.Branding -> BrandingScreen(vm, nav)
            Route.Terms -> KioskTermsScreen(vm, nav)
            Route.Legal -> LegalIndexScreen()
            is Route.Editor -> Unit
            Route.Merchant -> MerchantScreen(vm)
            Route.Payment -> PaymentScreen(vm)
            Route.Alerts -> AlertsScreen(vm)
            Route.Team -> TeamScreen(vm)
        }
    }
}

private val RailInsets @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)

@Composable
private fun Rail(nav: Navigator) {
    val t = LocalStrings.current
    NavigationRail(
        Modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surface,
        windowInsets = RailInsets,
    ) {
        AppMark(Modifier.padding(vertical = 16.dp).size(36.dp))
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Tab.entries.forEach { item ->
                NavigationRailItem(
                    selected = if (nav.rooted && nav.stack.isNotEmpty()) item == Tab.More else nav.tab == item,
                    onClick = { nav.tab(item) },
                    icon = { Icon(item.icon, null) },
                    label = { Text(t(item.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.width(96.dp),
                )
            }
        }
    }
}

@Composable
private fun Sidebar(nav: Navigator, state: AppState.Ready) {
    val t = LocalStrings.current
    val root = nav.stack.firstOrNull()
    val activeRoute = root?.takeIf { r -> MenuGroups.any { (_, items) -> items.any { it.first == r } } }
    Column(
        Modifier.width(256.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(RailInsets).padding(horizontal = 12.dp, vertical = 16.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Logo()
            Text(state.tenant.merchantName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GroupLabel(t("nav.groups.operational"))
            Tab.entries.filter { it != Tab.More }.forEach { item ->
                SideItem(t(item.fullLabel), item.icon, activeRoute == null && nav.tab == item) { nav.tab(item) }
            }
            MenuGroups.forEach { (group, items) ->
                GroupLabel(t(group))
                items.forEach { (r, icon) ->
                    SideItem(t(if (r == Route.Templates) "nav.items.templates" else r.title), icon, activeRoute == r) { nav.show(r) }
                }
            }
        }
        Divider()
        Box(Modifier.padding(top = 8.dp)) {
            SideItem(t("mobile.preferences"), Icons.Outlined.Settings, activeRoute == null && nav.tab == Tab.More) { nav.tab(Tab.More) }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Muted(text.uppercase(), Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp), maxLines = 1)
}

@Composable
private fun SideItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fg = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick).handCursor()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = fg)
        Text(label, color = if (selected) fg else colors.onSurface, style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
