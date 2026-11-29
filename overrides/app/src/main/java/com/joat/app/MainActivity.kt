package com.joat.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val BG = Color(0xFFEDEDED); val CARD = Color(0xFFFAFAFA); val DARK = Color(0xFF3D3935)
val LINE = Color(0xFFDADADA); val SUB = Color(0xFF6E6A66)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = DARK)) { App() } }
    }
}

class Actor(private val f: (String, Pair<String, String>?, (Boolean) -> Unit) -> Unit) {
    operator fun invoke(cmd: String, verify: Pair<String, String>? = null, after: (Boolean) -> Unit = {}) = f(cmd, verify, after)
}

class UiState(val ctx: Context) {
    val prefs = ctx.getSharedPreferences("joat", 0)
    val log = mutableStateListOf<String>()
    val flags = mutableStateMapOf<String, Boolean>()
    val games = mutableStateListOf<Pair<String, String>>()
    var game by mutableStateOf(prefs.getString("game", "") ?: "")
    var ready by mutableStateOf(false)
    var density by mutableStateOf(0); var physDensity by mutableStateOf(0)
    var size by mutableStateOf(""); var physSize by mutableStateOf("")
    var gosOff by mutableStateOf(false); var hz by mutableStateOf("default")
    var anim by mutableStateOf(1f); var shutterOff by mutableStateOf(false); var dozeOff by mutableStateOf(false)
    var dnsPriv by mutableStateOf(false); var touchOn by mutableStateOf(false)
    var swap by mutableStateOf(""); var cc by mutableStateOf("")
    val disabled = mutableStateListOf<String>()

    init { prefs.all.forEach { (k, v) -> if (v is Boolean) flags[k] = v } }
    fun setFlag(k: String, v: Boolean) { flags[k] = v; prefs.edit().putBoolean(k, v).apply() }
    fun clearFlags() { flags.keys.toList().filter { it.startsWith("on:") || it.startsWith("frz:") }.forEach { setFlag(it, false) } }
    fun selectGame(p: String) { game = p; prefs.edit().putString("game", p).apply() }
    fun selected() = JoatCommands.targets.map { it.first }.filter { flags["sel:$it"] == true }

    suspend fun loadGames() {
        val l = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0).filter { it.category == ApplicationInfo.CATEGORY_GAME }
                .map { pm.getApplicationLabel(it).toString() to it.packageName }.sortedBy { it.first }
        }
        games.clear(); games.addAll(l)
    }

    suspend fun run(cmd: String): ShResult {
        val r = withContext(Dispatchers.IO) { ShizukuManager.run(cmd) }
        log.add(0, "$ $cmd\nexit=${r.exit}" + (if (r.out.isNotEmpty()) "\n${r.out}" else "") + (if (r.err.isNotEmpty()) "\n[stderr] ${r.err}" else ""))
        return r
    }
    suspend fun quiet(cmd: String) = withContext(Dispatchers.IO) { ShizukuManager.run(cmd) }

    suspend fun refresh() {
        ready = ShizukuManager.granted()
        if (!ready) return
        val d = quiet("wm density").out; val s = quiet("wm size").out
        physDensity = Regex("Physical density: (\\d+)").find(d)?.groupValues?.get(1)?.toInt() ?: 0
        density = Regex("Override density: (\\d+)").find(d)?.groupValues?.get(1)?.toInt() ?: physDensity
        physSize = Regex("Physical size: (\\S+)").find(s)?.groupValues?.get(1) ?: ""
        size = Regex("Override size: (\\S+)").find(s)?.groupValues?.get(1) ?: physSize
        val pk = quiet("pm list packages -d").out
        disabled.clear(); disabled.addAll(pk.lines().map { it.removePrefix("package:") })
        gosOff = pk.contains(JoatCommands.GOS)
        val mn = quiet("settings get system min_refresh_rate").out
        val md = quiet("settings get system refresh_rate_mode").out
        hz = if (mn.startsWith("120") && md == "2") "120" else if (mn.startsWith("60")) "60" else "default"
        anim = quiet("settings get global window_animation_scale").out.toFloatOrNull() ?: 1f
        shutterOff = quiet("settings get system csc_pref_camera_forced_shuttersound_key").out == "0"
        dozeOff = quiet("dumpsys deviceidle enabled deep").out.trim() == "0"
        dnsPriv = quiet("settings get global private_dns_mode").out.trim() == "hostname"
        touchOn = quiet("settings get system pointer_speed").out.trim().startsWith("7")
        swap = quiet("cat /proc/sys/vm/swappiness").out.trim()
        cc = quiet("cat /proc/sys/net/ipv4/tcp_congestion_control").out.trim()
    }

    fun on(id: String) = when (id) {
        "dpi" -> density != physDensity && physDensity > 0
        "gos" -> gosOff; "hz" -> hz != "default"; "res" -> size != physSize && physSize.isNotEmpty()
        "anim" -> anim != 1f; "cam" -> shutterOff; "doze" -> dozeOff
        "apps" -> JoatCommands.bloat.any { it.first in disabled }
        "game" -> game.isNotEmpty(); "boost" -> flags["on:boost"] == true
        "freeze" -> flags.any { it.key.startsWith("frz:") && it.value }
        "thermal" -> flags["on:thermal"] == true; "dns" -> dnsPriv; "wifi" -> flags["on:wifi"] == true
        "touch" -> touchOn; "swap" -> swap == "0"; "bbr" -> cc == "bbr"; "io" -> flags["on:io"] == true
        else -> false
    }
    fun sub(id: String) = when (id) {
        "dpi" -> "$density dpi"; "gos" -> if (gosOff) "GOS 꺼짐" else "GOS 켜짐"
        "hz" -> when (hz) { "120" -> "항상 120Hz"; "60" -> "60Hz 절전"; else -> "시스템 기본" }
        "res" -> if (on("res")) size else "원래 해상도"; "anim" -> "${anim}배"
        "cam" -> if (shutterOff) "촬영음 꺼짐" else "촬영음 켜짐"; "doze" -> if (dozeOff) "잠자기 모드 꺼짐" else "잠자기 모드 켜짐"
        "apps" -> "중지한 앱 ${JoatCommands.bloat.count { it.first in disabled }}개"
        "game" -> if (game.isEmpty()) "선택 안 됨" else game
        "boost" -> if (on("boost")) "적용 시도됨" else "꺼짐"
        "freeze" -> "동결 ${flags.count { it.key.startsWith("frz:") && it.value }}개"
        "mem" -> "누르면 실행"; "thermal" -> if (on("thermal")) "충전 중단 상태 표시 중" else "꺼짐"
        "dns" -> if (dnsPriv) "Private DNS 사용 중" else "꺼짐"; "wifi" -> if (on("wifi")) "적용 시도됨" else "꺼짐"
        "touch" -> if (touchOn) "적용됨" else "기본값"; "swap" -> "swappiness ${swap.ifEmpty { "확인 불가" }}"
        "bbr" -> cc.ifEmpty { "확인 불가" }; "io" -> if (on("io")) "적용 시도됨" else "꺼짐"
        else -> ""
    }
}

data class Feat(val id: String, val title: String, val icon: ImageVector)
val FEATS = listOf(
    Feat("dpi", "고급 화면 배율", Icons.Default.Settings), Feat("gos", "GOS 끄기", Icons.Default.PlayArrow),
    Feat("hz", "주사율 고정", Icons.Default.Refresh), Feat("apps", "기본 앱 정리", Icons.Default.Delete),
    Feat("res", "해상도 낮추기", Icons.Default.Phone), Feat("anim", "애니메이션 속도", Icons.Default.Star),
    Feat("cam", "카메라 촬영음 끄기", Icons.Default.Notifications), Feat("doze", "잠자기 모드 끄기", Icons.Default.Lock),
    Feat("game", "게임 선택", Icons.Default.List), Feat("boost", "게임 하드코어 부스트", Icons.Default.ThumbUp),
    Feat("freeze", "백그라운드 동결", Icons.Default.Clear), Feat("mem", "메모리 강제 정리", Icons.Default.Done),
    Feat("thermal", "발열 제어", Icons.Default.Warning), Feat("dns", "핑·DNS 최적화", Icons.Default.Share),
    Feat("wifi", "와이파이 부스트", Icons.Default.Call), Feat("touch", "터치·스크롤 딜레이 감소", Icons.Default.Create),
    Feat("swap", "커널 swappiness", Icons.Default.Build), Feat("bbr", "TCP 혼잡 제어(BBR)", Icons.Default.Send),
    Feat("io", "I/O 우선순위", Icons.Default.Info)
)
val GROUPS = listOf("화면 크기" to listOf("dpi", "res"), "화면 표시" to listOf("hz", "anim"),
    "게임 최적화" to listOf("game", "boost", "freeze", "mem", "thermal"),
    "네트워크·커널" to listOf("dns", "wifi", "touch", "swap", "bbr", "io"),
    "배터리·성능" to listOf("gos", "doze"), "소리·연결" to listOf("cam"), "앱 정리" to listOf("apps"))
fun feat(id: String) = FEATS.first { it.id == id }

@Composable fun App() {
    val ctx = LocalContext.current; val st = remember { UiState(ctx) }; val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("home") }
    BackHandler(screen != "home") { screen = "home" }
    LaunchedEffect(Unit) { st.refresh(); st.loadGames() }
    val act = remember { Actor { cmd, verify, after ->
        scope.launch {
            val r = st.run(cmd); var ok = r.exit == 0
            if (verify != null) ok = st.quiet(verify.first).out.trim() == verify.second
            if (!ok) st.log.add(0, "⚠ 이 기기에서는 지원되지 않거나 적용되지 않았습니다.")
            after(ok); st.refresh()
        }
    } }
    Column(Modifier.fillMaxSize().background(BG).statusBarsPadding().navigationBarsPadding()) {
        TopBar(if (screen == "home") "홈" else feat(screen).title, if (screen == "home") Icons.Default.Home else feat(screen).icon,
            onRefresh = { scope.launch { st.refresh(); st.loadGames() } },
            onReset = { act(JoatCommands.resetAll()) { st.clearFlags() } })
        LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!st.ready) item { Column(Modifier.card().padding(18.dp)) {
                Text("Shizuku 권한이 필요합니다", fontWeight = FontWeight.Bold)
                Text("Shizuku 앱을 실행한 뒤 권한을 허용해 주세요.", color = SUB, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { ShizukuManager.request(); scope.launch { kotlinx.coroutines.delay(1500); st.refresh() } },
                    colors = ButtonDefaults.buttonColors(containerColor = DARK)) { Text("권한 요청") } } }
            if (screen == "home") homeItems(st) { screen = it } else detail(screen, st, act)
            item { Spacer(Modifier.height(8.dp)) }
        }
        LogBox(st)
    }
}

@Composable fun TopBar(title: String, icon: ImageVector, onRefresh: () -> Unit, onReset: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Menu, null, tint = DARK); Spacer(Modifier.width(14.dp))
        IconBox(icon, true); Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DARK, modifier = Modifier.weight(1f))
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "메뉴", tint = DARK) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("새로고침") }, onClick = { open = false; onRefresh() })
                DropdownMenuItem(text = { Text("전체 초기화") }, onClick = { open = false; onReset() })
            }
        }
    }
}
@Composable fun IconBox(icon: ImageVector, on: Boolean) = Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
    .background(if (on) DARK else Color(0xFFE2E2E2)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = if (on) Color.White else SUB) }
fun Modifier.card(): Modifier = this.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CARD).border(1.dp, LINE, RoundedCornerShape(26.dp))

fun LazyListScope.homeItems(st: UiState, go: (String) -> Unit) {
    item { Text("★ 자주 쓰는 기능", color = SUB, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp)) }
    items(listOf("dpi", "gos", "hz", "boost")) { id -> val f = feat(id)
        Row(Modifier.card().border(2.dp, if (st.on(id)) SUB else LINE, RoundedCornerShape(26.dp)).clickable { go(id) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBox(f.icon, st.on(id)); Spacer(Modifier.width(14.dp))
            Column { Text(f.title, fontSize = 19.sp, fontWeight = FontWeight.Bold); Text(st.sub(id), color = SUB) } } }
    items(GROUPS) { (name, ids) ->
        Column(Modifier.card().padding(18.dp)) {
            Text("$name (${ids.count { st.on(it) }}/${ids.size})", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            ids.forEach { id -> val f = feat(id)
                Row(Modifier.fillMaxWidth().clickable { go(id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBox(f.icon, st.on(id)); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(f.title, fontSize = 16.sp); Text(st.sub(id), color = SUB, fontSize = 13.sp, maxLines = 1) }
                    Box(Modifier.size(14.dp).clip(CircleShape).background(if (st.on(id)) DARK else Color(0xFFD0D0D0))) } } } }
}

@Composable fun InfoCard(title: String, desc: String) = Column(Modifier.card().padding(18.dp)) {
    Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(4.dp)); Text(desc, color = SUB, fontSize = 14.sp) }
@Composable fun ToggleCard(title: String, desc: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.card().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(desc, color = SUB, fontSize = 13.sp) }
        Switch(checked = on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = DARK)) }
@Composable fun RadioCard(title: String, now: String, opts: List<Triple<String, String, String>>, sel: String, pick: (String) -> Unit) =
    Column(Modifier.card().padding(18.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp); Text(now, color = SUB, fontSize = 13.sp)
        opts.forEach { (k, t, d) -> Row(Modifier.fillMaxWidth().clickable { pick(k) }.padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = sel == k, onClick = { pick(k) }, colors = RadioButtonDefaults.colors(selectedColor = DARK))
            Column { Text(t, fontSize = 17.sp, fontWeight = FontWeight.Medium); Text(d, color = SUB, fontSize = 13.sp) } } } }
@Composable fun BtnRow(vararg b: Pair<String, () -> Unit>) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    b.forEach { (t, f) -> Button(onClick = f, colors = ButtonDefaults.buttonColors(containerColor = DARK), modifier = Modifier.weight(1f)) { Text(t, fontSize = 13.sp) } } }

fun LazyListScope.detail(id: String, st: UiState, act: Actor) {
    when (id) {
        "dpi" -> { item { var v by remember(st.density) { mutableStateOf(st.density.toFloat()) }
            Column(Modifier.card().padding(18.dp)) {
                Text("현재 화면", color = SUB); Text("${v.toInt()} dpi", fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text("값이 작을수록 글자와 아이콘이 작게 표시됩니다.", color = SUB, fontSize = 13.sp)
                Slider(value = v, onValueChange = { v = it }, valueRange = 240f..600f, onValueChangeFinished = { act(JoatCommands.setDensity(v.toInt())) },
                    colors = SliderDefaults.colors(thumbColor = DARK, activeTrackColor = DARK)) } }
            item { BtnRow("원래 DPI로 되돌리기" to { act("wm density reset") }) } }
        "gos" -> { item { InfoCard("게임 성능 제한 해제", "게임 중 성능을 조절하는 게임 최적화 서비스(GOS)를 끕니다. 발열이 늘어날 수 있습니다.") }
            item { ToggleCard("게임 최적화 서비스 끄기", if (st.gosOff) "GOS가 꺼져 있습니다." else "GOS가 켜져 있습니다.", st.gosOff) { act(JoatCommands.gos(it)) } } }
        "hz" -> { item { InfoCard("화면을 더 부드럽게", "화면이 1초에 새로 그려지는 횟수를 정합니다. 높을수록 스크롤이 매끄럽습니다.") }
            item { RadioCard("주사율 선택", "지금 설정: ${st.sub("hz")}", listOf(
                Triple("default", "시스템 기본", "기기 설정을 따릅니다."), Triple("120", "항상 120Hz", "멈춰 있어도 최고 주사율을 유지합니다."),
                Triple("60", "60Hz 절전", "60Hz로 고정해 배터리를 절약합니다.")), st.hz) { act(JoatCommands.refresh(it)) } } }
        "res" -> { item { InfoCard("화소 수를 줄여 가볍게", "글자·아이콘 크기는 그대로 두고 해상도만 낮춥니다.") }
            item { val cur = if (st.on("res")) st.size else "orig"
                RadioCard("해상도 선택", "현재 ${st.size}", listOf(
                    Triple("orig", "원래대로 ${st.physSize}", "바꾸기 전 해상도로 돌아갑니다."),
                    Triple("900x1950", "900 × 1950 · 화소 69%", "화소 수가 약 31% 줄어듭니다."),
                    Triple("720x1560", "HD+ 720 × 1560 · 화소 44%", "화소 수가 약 56% 줄어듭니다.")), cur) {
                    act(if (it == "orig") "wm size reset" else "wm size $it") } } }
        "anim" -> { item { InfoCard("빠른 애니메이션", "앱을 열고 닫을 때의 애니메이션 속도를 변경합니다. 0.5배가 가장 많이 쓰입니다.") }
            item { var v by remember(st.anim) { mutableStateOf(st.anim) }
                Column(Modifier.card().padding(18.dp)) {
                    Text("속도 선택", fontWeight = FontWeight.Bold, fontSize = 18.sp); Text("현재: ${"%.2f".format(v)}배", color = SUB)
                    Slider(value = v, onValueChange = { v = it }, valueRange = 0f..2f, steps = 7, onValueChangeFinished = { act(JoatCommands.anim(v)) },
                        colors = SliderDefaults.colors(thumbColor = DARK, activeTrackColor = DARK)) } } }
        "cam" -> { item { InfoCard("무음 모드에서 촬영음 없이 촬영", "국내 갤럭시의 강제 촬영음을 해제해 촬영음이 기기 소리 설정을 따르게 합니다.") }
            item { ToggleCard("카메라 촬영음 끄기", if (st.shutterOff) "강제 촬영음이 해제되어 있습니다." else "강제 촬영음이 켜져 있습니다.", st.shutterOff) { act(JoatCommands.shutter(it)) } }
            item { InfoCard("유의 사항", "동의 없이 타인을 촬영하면 처벌 대상이 됩니다. 예절을 지키는 용도로만 사용하세요.") } }
        "doze" -> { item { InfoCard("알림 지연 방지", "화면이 꺼졌을 때 앱 동작을 모아서 지연시키는 잠자기 모드를 끕니다. 배터리 소모가 늘어납니다.") }
            item { ToggleCard("잠자기 모드 끄기", if (st.dozeOff) "잠자기 모드가 꺼져 있습니다." else "잠자기 모드가 켜져 있습니다.", st.dozeOff) { act(JoatCommands.doze(it)) } } }
        "apps" -> { item { InfoCard("사용하지 않는 기본 앱 끄기", "삭제하지 않고 사용만 중지합니다. 언제든 다시 켤 수 있습니다.") }
            items(JoatCommands.bloat) { (pkg, name, desc) ->
                ToggleCard(name, desc + "\n" + if (pkg in st.disabled) "꺼짐" else "켜짐", pkg in st.disabled) { act(JoatCommands.pkg(pkg, it)) } } }

        "game" -> { item { InfoCard("게임 선택", "설치된 게임 앱을 스캔했습니다. 목록에 없으면 패키지명을 직접 입력하세요.") }
            item { OutlinedTextField(value = st.game, onValueChange = { st.selectGame(it.trim()) }, label = { Text("게임 패키지명") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            items(st.games) { (name, pkg) ->
                Row(Modifier.card().clickable { st.selectGame(pkg) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = st.game == pkg, onClick = { st.selectGame(pkg) }, colors = RadioButtonDefaults.colors(selectedColor = DARK))
                    Column { Text(name, fontSize = 16.sp); Text(pkg, color = SUB, fontSize = 12.sp) } } } }
        "boost" -> { item { InfoCard("게임 하드코어 부스트", "선택한 게임(${st.game.ifEmpty { "없음" }})의 프로세스에 renice · taskset · ionice를 적용합니다. 게임을 먼저 실행해야 하며, 권한이 거부된 항목은 로그에 개별로 표시됩니다.") }
            item { ToggleCard("부스트 시 선택한 앱도 함께 동결", "동결 화면에서 체크한 앱을 같이 동결합니다.", st.flags["boostFreeze"] == true) { st.setFlag("boostFreeze", it) } }
            item { BtnRow("부스트 적용" to {
                if (st.game.isEmpty()) st.log.add(0, "⚠ 게임을 먼저 선택하세요.") else {
                    val sel = st.selected()
                    val cmd = JoatCommands.boost(st.game) + if (st.flags["boostFreeze"] == true) sel.joinToString("") { "; " + JoatCommands.freeze(it) } else ""
                    act(cmd) { ok -> st.setFlag("on:boost", ok); if (ok && st.flags["boostFreeze"] == true) sel.forEach { st.setFlag("frz:$it", true) } } } },
                "해제" to { act(JoatCommands.targets.joinToString("; ") { JoatCommands.unfreeze(it.first) }) { st.setFlag("on:boost", false); st.clearFlags() } }) } }
        "freeze" -> { item { InfoCard("백그라운드 동결", "체크한 앱을 강제 종료하고 백그라운드 실행을 막습니다. 존재하지 않는 freeze 명령 대신 appops와 standby bucket을 조합했습니다.") }
            items(JoatCommands.targets) { (pkg, name) ->
                ToggleCard(name, if (st.flags["frz:$pkg"] == true) "동결됨" else "대상으로 선택", st.flags["sel:$pkg"] == true) { st.setFlag("sel:$pkg", it) } }
            item { BtnRow("선택 앱 동결" to { val s = st.selected(); if (s.isNotEmpty()) act(s.joinToString("; ") { JoatCommands.freeze(it) }) { ok -> if (ok) s.forEach { st.setFlag("frz:$it", true) } } },
                "선택 앱 해제" to { val s = st.selected(); if (s.isNotEmpty()) act(s.joinToString("; ") { JoatCommands.unfreeze(it) }) { s.forEach { st.setFlag("frz:$it", false) } } }) } }
        "mem" -> { item { InfoCard("메모리 강제 정리", "실행 중인 사용자 앱에 send-trim-memory를 보내고 캐시된 프로세스를 정리합니다. 선택한 게임은 제외합니다.") }
            item { BtnRow("지금 정리" to { act(JoatCommands.trim(st.game)) }) } }
        "thermal" -> { item { InfoCard("발열 제어 (충전 우회)", "충전을 실제로 끊는 것이 아니라 시스템에 보고되는 충전 상태만 바꿉니다. 지원 기기에서만 효과가 있고, 안 되면 로그에 표시됩니다.") }
            item { BtnRow("충전 중단 상태로" to { act(JoatCommands.thermal(true)) { ok -> st.setFlag("on:thermal", ok) } },
                "되돌리기" to { act(JoatCommands.thermal(false)) { st.setFlag("on:thermal", false) } }) } }
        "dns" -> { item { InfoCard("핑 · DNS 최적화", "DNS 캐시를 비우고 TCP Fast Open을 켭니다. ndc가 거부되면 아래 Private DNS(dns.google)로 대체할 수 있습니다.") }
            item { BtnRow("DNS 캐시 비우기 + TFO" to { act(JoatCommands.dnsFlush) }) }
            item { ToggleCard("Private DNS (dns.google)", if (st.dnsPriv) "사용 중" else "꺼짐", st.dnsPriv) {
                act(JoatCommands.privDns(it), "settings get global private_dns_mode" to if (it) "hostname" else "opportunistic") } } }
        "wifi" -> { item { InfoCard("와이파이 부스트", "절전 해제와 저지연 모드 명령을 차례로 시도합니다. 삼성이 막은 항목은 지원되지 않는다는 안내가 로그에 표시됩니다.") }
            item { ToggleCard("와이파이 부스트", if (st.on("wifi")) "적용 시도됨" else "꺼짐", st.on("wifi")) { v -> act(JoatCommands.wifi(v)) { ok -> st.setFlag("on:wifi", v && ok) } } } }
        "touch" -> { item { InfoCard("터치 · 스크롤 딜레이 감소", "pointer_speed 7, 길게 누르기 250ms를 적용합니다. touch_blocking_period와 scroll_friction은 실험적 항목이라 체감이 없을 수 있습니다.") }
            item { ToggleCard("딜레이 감소", if (st.touchOn) "적용됨" else "기본값", st.touchOn) {
                act(JoatCommands.touch(it), "settings get system pointer_speed" to if (it) "7" else "0") } } }
        "swap" -> { item { InfoCard("커널 메모리 제어 (swappiness)", "/proc/sys/vm/swappiness에 0을 씁니다. 보통 shell 권한으로는 거부되며, 그 경우 지원되지 않는다는 안내가 표시됩니다.") }
            item { ToggleCard("swappiness 0", "현재 값: ${st.swap.ifEmpty { "확인 불가" }}", st.swap == "0") {
                act(JoatCommands.swap(if (it) 0 else 60), "cat /proc/sys/vm/swappiness" to if (it) "0" else "60") } } }
        "bbr" -> { item { InfoCard("TCP 혼잡 제어 (BBR)", "net.ipv4.tcp_congestion_control을 bbr로 바꿉니다. 권한이 없거나 커널이 지원하지 않으면 안내가 표시됩니다.") }
            item { ToggleCard("BBR 사용", "현재: ${st.cc.ifEmpty { "확인 불가" }}", st.cc == "bbr") {
                act(JoatCommands.bbr(it), "cat /proc/sys/net/ipv4/tcp_congestion_control" to if (it) "bbr" else "cubic") } } }
        "io" -> { item { InfoCard("I/O 우선순위", "선택한 게임(${st.game.ifEmpty { "없음" }})에 ionice -c 1 -n 0을 적용합니다. 게임을 먼저 실행하세요.") }
            item { BtnRow("I/O 우선순위 적용" to { if (st.game.isEmpty()) st.log.add(0, "⚠ 게임을 먼저 선택하세요.") else act(JoatCommands.io(st.game)) { ok -> st.setFlag("on:io", ok) } }) } }
    }
}

@Composable fun LogBox(st: UiState) {
    Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0xFF2B2927)).padding(8.dp)) {
        LazyColumn { if (st.log.isEmpty()) item { Text("명령 실행 결과가 여기에 표시됩니다.", color = Color.Gray, fontSize = 11.sp) }
            items(st.log) { Text(it, color = Color(0xFFE6E1DA), fontSize = 11.sp, fontFamily = FontFamily.Monospace); Spacer(Modifier.height(4.dp)) } } }
}
