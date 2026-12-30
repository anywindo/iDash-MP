package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.arwndoprtma.ibooth.dash.data.Images
import space.arwndoprtma.ibooth.dash.platform.Host

private val brandCache = HashMap<String, ImageBitmap>()

private fun brand(name: String, maxDim: Int = 1024) = brandCache.getOrPut(name) { Images.decode(Host.platform.readAsset(name), maxDim) }

@Composable
fun Logo(modifier: Modifier = Modifier, dark: Boolean = LocalDark.current) {
    Image(brand(if (dark) "brand/logo_dark.png" else "brand/logo_light.png"), contentDescription = "iBooth", modifier = modifier.height(28.dp))
}

@Composable
fun AppMark(modifier: Modifier = Modifier) {
    Image(brand("brand/app_mark.png"), contentDescription = "iBooth", modifier = modifier)
}

/** Auth pages: split with a brand panel on wide windows, a centered column otherwise. */
@Composable
fun AuthFrame(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalStrings.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxSize()) {
            if (LocalLayout.current.expanded) Box(Modifier.weight(1f).fillMaxHeight()) {
                Image(brand("media/mainsite_bg.jpg", 1600), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99120628), Color(0xF21A0840)))))
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(48.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Logo(dark = true)
                    Text(
                        listOf("Lead", "Dashboard", "Mid", "Brand").joinToString(" ") { t("login.brandHeadline$it") },
                        color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, lineHeight = 46.sp,
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
                Column(
                    modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content,
                )
            }
        }
    }
}
