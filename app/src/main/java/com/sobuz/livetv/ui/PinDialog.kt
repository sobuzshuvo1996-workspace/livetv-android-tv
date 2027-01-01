package com.sobuz.livetv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.width
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 4-digit PIN entry that works with remote number keys, the on-screen keypad (D-pad) or touch.
 * [onSubmit] returns null if accepted, or an error message to show.
 */
@Composable
fun PinDialog(title: String, subtitle: String? = null, onSubmit: (String) -> String?, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    BackHandler { onCancel() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }

    fun add(d: String) {
        if (pin.length >= 4) return
        pin += d
        error = null
        if (pin.length == 4) {
            val err = onSubmit(pin)
            if (err != null) { error = err; pin = "" }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .onPreviewKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                if (code in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9) {
                    if (e.type == KeyEventType.KeyDown) add((code - AndroidKeyEvent.KEYCODE_0).toString())
                    true
                } else false
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(CardBg)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            subtitle?.let { Text(it, color = TextSecondary, fontSize = 14.sp) }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier.size(18.dp).clip(CircleShape)
                            .background(if (i < pin.length) Accent else Color(0xFF4A2A40))
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(error ?: tr("Use the number keys or the keypad", "নম্বর বাটন বা কিপ্যাড ব্যবহার করুন"),
                color = if (error != null) LiveRed else TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✕"))
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                    row.forEachIndexed { c, k ->
                        FocusBox(
                            onClick = {
                                when (k) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "✕" -> onCancel()
                                    else -> add(k)
                                }
                            },
                            focusedScale = 1.1f,
                            modifier = Modifier.size(64.dp, 52.dp).then(if (r == 0 && c == 0) Modifier.focusRequester(first) else Modifier),
                        ) {
                            when (k) {
                                "⌫" -> Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
                                "✕" -> Icon(Icons.Filled.Close, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
                                else -> Text(k, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
