package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.Diagnostics
import com.uobidah.madridlauncher.feature.audio.AlertAudioLibrary
import com.uobidah.madridlauncher.feature.audio.AlertAudioStore
import com.uobidah.madridlauncher.feature.audio.ui.AudioSettingsScreen
import com.uobidah.madridlauncher.data.Updater
import com.uobidah.madridlauncher.ui.Actions
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * إعدادات: what this install is, and where the three states that matter live.
 *
 * Everything on this page is read from the app, not written by hand: the
 * version comes from the package, the update line from the updater's own state,
 * and the feed line from the same diagnostics the diagnostics screen shows.
 */
private val ROW_WIDTH = 1180.dp
private val BUTTON_WIDTH = 360.dp

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var pane by remember { mutableStateOf(0) } // 0 = settings, 1 = diagnostics, 2 = update
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2_000)
        }
    }

    when (pane) {
        1 -> {
            BackRow("التشخيص") { pane = 0 }
            DiagnosticsScreen(Modifier.fillMaxSize())
            return
        }
        2 -> {
            BackRow("تحديث البرنامج") { pane = 0 }
            UpdateScreen(Modifier.fillMaxSize())
            return
        }
        4 -> {
            // المصادر: the last thing in Settings, as he asked, rather than a
            // door of its own in the drawer.
            SourcesScreen(onBack = { pane = 0 }, modifier = Modifier.fillMaxSize())
            return
        }
        3 -> {
            // أصوات التنبيه: a full screen of its own, not a dialog - choosing a
            // sound, a timing and a repeat count is a decision, and decisions
            // get the whole panel on a TV.
            BackRow("أصوات التنبيه") { pane = 0 }
            val store = remember { AlertAudioStore(context) }
            val library = remember { AlertAudioLibrary(context) }
            var sound by remember { mutableStateOf(store.read()) }
            AudioSettingsScreen(
                settings = sound,
                library = remember { library.available() },
                onSettingsChange = { sound = it; store.write(it) },
                modifier = Modifier.fillMaxSize(),
            )
            return
        }
    }

    val versionName = remember { Updater.currentVersionName(context) }
    val versionCode = remember { Updater.currentVersionCode(context) }
    val state = remember(tick) { Updater.state }
    val feeds = remember(tick) { Diagnostics.snapshot() }
    val ok = feeds.count { it.lastSuccessAt != null }

    Column(
        modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.width(ROW_WIDTH).padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("الإصدار", color = TextSecondary, fontSize = 20.sp)
            Spacer(Modifier.width(18.dp))
            Text(
                // The revision is read out of the binary, so this line and the
                // APK cannot disagree. The name in the update file is derived
                // from the same value.
                latinDigitsOf(versionName) + "  (" + latinDigitsOf(versionCode.toString()) + ")" +
                    "  \u00B7  " + latinDigitsOf(com.uobidah.madridlauncher.BuildConfig.GIT_REVISION),
                color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            )
        }

        Row(
            Modifier.width(ROW_WIDTH).padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("آخر فحص للتحديث", color = TextSecondary, fontSize = 20.sp)
            Spacer(Modifier.width(18.dp))
            Text(updateLine(state), color = TextPrimary, fontSize = 22.sp)
        }

        Row(
            Modifier.width(ROW_WIDTH).padding(bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("التغذيات", color = TextSecondary, fontSize = 20.sp)
            Spacer(Modifier.width(18.dp))
            Text(
                if (feeds.isEmpty()) "لم تُقرأ أي تغذية بعد"
                else latinDigitsOf(ok.toString()) + " من " + latinDigitsOf(feeds.size.toString()) + " نجحت آخر مرة",
                color = TextPrimary, fontSize = 22.sp,
            )
        }

        // What the feeds actually did, one row each: the time of the last
        // success and the last error if there was one. An empty page is not
        // diagnostics; this is.
        if (feeds.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            feeds.forEach { f ->
                Row(
                    Modifier.width(ROW_WIDTH).padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        f.name,
                        color = TextSecondary, fontSize = 18.sp,
                        modifier = Modifier.width(420.dp),
                    )
                    Text(
                        if (f.lastSuccessAt != null) Diagnostics.clock(f.lastSuccessAt) else "لم تنجح بعد",
                        color = TextPrimary, fontSize = 18.sp,
                    )
                    // أي نسخة شافها: من غير الرقم ده «آخر نجاح» مش بيقول حاجة.
                    if (f.version != null) {
                        Spacer(Modifier.width(14.dp))
                        Text(
                            "نسخة " + latinDigitsOf(f.version),
                            color = TextSecondary, fontSize = 17.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    if (f.lastError != null) {
                        Spacer(Modifier.width(18.dp))
                        Text(
                            f.lastError,
                            color = Gold, fontSize = 17.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // «المصادر» بقت شاشة كاملة (pane 4). القايمة inline اتشالت:
        // قايمتين لنفس الحاجة معناه واحدة منهم هتقدم وهتكدب.
        Spacer(Modifier.height(20.dp))

        Row(Modifier.padding(bottom = 12.dp)) {
            SettingsButton("أصوات التنبيه") { pane = 3 }
        }

        Row {
            SettingsButton("التشخيص") { pane = 1 }
            Spacer(Modifier.width(12.dp))
            SettingsButton("تحديث البرنامج") { pane = 2 }
            Spacer(Modifier.width(12.dp))
            SettingsButton("إعدادات أندرويد") { Actions.quick(context, "الإعدادات") }
            Spacer(Modifier.width(12.dp))
            SettingsButton("المصادر") { pane = 4 }
        }
    }
}

/** Arabic-Indic digits to Latin: every number this launcher draws is Latin. */
private fun latinDigitsOf(s: String): String = buildString(s.length) {
    for (ch in s) {
        append(
            when (ch) {
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                else -> ch
            },
        )
    }
}

private fun updateLine(state: Updater.State): String = when {
    state.busy -> "جارٍ الفحص الآن…"
    state.error != null -> "تعذر الفحص: " + state.error
    state.available != null ->
        "يوجد إصدار أحدث " + latinDigitsOf(state.available!!.versionName)
    state.checkedAt == null -> "لم يُفحص بعد"
    else -> "لا يوجد تحديث"
}

@Composable
private fun BackRow(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Gold, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(20.dp))
        FocusableBox(
            modifier = Modifier.height(50.dp),
            shape = RoundedCornerShape(12.dp),
            background = NavyCard,
            onClick = onBack,
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                Text("رجوع", color = Gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SourceLine(name: String, detail: String) {
    Row(
        Modifier.width(ROW_WIDTH).padding(bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = TextPrimary, fontSize = 18.sp, modifier = Modifier.width(360.dp))
        Text(detail, color = TextSecondary, fontSize = 17.sp)
    }
}

@Composable
private fun SettingsButton(label: String, onClick: () -> Unit) {
    FocusableBox(
        modifier = Modifier.width(BUTTON_WIDTH).height(60.dp),
        shape = RoundedCornerShape(14.dp),
        background = NavyCardAlt,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(label, color = Gold, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        }
    }
}
