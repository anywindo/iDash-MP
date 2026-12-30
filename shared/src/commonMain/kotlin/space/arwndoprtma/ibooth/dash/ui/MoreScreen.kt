package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

val MenuGroups: List<Pair<String, List<Pair<Route, ImageVector>>>> = listOf(
    "nav.groups.kiosk" to listOf(
        Route.Kiosk to Icons.Outlined.TouchApp,
        Route.Terms to Icons.Outlined.Description,
        Route.Branding to Icons.Outlined.Palette,
        Route.Templates to Icons.Outlined.GridView,
    ),
    "nav.groups.commerce" to listOf(
        Route.Merchant to Icons.Outlined.Storefront,
        Route.Payment to Icons.Outlined.CreditCard,
        Route.Vouchers to Icons.Outlined.ConfirmationNumber,
    ),
    "nav.groups.system" to listOf(
        Route.Alerts to Icons.Outlined.Notifications,
        Route.Team to Icons.Outlined.Group,
        Route.Logs to Icons.Outlined.History,
    ),
)

@Composable
fun MoreScreen(vm: AppViewModel, nav: Navigator) {
    val t = LocalStrings.current
    val state = vm.ready
    // With the full sidebar every destination is already visible.
    val expanded = LocalLayout.current.expanded

    @Composable
    fun Group(title: String, items: List<Pair<Route, ImageVector>>) {
        if (vm.menuGrid) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                items.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (route, icon) ->
                            Panel(Modifier.weight(1f), onClick = { nav.open(route) }) {
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                                    Text(t(route.title), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
                                }
                            }
                        }
                        repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        } else Section(title) {
            items.forEachIndexed { i, (route, icon) ->
                if (i > 0) Divider()
                ItemRow(t(route.title), icon = icon, onClick = { nav.open(route) }, chevron = true)
            }
        }
    }

    ScreenList {
        if (state.memberships.size > 1) item {
            Section(t("nav.selectTenant")) {
                state.memberships.forEachIndexed { i, m ->
                    if (i > 0) Divider()
                    ItemRow(m.tenant!!.merchantName, t("team.role", "role" to m.role), onClick = { vm.switchTenant(m) }) {
                        if (m.tenant?.id == state.tenant.id) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        if (!expanded) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Muted(t("nav.menuView"), Modifier.weight(1f))
                IconButton(onClick = { vm.updateMenuGrid(false) }) {
                    Icon(Icons.AutoMirrored.Outlined.List, t("nav.listView"), tint = if (!vm.menuGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.updateMenuGrid(true) }) {
                    Icon(Icons.Outlined.GridView, t("nav.gridView"), tint = if (vm.menuGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!expanded) MenuGroups.forEach { (group, items) -> item { Group(t(group), items) } }
        item {
            Section(t("mobile.preferences")) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muted(t("mobile.language"))
                    Chips(listOf("id" to "Bahasa Indonesia", "en" to "English"), t.language, vm::setLanguage)
                    Muted(t("mobile.theme"))
                    Chips(
                        listOf("system" to t("mobile.system"), "light" to t("common.lightMode"), "dark" to t("common.darkMode")),
                        vm.theme,
                        vm::updateTheme,
                    )
                }
                Divider()
                SwitchRow(t("mobile.sound"), vm.sound, vm::updateSound)
                Divider()
                ItemRow(t("common.legalDocs"), icon = Icons.Outlined.Gavel, onClick = { nav.open(Route.Legal) }, chevron = true)
            }
        }
        item {
            Panel {
                ItemRow(
                    t("common.logout"),
                    vm.client.session.value?.email,
                    Icons.AutoMirrored.Outlined.Logout,
                    Tone.Err,
                    onClick = vm::signOut,
                )
            }
        }
    }
}
