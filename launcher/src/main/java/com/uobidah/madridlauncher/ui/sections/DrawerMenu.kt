package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.components.Sym
import com.uobidah.madridlauncher.ui.components.SymIcon
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

data class DrawerItemUi(
    val label: String,
    val glyph: String,
    val tint: Color,
    val status: String? = null,
    val selected: Boolean = false,
)

@Composable
fun DrawerMenu(
    title: String,
    items: List<DrawerItemUi>,
    modifier: Modifier = Modifier,
    onItemClick: (DrawerItemUi) -> Unit = {},
) {
    Box(modifier.fillMaxHeight().background(NavyDeep)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 20.dp)) {
            Text(title, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(18.dp))
            items.forEach { item ->
                DrawerRow(item) { onItemClick(item) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun DrawerRow(item: DrawerItemUi, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(if (item.selected) NavyCard else Color.Transparent)
            .then(if (item.selected || focused) Modifier.border(2.dp, Gold, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(item.tint),
            contentAlignment = Alignment.Center,
        ) {
            SymIcon(item.glyph, color = Color.White, size = 22.sp)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = item.label,
            color = if (item.selected) Gold else TextPrimary,
            fontSize = 17.sp,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
        item.status?.let { status ->
            Text(status, color = TextSecondary, fontSize = 15.sp)
        }
    }
}
