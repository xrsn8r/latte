package app.latte.ui.search

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.latte.data.AppEntry
import app.latte.ui.Glyphs
import app.latte.ui.LocalLook
import app.latte.ui.LocalMetrics
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.components.AppIconImage
import app.latte.ui.components.Glyph
import app.latte.ui.components.IconLabel
import app.latte.ui.frosted
import app.latte.ui.rememberLingering

@Composable
fun SpotlightOverlay() {
    val vm = LocalVm.current
    val (open, progress) = rememberLingering(if (vm.spotlight) Unit else null)
    SideEffect { vm.overlayProgress["spotlight"] = progress }
    if (open != null) SpotlightContent(progress)
}

private fun rank(app: AppEntry, q: String): Int {
    val label = app.label.lowercase()
    return when {
        label == q -> 0
        label.startsWith(q) -> 1
        label.split(' ', '-', '.').any { it.startsWith(q) } -> 2
        label.contains(q) -> 3
        app.packageName.lowercase().contains(q) -> 4
        else -> 99
    }
}

@Composable
private fun SpotlightContent(p: Float) {
    val vm = LocalVm.current
    val m = LocalMetrics.current
    val dark = LocalLook.current.dark
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val visible = remember(apps, settings.hiddenApps) { apps.filter { it.key !in settings.hiddenApps } }
    val q = query.trim().lowercase()
    val results = remember(visible, q, usage) {
        if (q.isEmpty()) emptyList()
        else visible.map { it to rank(it, q) }.filter { it.second < 99 }
            .sortedWith(compareBy<Pair<AppEntry, Int>> { it.second }.thenByDescending { usage[it.first.key] ?: 0f }.thenBy { it.first.label })
            .map { it.first }.take(12)
    }
    val suggestions = remember(visible, usage) {
        vm.usageTracker.suggestions(visible, 8).ifEmpty { visible.take(8) }
    }
    val calc = remember(query) { Calculator.evaluate(query) }

    fun close() {
        keyboard?.hide()
        vm.spotlight = false
    }

    fun webSearch() {
        val text = query.trim()
        if (text.isEmpty()) return
        val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)
        if (intent.resolveActivity(view.context.packageManager) != null) vm.startActivity(intent)
        else vm.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(text))))
        close()
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p }
                .frosted(Materials.overlay(dark))
                .pointerInput(Unit) { detectTapGestures { close() } },
        )
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = m.statusTop + 10.dp)
                .imePadding()
                .graphicsLayer {
                    alpha = p
                    translationY = (1f - p) * -48.dp.toPx()
                },
        ) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(42.dp)
                        .frosted(Materials.pill(true), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Glyphs.Search, Color(0x99EBEBF5), 19.dp)
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search", color = Color(0x99EBEBF5), fontSize = 17.sp)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                val top = results.firstOrNull()
                                if (top != null) vm.launch(top, null, view) else webSearch()
                            }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .background(Color(0x66EBEBF5), RoundedCornerShape(9.dp))
                                .clickable { query = "" },
                            contentAlignment = Alignment.Center,
                        ) { Glyph(Glyphs.Close, Color(0xFF2C2C2E), 12.dp) }
                    }
                }
                Text(
                    "Cancel",
                    color = Color.White,
                    fontSize = 17.sp,
                    modifier = Modifier.padding(start = 12.dp).clickable { close() },
                )
            }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (q.isEmpty()) {
                    item {
                        SectionTitle("Siri Suggestions")
                        Card {
                            Column(Modifier.padding(vertical = 12.dp)) {
                                suggestions.chunked(4).forEach { row ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                        row.forEach { app ->
                                            Column(
                                                Modifier.weight(1f).clickable { vm.launch(app, null, view) },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                AppIconImage(app, 56.dp)
                                                Spacer(Modifier.height(5.dp))
                                                IconLabel(app.label, Modifier.padding(horizontal = 4.dp))
                                            }
                                        }
                                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val top = results.firstOrNull()
                    if (top != null) {
                        item {
                            SectionTitle("Top Hit")
                            Card {
                                AppRow(top, 52.dp) { vm.launch(top, null, view) }
                            }
                        }
                    }
                    if (calc != null) {
                        item {
                            SectionTitle("Calculator")
                            Card {
                                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Glyph(Glyphs.Calculator, Color(0xFFFF9F0A), 30.dp)
                                    Spacer(Modifier.width(14.dp))
                                    Column {
                                        Text(query.trim(), color = Color(0x99EBEBF5), fontSize = 15.sp)
                                        Text("= $calc", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    if (results.size > 1) {
                        item {
                            SectionTitle("Apps")
                            Card {
                                Column {
                                    results.drop(1).forEachIndexed { i, app ->
                                        if (i > 0) Divider()
                                        AppRow(app, 36.dp) { vm.launch(app, null, view) }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SectionTitle("Search")
                        Card {
                            Column {
                                ActionRow(Glyphs.Globe, "Search Web for “${query.trim()}”") { webSearch() }
                                Divider()
                                ActionRow(Glyphs.Bag, "Search Play Store") {
                                    vm.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query.trim()))))
                                    close()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().background(Color(0x26FFFFFF), RoundedCornerShape(16.dp))) { content() }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(0.5.dp).background(Color(0x33FFFFFF)))
}

@Composable
private fun AppRow(app: AppEntry, iconSize: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconImage(app, iconSize)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.category.title, color = Color(0x99EBEBF5), fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Glyph(icon, Color(0xFF0A84FF), 24.dp) }
        Spacer(Modifier.width(14.dp))
        Text(text, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
