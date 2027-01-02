package com.sobuz.livetv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.sobuz.livetv.TvViewModel
import com.sobuz.livetv.data.PhoneSetupServer

private fun qrBitmap(text: String, size: Int = 480): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size)
    for (y in 0 until size) for (x in 0 until size) px[y * size + x] = if (m[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

/** Restarts the app (used after restoring a backup). */
fun restartApp(activity: Activity) {
    val i = activity.packageManager.getLaunchIntentForPackage(activity.packageName) ?: return
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    activity.startActivity(i)
    Runtime.getRuntime().exit(0)
}

/** Shows a QR code; the phone opens a page to paste links and to back up / restore. */
@Composable
fun PhoneSetupDialog(vm: TvViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var url by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val server = remember {
        PhoneSetupServer(
            key = vm.prefs.setupKey,
            current = { vm.savedLinks() },
            backupJson = { vm.prefs.exportJson() },
            onSave = { m, e, g, en ->
                vm.saveFromPhone(m, e, g, en)
                val n = listOf(m, e).sumOf { t -> t.split('\n', ' ').count { it.startsWith("http", true) } }
                Toast.makeText(context, tr("Links received from phone: $n playlist link(s), entertainment ${if (en.isNotBlank()) "set" else "empty"}", "ফোন থেকে লিংক এসেছে: ${n}টি প্লেলিস্ট, বিনোদন ${if (en.isNotBlank()) "সেট হয়েছে" else "খালি"}"), Toast.LENGTH_LONG).show()
            },
            onRestore = { json ->
                val ok = vm.prefs.importJson(json)
                if (ok) {
                    Toast.makeText(context, tr("Backup restored – restarting…", "ব্যাকআপ ফেরত এসেছে – নতুন করে চালু হচ্ছে…"), Toast.LENGTH_LONG).show()
                    Handler(Looper.getMainLooper()).postDelayed({ (context as? Activity)?.let { restartApp(it) } }, 1500)
                }
                ok
            },
        )
    }
    DisposableEffect(Unit) {
        val u = server.start()
        if (u == null) failed = true else url = u
        onDispose { server.stop() }
    }
    val qr = remember(url) { url?.let { runCatching { qrBitmap(it).asImageBitmap() }.getOrNull() } }
    val closeReq = remember { FocusRequester() }
    BackHandler { onClose() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { closeReq.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Color(0xE6000000)), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 980.dp).clip(RoundedCornerShape(22.dp)).background(CardBg).padding(30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(280.dp).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp), contentAlignment = Alignment.Center) {
                if (qr != null) Image(qr, contentDescription = "QR", filterQuality = FilterQuality.None, modifier = Modifier.fillMaxSize())
                else if (failed) Icon(Icons.Filled.Warning, contentDescription = null, tint = Color.Black, modifier = Modifier.size(40.dp))
                else Text("…", color = Color.Black, fontSize = 40.sp)
            }
            Spacer(Modifier.width(30.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Set up from your phone", "ফোন দিয়ে সেটআপ"), color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(tr("1. Connect the phone to the same Wi-Fi as this TV box.", "১. ফোনটি এই টিভি বক্সের একই Wi-Fi-তে যুক্ত করুন।"), color = TextSecondary, fontSize = 16.sp)
                Text(tr("2. Scan the QR code with the phone camera.", "২. ফোনের ক্যামেরা দিয়ে QR কোডটি স্ক্যান করুন।"), color = TextSecondary, fontSize = 16.sp)
                Text(tr("3. Paste the playlist links and press \"Save to TV\". You can also download or restore a backup there.",
                    "৩. প্লেলিস্ট লিংক পেস্ট করে \"Save to TV\" চাপুন। সেখান থেকে ব্যাকআপ ডাউনলোড বা ফেরতও আনা যায়।"), color = TextSecondary, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                when {
                    failed -> Text(tr("Could not start – is the box connected to Wi-Fi or LAN?", "চালু করা যায়নি – বক্স কি Wi-Fi বা LAN-এ যুক্ত?"), color = LiveRed, fontSize = 15.sp)
                    url != null -> Text(tr("Or type in the phone browser:  ", "অথবা ফোনের ব্রাউজারে লিখুন:  ") + url, color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                TvButton(tr(" Done", " শেষ"), Modifier.focusRequester(closeReq)) { onClose() }
            }
        }
    }
}
