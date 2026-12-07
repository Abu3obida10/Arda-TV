package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.Diagnostics
import com.uobidah.madridlauncher.data.Updater
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Row and button widths, so a 1080p page does not turn into one long blank bar. */
private val ROW_WIDTH = 1180.dp
private val BUTTON_WIDTH = 360.dp

/**
 * The diagnostics channel: three questions answered on screen without him doing
 * anything. When did each feed last succeed, what was the last error, and which
 * version of each file is loaded.
 */
@Composable
fun DiagnosticsScreen(modifier: Modifier = Modifier) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2_000)
        }
    }
    val feeds = remember(tick) { Diagnostics.snapshot() }
    val context = LocalContext.current
    LaunchedEffect(Unit) { Diagnostics.write(context) }
    Column(
        modifier.verticalScroll(rememberScrollState()).fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("وقت الجهاز الآن " + Diagnostics.clock(java.time.Instant.now()), color = TextSecondary, fontSize = 17.sp)
        Spacer(Modifier.height(14.dp))
        if (feeds.isEmpty()) {
            Text("لا يوجد سجل بعد: لم تُقرأ أي تغذية منذ التشغيل", color = TextSecondary, fontSize = 20.sp)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        feeds.forEach { f ->
            Box(
                Modifier.width(ROW_WIDTH).padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp)).background(NavyCard),
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(f.name, color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(18.dp))
                        Text(
                            if (f.lastSuccessAt == null) "لسه ما نجحش"
                            else "نجح " + Diagnostics.clock(f.lastSuccessAt),
                            color = TextPrimary, fontSize = 18.sp,
                        )
                        // The counts sit at the far end of the row so the width is
                        // carrying something instead of leaving a blank half bar.
                        Spacer(Modifier.weight(1f))
                        Text("مرات " + f.successes + " · فشل " + f.failures, color = TextSecondary, fontSize = 18.sp)
                    }
                    if (!f.version.isNullOrBlank()) {
                        Text("النسخة المحمّلة " + f.version, color = TextSecondary, fontSize = 17.sp)
                    }
                    f.lastError?.let {
                        val when_ = if (f.lastErrorAt == null) "" else Diagnostics.clock(f.lastErrorAt) + " · "
                        Text("آخر خطأ " + when_ + it, color = TextPrimary, fontSize = 17.sp)
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(10.dp))
        Text("مصدر التحديث: " + Updater.MANIFESTS.first(), color = TextPrimary, fontSize = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "يُكتب السجل في ملف diagnostics.json داخل مساحة التطبيق بعد كل تحديث.",
            color = TextPrimary, fontSize = 17.sp,
        )
    }
}

/**
 * The updater: reads the release manifest, downloads the APK, checks the hash
 * and hands it to the system installer. Android always shows its own one-tap
 * confirmation; there is no silent path and this screen does not pretend there is.
 */
@Composable
fun UpdateScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(Updater.state) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier.verticalScroll(rememberScrollState()).fillMaxSize(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "الإصدار المثبّت " + Updater.currentVersionName(context),
            color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(18.dp))

        val release = state.available
        when {
            busy || state.busy -> Text("بجرّب أوصل للتحديث…", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            // The endpoint is ours, not his: a failure reads as a sentence.
            state.error != null -> Text(
                (state.error ?: "").replace(Regex("https?://[^\\s،]+"), "الخادم"),
                color = TextPrimary, fontSize = 20.sp,
            )
            release == null -> Text(
                if (state.checkedAt == null) "لم يُتحقق بعد" else "لا يوجد تحديث أحدث",
                color = TextPrimary, fontSize = 22.sp,
            )
            else -> {
                Text("تحديث متاح " + release.versionName, color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                release.notes?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = TextSecondary, fontSize = 17.sp)
                }
                Spacer(Modifier.height(16.dp))
                FocusableBox(
                    modifier = Modifier.width(BUTTON_WIDTH).height(64.dp),
                    shape = RoundedCornerShape(14.dp),
                    background = NavyCard,
                    onClick = {
                        busy = true
                        message = null
                        scope.launch {
                            runCatching {
                                val file = Updater.download(context, release)
                                Updater.install(context, file)
                                message = "وافق على شاشة التثبيت التي ستظهر الآن"
                            }.onFailure { message = it.message ?: "فشل التحديث" }
                            busy = false
                            state = Updater.state
                        }
                    },
                ) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                        Text("تحميل وتثبيت", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FocusableBox(
            modifier = Modifier.width(BUTTON_WIDTH).height(56.dp),
            shape = RoundedCornerShape(14.dp),
            // Same fill as the divider token, a real edge and bold text: the card
            // behind it is NavyCard, so without these it read as disabled.
            background = com.uobidah.madridlauncher.ui.theme.NavyBorder,
            borderColor = TextSecondary,
            onClick = {
                busy = true
                scope.launch {
                    Updater.check(context)
                    busy = false
                    state = Updater.state
                }
            },
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                Text("تحقق الآن", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        message?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, color = TextSecondary, fontSize = 17.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "أندرويد يطلب موافقتك مرة واحدة على شاشة التثبيت، ولا يسمح بالتثبيت الصامت.",
            color = TextPrimary, fontSize = 17.sp,
        )
    }
}
