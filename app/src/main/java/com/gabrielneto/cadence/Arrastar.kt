package com.gabrielneto.cadence

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Segurar um hábito, levantar e soltar em outro lugar, em lista ou em colunas.
 * O gesto fica no recipiente, que não muda de lugar; cada item só diz onde está e por onde pode ser pego.
 */
class Arrasto(private val escopo: CoroutineScope, private val rolagem: ScrollState) {
    /** A ordem enquanto o dedo está na tela, ou null. */
    var ordem by mutableStateOf<List<Int>?>(null); private set
    var pego by mutableStateOf<Int?>(null); private set
    var canto by mutableStateOf(Offset.Zero); private set
    internal var recipiente: LayoutCoordinates? = null
    internal val lugares = HashMap<Int, Rect>()
    internal val alcas = HashMap<Pair<Int, String>, LayoutCoordinates>()
    internal val deslizes = HashMap<Int, Animatable<Offset, *>>()
    private var naMao = Offset.Zero
    private var alturaAntes = 0
    private var ancora: Int? = null
    private var esperando = false

    internal fun quemEsta(ponto: Offset): Int? {
        val r = recipiente?.takeIf { it.isAttached } ?: return null
        return alcas.entries.find { (_, c) -> c.isAttached && r.localBoundingBoxOf(c, false).contains(ponto) }?.key?.first
    }

    internal fun pegar(id: Int, ponto: Offset, ids: List<Int>) {
        canto = lugares.getValue(id).topLeft
        naMao = ponto - canto
        alturaAntes = recipiente?.size?.height ?: 0
        ancora = null
        ordem = ids
        esperando = false
        pego = id
    }

    internal fun mover(ponto: Offset) {
        canto = ponto - naMao
        trocar()
    }

    private fun trocar() {
        val id = pego ?: return
        val l = ordem ?: return
        // Até o item trocado chegar ao lugar novo, as posições conhecidas são as antigas.
        if (esperando) return
        val meu = lugares[id] ?: return
        val centro = canto + Offset(meu.width / 2, meu.height / 2)
        val i = l.indexOf(id)
        val alvo = l.firstOrNull { outro ->
            val o = lugares[outro]
            outro != id && o != null && o.contains(centro) && when {
                // Em colunas os cartões têm o mesmo tamanho: basta entrar no lugar do outro. Em lista, passar do meio.
                o.width < (recipiente?.size?.width ?: 0) * .7f -> true
                else -> if (l.indexOf(outro) > i) centro.y > o.center.y else centro.y < o.center.y
            }
        } ?: return
        val j = l.indexOf(alvo)
        ordem = l.toMutableList().apply { add(j, removeAt(i)) }
        esperando = true
    }

    /** Onde a lista começa e a altura dela enquanto está encolhida: quem foi pego continua debaixo do dedo. */
    internal fun ancorar(alturas: List<Int>, posicao: Int): Pair<Int, Int> {
        val inicio = ancora ?: (canto.y.toInt() - alturas.take(posicao).sum()).coerceAtLeast(0).also { ancora = it }
        return inicio to maxOf(alturaAntes, inicio + alturas.sum())
    }

    internal fun assentou(id: Int) { if (id == pego) esperando = false }

    /** Perto do alto ou do pé da tela, a lista rola sozinha até o fim ou até o dedo sair dali. */
    internal suspend fun rolarNaBorda(alturaDoDedo: () -> Float?, borda: Float, altoDaTela: Float) {
        // Quem pega um item já perto da borda não quer rolar: só conta ir na direção dela.
        val inicio = alturaDoDedo() ?: return
        snapshotFlow { alturaDoDedo() }.collectLatest { y ->
            val passo = when { y == null || abs(y - inicio) < borda / 4 -> 0f; y < borda && y < inicio -> (y - borda) / 14; y > altoDaTela - borda && y > inicio -> (y - altoDaTela + borda) / 14; else -> 0f }
            while (passo != 0f) {
                withFrameNanos { }
                val andou = rolagem.scrollBy(passo)
                if (andou == 0f) break
                canto += Offset(0f, andou)
                trocar()
            }
        }
    }

    internal fun alturaNaTela(ponto: Offset) = recipiente?.takeIf { it.isAttached }?.localToWindow(ponto)?.y

    internal fun soltar(aoOrdem: (List<Int>) -> Unit) {
        val id = pego ?: return
        val nova = ordem ?: return
        val falta = canto - (lugares[id]?.topLeft ?: canto)
        @Suppress("UNCHECKED_CAST")
        val desliza = deslizes[id] as Animatable<Offset, *>?
        escopo.launch(start = CoroutineStart.UNDISPATCHED) {
            desliza?.snapTo(falta)
            pego = null
            desliza?.animateTo(Offset.Zero)
        }
        pego = null
        aoOrdem(nova)
        ordem = null
    }

    /** Onde o item está na janela, para o balão crescer de lá. */
    fun naTela(id: Int): Rect? = recipiente?.takeIf { it.isAttached }?.let { r -> lugares[id]?.translate(r.localToWindow(Offset.Zero)) }
}

@Composable
fun lembrarArrasto(rolagem: ScrollState): Arrasto {
    val escopo = rememberCoroutineScope()
    return remember { Arrasto(escopo, rolagem) }
}

/** Vai no pai direto dos itens. [ids] é a ordem de agora; [aoOrdem] recebe a nova quando a pessoa solta. */
fun Modifier.recebeArrasto(a: Arrasto, ids: List<Int>, aoOrdem: (List<Int>) -> Unit) = composed {
    val agora by rememberUpdatedState(ids)
    val guardar by rememberUpdatedState(aoOrdem)
    val toque = LocalHapticFeedback.current
    val dedo = remember { mutableStateOf<Float?>(null) }
    val altoDaTela = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toFloat()
    val borda = with(androidx.compose.ui.platform.LocalDensity.current) { 90.dp.toPx() }
    if (a.pego != null) LaunchedEffect(a) { a.rolarNaBorda({ dedo.value }, borda, altoDaTela) }
    onPlaced { a.recipiente = it }.pointerInput(a) {
        // Na passagem inicial o recipiente vê o dedo antes dos botões de dentro, e pode tirar o toque deles ao levantar.
        awaitEachGesture {
            val inicio = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val id = a.quemEsta(inicio.position)
            if (id == null || agora.size < 2) return@awaitEachGesture
            val desistiu = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val m = e.changes.find { it.id == inicio.id }
                    if (m == null || !m.pressed || e.changes.size > 1 || (m.position - inicio.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (desistiu != null) return@awaitEachGesture
            toque.performHapticFeedback(HapticFeedbackType.LongPress)
            dedo.value = a.alturaNaTela(inicio.position)
            a.pegar(id, inicio.position, agora)
            try {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    e.changes.forEach { it.consume() }
                    val m = e.changes.find { it.id == inicio.id }
                    if (m == null || !m.pressed) break
                    a.mover(m.position)
                    dedo.value = a.alturaNaTela(m.position)
                }
            } finally {
                dedo.value = null
                a.soltar(guardar)
            }
        }
    }
}

/** Vai em cada item. Quem está na mão segue o dedo; os outros deslizam para o lugar novo. */
fun Modifier.arrastavel(a: Arrasto, id: Int) = composed {
    val escopo = rememberCoroutineScope()
    val desliza = remember(id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    DisposableEffect(id) {
        a.deslizes[id] = desliza
        onDispose { a.deslizes.remove(id); a.lugares.remove(id) }
    }
    val naMao = a.pego == id
    zIndex(if (naMao) 1f else 0f).onPlaced { c ->
        val r = a.recipiente?.takeIf { it.isAttached } ?: return@onPlaced
        val novo = Rect(r.localPositionOf(c, Offset.Zero), c.size.toSize())
        val velho = a.lugares.put(id, novo)
        a.assentou(id)
        // Vale também sem arrasto: ao marcar, a carta desce para a pilha e as outras sobem.
        if (a.pego != id && velho != null && velho.topLeft != novo.topLeft) escopo.launch(start = CoroutineStart.UNDISPATCHED) {
            desliza.snapTo(velho.topLeft - novo.topLeft + desliza.value)
            desliza.animateTo(Offset.Zero)
        }
    }.graphicsLayer {
        val d = if (a.pego == id) a.canto - (a.lugares[id]?.topLeft ?: a.canto) else desliza.value
        translationX = d.x
        translationY = d.y
        if (a.pego == id) { scaleX = 1.03f; scaleY = 1.03f; shadowElevation = 14.dp.toPx(); shape = CANTO_CARTA }
    }
}

/** Marca por onde o item pode ser pego. Os losangos e os dias ficam de fora: segurar neles edita o dia. */
fun Modifier.alca(a: Arrasto, id: Int, parte: String = "nome") = composed {
    DisposableEffect(id, parte) { onDispose { a.alcas.remove(id to parte) } }
    onPlaced { a.alcas[id to parte] = it }
}

/** Para quem usa leitor de tela, que não consegue arrastar. */
fun Modifier.moverPorVoz(ids: List<Int>, id: Int, aoOrdem: (List<Int>) -> Unit) = semantics {
    val i = ids.indexOf(id)
    fun ir(j: Int) = (j in ids.indices).also { if (it) aoOrdem(ids.toMutableList().apply { add(j, removeAt(i)) }) }
    customActions = listOf(CustomAccessibilityAction("Mover para antes") { ir(i - 1) }, CustomAccessibilityAction("Mover para depois") { ir(i + 1) })
}
