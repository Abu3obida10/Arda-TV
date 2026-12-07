package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.components.Sym
import com.uobidah.madridlauncher.ui.components.SymIcon
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

data class QuickActionUi(
    val label: String,
    val glyph: String,
    val tint: Color,
)

/** Nine tiles, matching the quick action row in the design. */
val DefaultQuickActions: List<QuickActionUi> = listOf(
    QuickActionUi("إضافة", Sym.Add, TextPrimary),
    QuickActionUi("كل التطبيقات", Sym.Apps, TextPrimary),
    QuickActionUi("الإعدادات", Sym.Settings, com.uobidah.madridlauncher.ui.theme.Brand.Settings),
    QuickActionUi("موسيقى", Sym.Headphones, com.uobidah.madridlauncher.ui.theme.Brand.Music),
    QuickActionUi("الملفات", Sym.Folder, com.uobidah.madridlauncher.ui.theme.Brand.Settings),
    QuickActionUi("المتصفح", Sym.Public, com.uobidah.madridlauncher.ui.theme.Brand.Browser),
    QuickActionUi("شاهد", Sym.LiveTv, com.uobidah.madridlauncher.ui.theme.Brand.Shahid),
    QuickActionUi("نتفليكس", Sym.PlayArrow, com.uobidah.madridlauncher.ui.theme.Brand.Netflix),
    QuickActionUi("يوتيوب", Sym.PlayArrow, com.uobidah.madridlauncher.ui.theme.Brand.Netflix),
)

@Composable
fun QuickActions(
    actions: List<QuickActionUi>,
    onAction: (QuickActionUi) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = actions.size,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    actions.chunked(columns.coerceAtLeast(1)).forEach { rowActions ->
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.app_row.gap", 18f))) {
        rowActions.forEach { action ->
            // The approved render's cell is 190x132: a 66px coloured square with
            // a white glyph, and the label inside the cell under it.
            Column(Modifier.weight(1f)) {
                FocusableBox(
                    modifier = Modifier.fillMaxWidth().height(com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.app_row.cell_height", 132f)),
                    shape = RoundedCornerShape(18.dp),
                    background = NavyCardAlt,
                    onClick = { onAction(action) },
                ) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            Modifier.size(66.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (action.tint == TextSecondary) NavyCard else action.tint),
                            contentAlignment = Alignment.Center,
                        ) {
                            SymIcon(action.glyph, color = Color.White, size = 32.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(action.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        repeat(columns.coerceAtLeast(1) - rowActions.size) { Spacer(Modifier.weight(1f)) }
    }
    }
    }
}
