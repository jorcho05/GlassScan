package com.glassscan.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glassscan.app.ui.glass.glass
import com.glassscan.app.ui.glass.pressable
import com.glassscan.app.ui.screens.CameraScreen
import com.glassscan.app.ui.screens.CropScreen
import com.glassscan.app.ui.screens.EditorScreen
import com.glassscan.app.ui.screens.HomeScreen
import com.glassscan.app.ui.theme.LocalGlass
import kotlinx.coroutines.delay

@Composable
fun AppRoot(vm: AppViewModel) {
    val screen = vm.stack.last()
    val depth = vm.stack.size

    BackHandler(enabled = depth > 1 || screen is Screen.Crop) { vm.back() }

    Box(Modifier.fillMaxSize().background(LocalGlass.current.bgBottom)) {
        AnimatedContent(
            targetState = screen,
            contentKey = { it::class to ((it as? Screen.Editor)?.docId ?: (it as? Screen.Crop)?.pageIds) },
            transitionSpec = {
                val forward = vm.stack.contains(initialState)
                if (forward) {
                    (slideInHorizontally(tween(320)) { it / 4 } + fadeIn(tween(260))) togetherWith fadeOut(tween(180))
                } else {
                    fadeIn(tween(240)) togetherWith (slideOutHorizontally(tween(300)) { it / 4 } + fadeOut(tween(220)))
                }
            },
            label = "nav",
        ) { s ->
            when (s) {
                is Screen.Home -> HomeScreen(vm)
                is Screen.Camera -> CameraScreen(vm, s)
                is Screen.Crop -> CropScreen(vm, s)
                is Screen.Editor -> EditorScreen(vm, s)
            }
        }

        // Aviso flotante (tipo "toast" de cristal)
        val msg = vm.message
        LaunchedEffect(msg?.id) {
            if (msg != null) { delay(if (msg.action != null) 5000 else 2800); if (vm.message?.id == msg.id) vm.message = null }
        }
        AnimatedVisibility(
            visible = msg != null,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp, start = 16.dp, end = 16.dp),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val m = remember(msg?.id) { msg } ?: return@AnimatedVisibility
            val p = LocalGlass.current
            Row(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), elevation = 18.dp).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(m.text, color = p.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (m.actionLabel != null && m.action != null) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        m.actionLabel, color = p.accent, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.pressable({ m.action?.invoke(); vm.message = null }).padding(6.dp),
                    )
                }
            }
        }

        // Overlay de trabajo en curso
        val busy = vm.busy
        AnimatedVisibility(busy != null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                    .clickable(remember { MutableInteractionSource() }, null) {},
                contentAlignment = Alignment.Center,
            ) {
                val p = LocalGlass.current
                AnimatedVisibility(true, enter = scaleIn(initialScale = 0.85f) + fadeIn()) {
                    Column(
                        Modifier.width(230.dp).glass(RoundedCornerShape(30.dp), elevation = 24.dp).padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = p.accent, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.size(16.dp))
                        Text(busy ?: "", color = p.text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
