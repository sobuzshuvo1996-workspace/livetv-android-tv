package com.sobuz.livetv.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobuz.livetv.Screen
import com.sobuz.livetv.TvViewModel

@Composable
fun SearchScreen(vm: TvViewModel) {
    BackHandler { vm.screen = Screen.HOME }
    val context = LocalContext.current
    val q = vm.searchQuery
    val results = remember(q, vm.channels, vm.deadUrls) { vm.search(q) }
    val fieldRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) {
                vm.searchQuery = text
                focusManager.moveFocus(FocusDirection.Down)
            }
        }
    }
    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, tr("Say a channel name", "চ্যানেলের নাম বলুন"))
        runCatching { voice.launch(intent) }.onFailure {
            Toast.makeText(context, tr("Voice search is not available on this device", "এই ডিভাইসে ভয়েস সার্চ নেই"), Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { fieldRequester.requestFocus() }
        if (vm.voiceRequested) { vm.voiceRequested = false; startVoice() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(horizontal = 40.dp, vertical = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Search", "খুঁজুন"), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
            TvButton(tr("🎤 Voice", "🎤 ভয়েস")) { startVoice() }
            Spacer(Modifier.width(12.dp))
            TvButton(tr("← Back", "← ফিরে যান")) { vm.screen = Screen.HOME }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = q,
            onValueChange = { vm.searchQuery = it },
            singleLine = true,
            placeholder = { Text(tr("Channel name or number…  e.g. Somoy, Sports, 12", "চ্যানেলের নাম বা নম্বর…  যেমন Somoy, Sports, 12")) },
            modifier = Modifier.widthIn(max = 900.dp).focusRequester(fieldRequester),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focusManager.moveFocus(FocusDirection.Down)
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent, unfocusedBorderColor = TextSecondary,
                focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, cursorColor = Accent,
            ),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (q.isBlank()) tr("Type or speak to search all channels", "সব চ্যানেলে খুঁজতে লিখুন বা বলুন")
            else tr("${results.size} result(s)", "${results.size}টি ফলাফল"),
            color = TextSecondary, fontSize = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 170.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(results, key = { it.key }) { ch ->
                ChannelCard(ch, favorite = ch.url in vm.favorites, offline = vm.isOffline(ch)) {
                    vm.openList(results, ch)
                }
            }
        }
    }
}
