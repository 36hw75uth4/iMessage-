package com.example.imsg

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.*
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
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(fmtShort(c.date), color = gray, fontSize = 14.sp)
                        }
                        Text(c.snippet, color = gray, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(Modifier.padding(start = 86.dp), thickness = 0.5.dp, color = gray.copy(alpha = .3f))
            }
        }
        GlassBar(Modifier.align(Alignment.TopCenter)) {
            Text("Messages", fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 10.dp))
        }
    }
}

@Composable
fun ChatScreen(thread: Long, address: String, tick: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isSystemInDarkTheme()
    val fg = if (dark) Color.White else Color.Black
    val bg = MaterialTheme.colorScheme.background
    val name by produceState(address) { value = withContext(Dispatchers.IO) { Repo.nameFor(ctx, address) } }
    val msgs by produceState(emptyList<Msg>(), tick) {
        value = withContext(Dispatchers.IO) {
            Repo.markRead(ctx, thread)
            try { Repo.messages(ctx, thread) } catch (e: Exception) { emptyList() }
        }
    }
    val taps = remember { mutableStateMapOf<Long, String>().apply { putAll(Tap.all(ctx)) } }
    val listState = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.lastIndex) }
    var text by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(), state = listState,
                contentPadding = PaddingValues(
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 84.dp, bottom = 8.dp
                )
            ) {
                itemsIndexed(msgs, key = { _, m -> m.id }) { i, m ->
                    val prev = msgs.getOrNull(i - 1); val next = msgs.getOrNull(i + 1)
                    if (prev == null || m.date - prev.date > 3_600_000)
                        Text(fmtFull(m.date), Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Color(0xFF8E8E93), fontSize = 11.sp, textAlign = TextAlign.Center)
                    val tail = next == null || next.mine != m.mine || next.date - m.date > 3_600_000
                    val top = if (prev != null && prev.mine == m.mine) 2.dp else 8.dp
                    val st = remember { MutableTransitionState(false).apply { targetState = true } }
                    AnimatedVisibility(
                        st, Modifier.padding(top = top),
                        enter = fadeIn() + scaleIn(initialScale = .7f, transformOrigin = TransformOrigin(if (m.mine) 1f else 0f, 1f)) + slideInVertically { it / 3 }
                    ) {
                        Bubble(m, tail, taps[m.id], dark, bg) { e ->
                            if (e == null) taps.remove(m.id) else taps[m.id] = e
                            Tap.set(ctx, m.id, e)
                        }
                    }
                }
            }
            GlassBar(Modifier.align(Alignment.TopCenter)) {
                Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("‹", color = Blue, fontSize = 38.sp, modifier = Modifier.align(Alignment.CenterStart).clickable { onBack() }.padding(horizontal = 14.dp))
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(name, 44)
                        Text(name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp).padding(top = 2.dp))
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(bg.copy(alpha = .95f)).navigationBarsPadding().imePadding().padding(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val shape = RoundedCornerShape(20.dp)
            Box(Modifier.weight(1f).clip(shape).border(1.dp, Color(0xFF8E8E93).copy(alpha = .4f), shape).padding(horizontal = 14.dp, vertical = 9.dp)) {
                if (text.isEmpty()) Text("Text Message", color = Color(0xFF8E8E93), fontSize = 16.sp)
                BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(color = fg, fontSize = 16.sp), cursorBrush = SolidColor(Blue), maxLines = 5)
            }
            if (text.isNotBlank()) Box(
                Modifier.padding(start = 8.dp).size(36.dp).clip(CircleShape).background(Blue).clickable {
                    val body = text.trim(); text = ""
                    scope.launch(Dispatchers.IO) { Repo.send(ctx, address, body) }
                },
                contentAlignment = Alignment.Center
            ) { Text("↑", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Bubble(m: Msg, tail: Boolean, tap: String?, dark: Boolean, page: Color, onTap: (String?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val bg = if (m.mine) Blue else if (dark) GrayInDark else GrayIn
    val fg = if (m.mine || dark) Color.White else Color.Black
    val shape = RoundedCornerShape(
        topStart = 18.dp, topEnd = 18.dp,
        bottomStart = if (!m.mine && tail) 4.dp else 18.dp,
        bottomEnd = if (m.mine && tail) 4.dp else 18.dp
    )
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Box {
            Text(
                m.body, color = fg, fontSize = 16.sp,
                modifier = Modifier.widthIn(max = 280.dp).clip(shape).background(bg)
                    .combinedClickable(onClick = {}, onLongClick = { menu = true })
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            if (tap != null) Box(
                Modifier.align(if (m.mine) Alignment.TopStart else Alignment.TopEnd)
                    .offset(x = if (m.mine) (-12).dp else 12.dp, y = (-12).dp)
                    .clip(CircleShape).background(if (dark) GrayInDark else GrayIn).border(2.dp, page, CircleShape).padding(4.dp)
            ) { Text(tap, fontSize = 13.sp) }
            DropdownMenu(menu, { menu = false }) {
                Row(Modifier.padding(horizontal = 6.dp)) {
                    listOf("❤️", "👍", "👎", "😂", "‼️", "❓").forEach { e ->
                        Text(e, fontSize = 24.sp, modifier = Modifier.clickable { menu = false; onTap(if (tap == e) null else e) }.padding(6.dp))
                    }
                }
            }
        }
    }
}
