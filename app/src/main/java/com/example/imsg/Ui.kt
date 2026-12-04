package com.example.imsg

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

val Blue = Color(0xFF0A84FF)
val GrayIn = Color(0xFFE9E9EB)
val GrayInDark = Color(0xFF26262A)

@Composable
fun App(openAddr: String?, onDefault: () -> Unit) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(background = Color.Black, surface = Color.Black)
    else lightColorScheme(background = Color.White, surface = Color.White)
    MaterialTheme(colorScheme = scheme) {
        val tick by Bus.tick.collectAsState()
        var chat by remember { mutableStateOf<Pair<Long, String>?>(null) }
        LaunchedEffect(openAddr) {
            if (openAddr != null) {
                val id = withContext(Dispatchers.IO) {
                    try { Telephony.Threads.getOrCreateThreadId(ctx, openAddr) } catch (e: Exception) { 0L }
                }
                chat = id to openAddr
            }
        }
        val isDefault = remember(tick) { Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName }
        BackHandler(chat != null) { chat = null }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val c = chat
            if (c == null) ListScreen(tick, isDefault, onDefault) { t, a -> chat = t to a }
            else ChatScreen(c.first, c.second, tick) { chat = null }
        }
    }
}

@Composable
fun GlassBar(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val bg = MaterialTheme.colorScheme.background
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(bg.copy(alpha = .95f), bg.copy(alpha = .80f))))
            .statusBarsPadding(),
        content = content
    )
}

@Composable
fun Avatar(name: String, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFA5ABB8), Color(0xFF858B98)))),
        contentAlignment = Alignment.Center
    ) { Text(name.trim().firstOrNull()?.uppercase() ?: "#", color = Color.White, fontSize = (size / 2.3).sp, fontWeight = FontWeight.SemiBold) }
}

fun fmtShort(t: Long): String {
    val now = Calendar.getInstance(); val d = Calendar.getInstance().apply { timeInMillis = t }
    return if (now.get(Calendar.DAY_OF_YEAR) == d.get(Calendar.DAY_OF_YEAR) && now.get(Calendar.YEAR) == d.get(Calendar.YEAR))
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(t))
    else SimpleDateFormat("d/M/yy", Locale.getDefault()).format(Date(t))
}
fun fmtFull(t: Long): String = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(Date(t))

@Composable
fun ListScreen(tick: Int, isDefault: Boolean, onDefault: () -> Unit, onOpen: (Long, String) -> Unit) {
    val ctx = LocalContext.current
    val convos by produceState(emptyList<Convo>(), tick) {
        value = withContext(Dispatchers.IO) { try { Repo.convos(ctx) } catch (e: Exception) { emptyList() } }
    }
    val gray = Color(0xFF8E8E93)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        ) {
            if (!isDefault) item {
                Button(onClick = onDefault, modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text("Set as default SMS app") }
            }
            items(convos, key = { it.threadId }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(c.threadId, c.address) }.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(14.dp), contentAlignment = Alignment.Center) {
                        if (c.unread) Box(Modifier.size(10.dp).clip(CircleShape).background(Blue))
                    }
                                        Avatar(c.name, 48)
