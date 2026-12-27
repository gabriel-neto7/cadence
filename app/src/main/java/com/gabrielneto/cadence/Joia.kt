package com.gabrielneto.cadence

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Movimento da tela inicial. Os valores são lidos só na hora de desenhar, então a tela não é refeita a cada quadro.
// Com "Remover animações" ligado no Android, tudo muda na hora e não há lascas nem raios.

/** O botão de marcar. As facetas acendem em volta, o visto se desenha e lascas saltam quando a meta fecha. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Joia(
    h: Habito, dia: LocalDate, hoje: LocalDate, aoTocar: () -> Unit, aoSegurar: () -> Unit,
    modificador: Modifier = Modifier, lado: Dp = 76.dp, naCarta: Boolean = false,
) {
    val cores = Cor.atual
    val cor = cores.habito(h.cor)
    val feito = h.feitoEm(dia, hoje)
    val alvo = if (feito) 8 else facetas(h.fracao(dia, hoje))
    val acesas = animateFloatAsState(alvo.toFloat(), tween(if (alvo > 0) 330 else 120, easing = LinearEasing), label = "facetas")
    val fecho = animateFloatAsState(if (feito) 1f else 0f, if (feito) tween(190, 250) else tween(80), label = "visto")
    val pulo = remember { Animatable(1f) }
    val lascas = remember { Animatable(1f) }
    val antes = remember { intArrayOf(alvo) }
    LaunchedEffect(alvo) {
        val subiu = alvo > antes[0]
        antes[0] = alvo
        if (!subiu) return@LaunchedEffect
        launch { pulo.snapTo(.94f); pulo.animateTo(1f, spring(.45f, 600f)) }
        if (feito && h.tipo == Tipo.CRIAR && ValueAnimator.areAnimatorsEnabled()) { lascas.snapTo(0f); lascas.animateTo(1f, tween(520, easing = LinearOutSlowInEasing)) }
    }
    val dedo = remember { MutableInteractionSource() }
    val apertado by dedo.collectIsPressedAsState()
    val afunda = animateFloatAsState(if (apertado) .9f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "dedo")
    val quando = if (dia == hoje) "hoje" else dia.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT))
    Box(
        modificador.defaultMinSize(48.dp, 48.dp)
            .combinedClickable(dedo, null, role = Role.Button, onLongClickLabel = "Editar o dia", onLongClick = aoSegurar, onClick = aoTocar)
            .semantics { contentDescription = "${h.nome}, $quando"; stateDescription = h.diaTexto(dia, hoje) },
        Alignment.Center,
    ) {
        Canvas(Modifier.size(lado).graphicsLayer { val t = afunda.value * pulo.value; scaleX = t; scaleY = t }) {
            drawIntoCanvas {
                pintarJoia(it.nativeCanvas, cor, cores, size.width, acesas.value, fecho.value, naCarta, recaida = h.tipo == Tipo.LARGAR && !feito)
            }
            if (lascas.value < 1f) lascas(lascas.value, if (naCarta) Color.White else cor)
        }
    }
}

/** Oito losangos pequenos saindo do centro e sumindo. */
private fun DrawScope.lascas(t: Float, cor: Color) = repeat(8) { i ->
    val angulo = i * PI / 4 + .39
    val longe = size.width * (if (i % 2 == 0) .98f else .74f) * t
    val lado = size.width * .11f * (1 - t)
    val meio = center + Offset((cos(angulo) * longe).toFloat(), (sin(angulo) * longe).toFloat())
    rotate(45f + 120f * t, meio) { drawRect(cor, meio - Offset(lado / 2, lado / 2), Size(lado, lado)) }
}

/** Raios que giram uma vez atrás da tela quando o dia fecha. [t] vai de 0 a 1. */
fun Modifier.raios(t: () -> Float) = drawBehind {
    val v = t()
    if (v <= 0f || v >= 1f) return@drawBehind
    val centro = Offset(size.width / 2, size.height * .42f)
    val r = size.height
    val cor = Cor.latao.copy(alpha = .38f * sin(v * PI).toFloat())
    repeat(18) { drawArc(cor, it * 20f + 40f * v, 8f, true, centro - Offset(r, r), Size(2 * r, 2 * r)) }
}

/** Ao trocar de visão, cada item sobe para o lugar um pouco depois do anterior. */
fun Modifier.entrar(ordem: Int, animar: Boolean) = composed {
    val t = remember { Animatable(if (animar) 0f else 1f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(320, delayMillis = ordem.coerceAtMost(8) * 40, easing = LinearOutSlowInEasing)) }
    graphicsLayer {
        alpha = t.value
        translationY = (1 - t.value) * 26.dp.toPx()
        val e = .96f + .04f * t.value
        scaleX = e; scaleY = e
    }
}
