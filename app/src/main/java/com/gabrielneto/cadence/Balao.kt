package com.gabrielneto.cadence

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch

/** O que fica atrás do balão: desfocado do Android 12 em diante, e sem toque nem leitor de tela enquanto ele está aberto. */
fun Modifier.atrasDoBalao(aberto: Boolean, t: () -> Float) = graphicsLayer {
    val raio = 14.dp.toPx() * t().coerceIn(0f, 1f)
    renderEffect = if (Build.VERSION.SDK_INT >= 31 && raio > .5f) BlurEffect(raio, raio) else null
}.then(if (aberto) Modifier.clearAndSetSemantics { } else Modifier)

/** A carta que cresce de onde estava ([origem], na janela) e volta para lá ao fechar. [t] vai de 0 a 1. */
@Composable
fun Balao(origem: Rect?, t: Animatable<Float, AnimationVector1D>, aoFechar: () -> Unit, conteudo: @Composable (fechar: () -> Unit) -> Unit) {
    val escopo = rememberCoroutineScope()
    var saindo by remember { mutableStateOf(false) }
    var lugar by remember { mutableStateOf(Rect.Zero) }
    val fechar = {
        if (!saindo) { saindo = true; escopo.launch { t.animateTo(0f, tween(240, easing = FastOutLinearInEasing)); aoFechar() } }
        Unit
    }
    LaunchedEffect(Unit) { t.animateTo(1f, spring(.82f, 420f)) }
    BackHandler { fechar() }
    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(Cor.fundo.copy(alpha = .6f * t.value.coerceIn(0f, 1f))) }
            .clickable(null, null, onClickLabel = "Fechar", onClick = fechar),
    ) {
        Box(
            Modifier.padding(horizontal = 12.dp, vertical = 20.dp).fillMaxSize().onPlaced { lugar = it.boundsInWindow() }.graphicsLayer {
                val o = origem ?: Rect(lugar.center, lugar.width * .4f)
                transformOrigin = TransformOrigin(0f, 0f)
                if (lugar.width > 0f) {
                    scaleX = lerp(o.width / lugar.width, 1f, t.value); scaleY = lerp(o.height / lugar.height, 1f, t.value)
                    translationX = lerp(o.left - lugar.left, 0f, t.value); translationY = lerp(o.top - lugar.top, 0f, t.value)
                }
                alpha = (t.value * 2.5f).coerceIn(0f, 1f)
            }.clip(CANTO_CARTA).background(Cor.fundo).border(1.dp, Cor.linha, CANTO_CARTA)
                // O toque num espaço vazio do balão não pode chegar ao fundo, que fecha.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        ) { conteudo(fechar) }
    }
}
