package com.gabrielneto.cadence

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Pequeno e médio: um hábito, que é a carta inteira. Vários: as cartas do que falta e, embaixo, o que já foi feito. */
class WidgetPequeno : WidgetBase()
class WidgetMedio : WidgetBase()
class WidgetVarios : WidgetBase()

abstract class WidgetBase : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gerente: AppWidgetManager, ids: IntArray) = ids.forEach { desenhar(contexto, gerente, it) }
    override fun onAppWidgetOptionsChanged(contexto: Context, gerente: AppWidgetManager, id: Int, opcoes: Bundle) = desenhar(contexto, gerente, id)
    override fun onDeleted(contexto: Context, ids: IntArray) = ids.forEach { Ajustes.soltarWidget(it) }
}

private const val FIXO = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

fun atualizarWidgets(contexto: Context) {
    val gerente = AppWidgetManager.getInstance(contexto) ?: return
    listOf(WidgetPequeno::class.java, WidgetMedio::class.java, WidgetVarios::class.java).forEach { tipo ->
        gerente.getAppWidgetIds(ComponentName(contexto, tipo)).forEach { desenhar(contexto, gerente, it) }
    }
}

fun desenhar(contexto: Context, gerente: AppWidgetManager, id: Int) {
    val tipo = gerente.getAppWidgetInfo(id)?.provider?.className ?: return
    val (l, a) = when (tipo) {
        WidgetPequeno::class.java.name -> 130 to 66
        WidgetMedio::class.java.name -> 290 to 146
        else -> 290 to 228
    }
    // Com o celular em pé, a tela inicial informa a largura no mínimo e a altura no máximo.
    val o = gerente.getAppWidgetOptions(id)
    val largura = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: l
    val altura = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: a
    gerente.updateAppWidget(
        id, if (tipo == WidgetVarios::class.java.name) vistaDeVarios(contexto, largura, altura)
        else vistaDeUm(contexto, id, largura, altura),
    )
}

private fun tocar(contexto: Context, h: Habito) = PendingIntent.getBroadcast(
    contexto, h.id, Intent(contexto, LembreteReceiver::class.java).setAction(ACAO_TOCAR).putExtra("id", h.id), FIXO,
)

// Iguais aos números dos arquivos widget*.xml.
private const val MARGEM = 6
private const val VAO = 6f
private const val TOPO = 33f
/** Altura da fileira do que já foi feito, e a menor de uma carta: é também a área de toque da joia. */
private const val BAIXA = 48f
/** Largura da joia ao lado do nome, e lado da joia acima da grade. */
private const val JOIA = 52f
private const val JOIA_ALTA = 64f
/** A partir desta largura cabem duas cartas lado a lado. */
private const val LARGO = 240f

/** Como a carta se arruma no espaço que tem. Cada forma põe a joia num lugar e num tamanho, no seu arquivo de layout. */
private enum class Forma(val layout: Int, val joia: Float) {
    /** Nome à esquerda e joia à direita. */
    LINHA(R.layout.widget_linha, 44f),
    /** Estreita e alta: nome em cima, na largura toda, e joia no canto de baixo. */
    EM_PE(R.layout.widget_em_pe, 46f),
    /** Larga e alta: nome e joia em cima, grade embaixo. */
    COM_GRADE(R.layout.widget_cartao, 58f),
    /** Larga e alta, mas de uma tarefa, que não tem histórico: tudo maior. */
    TAREFA(R.layout.widget_tarefa, 84f),
}

private fun formaDe(h: Habito, l: Float, a: Float) = when {
    l < 180 -> if (a >= 84) Forma.EM_PE else Forma.LINHA
    a < 112 -> Forma.LINHA
    h.tarefa -> Forma.TAREFA
    else -> Forma.COM_GRADE
}

private fun moldura(contexto: Context, cores: Cores) = RemoteViews(contexto.packageName, R.layout.widget).apply {
    setInt(android.R.id.background, "setBackgroundResource", when {
        !cores.escuro -> R.drawable.moldura_clara
        cores.fundo == Color.Black -> R.drawable.moldura_preta
        else -> R.drawable.moldura_noite
    })
    // A tela inicial reaproveita a vista: a margem volta aqui, caso a versão anterior fosse sem moldura.
    val margem = (MARGEM * contexto.resources.displayMetrics.density).toInt()
    setViewPadding(android.R.id.background, margem, margem, margem, margem)
    removeAllViews(R.id.linhas)
    setViewVisibility(R.id.topo, View.GONE)
}

/** Nos widgets de um hábito só, a carta é o widget: sem moldura em volta. */
private fun RemoteViews.semMoldura() = apply {
    setInt(android.R.id.background, "setBackgroundResource", 0)
    setViewPadding(android.R.id.background, 0, 0, 0, 0)
}

/** Desenha em dp. O texto vira imagem porque a tela inicial não carrega as letras do app. */
private fun emDp(contexto: Context, l: Float, a: Float, pintar: (Canvas) -> Unit): Bitmap {
    val d = contexto.resources.displayMetrics.density
    return imagem((l * d).toInt().coerceAtLeast(1), (a * d).toInt().coerceAtLeast(1)) { it.scale(d, d); pintar(it) }
}

private fun letra(contexto: Context, fonte: Int, cor: Color) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    typeface = contexto.resources.getFont(fonte); color = cor.toArgb(); letterSpacing = -.012f
}

/** Emoji e nome juntos: o espaço que não quebra impede o emoji de ficar sozinho numa linha. */
private fun Habito.comEmoji() = if (emoji.isBlank()) nome else "$emoji\u00A0$nome"

/** Uma linha, se couber num tamanho bom de ler; senão, mais. Em último caso aperta a letra, para não cortar palavra. */
private fun nomeDe(h: Habito, p: TextPaint, largura: Float, altura: Float, maior: Float, linhas: Int): StaticLayout {
    val uma = caber(h.comEmoji(), p, largura, altura, maior, maxOf(14f, maior * .66f), 1)
    if (uma.getEllipsisCount(0) == 0) return uma
    listOf(1f, .88f).forEach { aperto ->
        p.textScaleX = aperto
        val n = caber(h.comEmoji(), p, largura, altura, maior, 12.5f, linhas)
        val inteiro = n.getEllipsisCount(n.lineCount - 1) == 0 && h.comEmoji().split(' ').all { p.measureText(it) <= largura }
        if (inteiro) return n
    }
    p.textSize = 12.5f
    val cabe = h.comEmoji().split(' ').all { p.measureText(it) <= largura }
    return caber(if (cabe) h.comEmoji() else h.nome, p, largura, altura, maior, 12.5f, linhas)
}

/** O maior tamanho em que o texto cabe sem partir palavra; no menor, corta com reticências. */
private fun caber(texto: String, p: TextPaint, largura: Float, altura: Float, maior: Float, menor: Float, linhas: Int): StaticLayout {
    var tamanho = maior
    while (true) {
        p.textSize = tamanho
        val s = StaticLayout.Builder.obtain(texto, 0, texto.length, p, largura.toInt().coerceAtLeast(1))
            .setIncludePad(false).setMaxLines(linhas).setEllipsize(TextUtils.TruncateAt.END).build()
        val inteiro = s.getEllipsisCount(s.lineCount - 1) == 0 && s.height <= altura &&
            texto.split(' ').all { p.measureText(it) <= largura }
        if (inteiro || tamanho <= menor) return s
        tamanho -= .5f
    }
}

private fun StaticLayout.em(c: Canvas, x: Float, y: Float) { c.save(); c.translate(x, y); draw(c); c.restore() }

/** As cores do que vai em cima de uma carta: na cor do hábito quando falta fazer, na do cartão quando não. */
private class Tinta(h: Habito, cores: Cores, naCor: Boolean) {
    val fundo = if (naCor) cores.habito(h.cor) else cores.cartao
    val texto = if (naCor) cores.sobreHabito else cores.texto
    val apoio = if (naCor) cores.sobreHabito else cores.apoio
    val feito = if (naCor) cores.sobreHabito else cores.habito(h.cor)
    val vazio = if (naCor) lerp(fundo, cores.sobreHabito, .17f) else cores.vazio
}

/** O quadrado de um dia. O de hoje ganha contorno. */
private fun Canvas.dia(h: Habito, dia: LocalDate, hoje: LocalDate, x: Float, y: Float, lado: Float, t: Tinta) {
    val f = h.fracao(dia, hoje)
    val canto = lado * .28f
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (f >= 1f) t.feito else lerp(t.vazio, t.feito, f * .65f)).toArgb() }
    drawRoundRect(x, y, x + lado, y + lado, canto, canto, p)
    if (dia != hoje) return
    val traco = lado * .14f
    p.style = Paint.Style.STROKE; p.strokeWidth = traco; p.color = t.texto.toArgb()
    drawRoundRect(x + traco / 2, y + traco / 2, x + lado - traco / 2, y + lado - traco / 2, canto, canto, p)
}

/** Os últimos 7 dias, com hoje no fim. */
private fun Canvas.semana(h: Habito, hoje: LocalDate, x: Float, y: Float, lado: Float, t: Tinta) =
    (0..6).forEach { dia(h, hoje.minusDays(6L - it), hoje, x + it * lado * 1.3f, y, lado, t) }

private fun larguraDaSemana(lado: Float) = lado * 8.8f

/** Uma coluna por semana, com quantas semanas couberem na área toda. */
private fun Canvas.grade(h: Habito, hoje: LocalDate, x: Float, y: Float, l: Float, a: Float, t: Tinta) {
    val semanas = (1..53).first { it == 53 || proporcaoDaGrade(it) >= l / a }
    val passo = minOf(l / (semanas - .18f), a / 6.82f)
    val primeira = primeiraSemana(hoje, semanas)
    val inicio = x + (l - passo * (semanas - .18f)) / 2
    val topo = y + (a - passo * 6.82f) / 2
    for (n in 0 until semanas * 7) {
        val dia = primeira.plusDays(n.toLong())
        if (dia <= hoje) dia(h, dia, hoje, inicio + n / 7 * passo, topo + n % 7 * passo, passo * .82f, t)
    }
}

/** O estado do dia. Quem tem meta por semana ou mês vê quanto já fez no período. */
private fun Habito.estado(hoje: LocalDate, curto: Boolean = false): String {
    val periodo = when (ritmo) { Ritmo.SEMANA -> "nesta semana"; Ritmo.MES -> "neste mês"; else -> null }
    if (periodo == null || !pendente(hoje) || registro != Registro.SIM_NAO) return diaTexto(hoje, hoje)
    return "${feitosNoPeriodo(hoje)} de $vezes" + if (curto) "" else " $periodo"
}

private fun pintarCarta(contexto: Context, c: Canvas, h: Habito, l: Float, a: Float, hoje: LocalDate, t: Tinta) {
    val nome = letra(contexto, R.font.bricolage_650, t.texto)
    val apoio = letra(contexto, R.font.bricolage_500, t.apoio)
    val x = if (l >= 180) 18f else 12f
    when (formaDe(h, l, a)) {
        Forma.LINHA -> {
            var util = l - x - JOIA - 1
            val aoLado = !h.tarefa && util >= 190
            if (aoLado) util -= larguraDaSemana(11f) + 10
            // Na carta estreita, como o widget pequeno, a semana vai embaixo do nome.
            val lado = if (!h.tarefa && !aoLado && a >= 58) minOf(9.5f, util / 8.8f) else 0f
            val semana = if (lado > 0) lado + 6 else 0f
            val y = pintarNome(c, h, nome, apoio, hoje, x, util, a - semana, if (a >= 60) 21f else 17f)
            if (lado > 0) c.semana(h, hoje, x, y + 6, lado, t)
            if (aoLado) c.semana(h, hoje, x + util + 6, (a - 11) / 2, 11f, t)
        }
        Forma.EM_PE -> {
            val base = a - JOIA - 4 // onde começa a joia
            val util = l - x - JOIA - 6
            val comGrade = !h.tarefa && base >= 100
            val n = nomeDe(h, nome, l - 2 * x, if (comGrade) 40f else base - 8, 21f, 2)
            n.em(c, x, 11f)
            if (comGrade) c.grade(h, hoje, x, 17f + n.height, l - 2 * x, base - 21 - n.height, t)
            val e = caber(h.estado(hoje, curto = true), apoio, util, 18f, 14f, 11.5f, 1)
            val lado = if (h.tarefa || comGrade) 0f else util / 8.8f
            val y = base + (JOIA - e.height - if (lado > 0) lado + 5 else 0f) / 2
            e.em(c, x, y)
            if (lado > 0) c.semana(h, hoje, x, y + e.height + 5, lado, t)
        }
        Forma.COM_GRADE -> {
            pintarNome(c, h, nome, apoio, hoje, x, l - x - JOIA_ALTA - 8, JOIA_ALTA + 6, 22f)
            c.grade(h, hoje, x, JOIA_ALTA + 8, l - 2 * x, a - JOIA_ALTA - 8 - 14, t)
        }
        Forma.TAREFA -> pintarNome(c, h, nome, apoio, hoje, x, l - x - 104, a, 27f)
    }
}

/** Nome e, se couber, o estado, centrados na altura. Devolve onde terminou. */
private fun pintarNome(
    c: Canvas, h: Habito, nome: TextPaint, apoio: TextPaint, hoje: LocalDate, x: Float, l: Float, a: Float, maior: Float,
): Float {
    val livre = a - 12
    val n = nomeDe(h, nome, l, livre, maior, (livre / 16).toInt().coerceIn(1, if (a >= 100) 2 else 3))
    val e = if (n.height + 17 <= livre) caber(h.estado(hoje, curto = l < 120), apoio, l, 22f, maxOf(14f, maior * .56f), 11.5f, 1) else null
    val y = (a - n.height - (e?.height ?: 0)) / 2
    n.em(c, x, y); e?.em(c, x, y + n.height)
    return y + n.height + (e?.height ?: 0)
}

private fun carta(contexto: Context, h: Habito, l: Float, a: Float, hoje: LocalDate, cores: Cores): RemoteViews {
    val falta = h.pendente(hoje)
    val t = Tinta(h, cores, falta)
    val forma = formaDe(h, l, a)
    return RemoteViews(contexto.packageName, forma.layout).apply {
        fundo(t.fundo, cores, falta)
        setImageViewBitmap(R.id.conteudo, emDp(contexto, l, a) { pintarCarta(contexto, it, h, l, a, hoje, t) })
        setContentDescription(R.id.conteudo, "${h.nome}: ${h.estado(hoje)}")
        setImageViewBitmap(R.id.marcar, emDp(contexto, forma.joia, forma.joia) { pintarJoia(it, h, hoje, hoje, forma.joia, cores, naCarta = falta) })
        setContentDescription(R.id.marcar, if (h.tipo == Tipo.LARGAR) "Registrar recaída: ${h.nome}" else "Marcar ${h.nome}")
        setOnClickPendingIntent(R.id.marcar, tocar(contexto, h))
    }
}

/** Pinta a carta e põe a luz por cima. A luz só afasta o fundo da cor da letra: nunca tira contraste. */
private fun RemoteViews.fundo(cor: Color, cores: Cores, acesa: Boolean) {
    setInt(R.id.carta, "setColorFilter", cor.toArgb())
    setImageViewResource(R.id.luz, if (!acesa) R.drawable.luz_apagada else if (cores.escuro) R.drawable.luz_noite else R.drawable.luz_dia)
}

/** Uma fileira de cartas do mesmo tamanho. A [baixa] tem altura fixa; as outras dividem o que sobrar. */
private fun RemoteViews.fileira(contexto: Context, baixa: Boolean, cartas: List<RemoteViews>) {
    val f = RemoteViews(contexto.packageName, if (baixa) R.layout.widget_fileira_baixa else R.layout.widget_fileira)
    cartas.forEach { f.addView(R.id.fileira, it) }
    addView(R.id.linhas, f)
}

private fun RemoteViews.aviso(contexto: Context, titulo: String, texto: String, l: Float, a: Float, cores: Cores) {
    val carta = RemoteViews(contexto.packageName, R.layout.widget_linha)
    val noite = coresDe(TemaApp.ESCURO, true) // no latão, letra escura em qualquer tema
    carta.fundo(cores.latao, noite, acesa = true)
    carta.setImageViewBitmap(R.id.conteudo, emDp(contexto, l, a) {
        val x = if (l >= 180) 18f else 13f
        val joia = if (l >= LARGO) minOf(a - 16, 96f) else 0f
        if (joia > 0) { it.save(); it.translate(l - joia - 12, (a - joia) / 2); pintarJoia(it, cores.latao, noite, joia, 8f, 0f, naCarta = true); it.restore() }
        val util = l - 2 * x - joia
        val s = caber(texto, letra(contexto, R.font.bricolage_500, cores.sobreLatao), util, 20f, 15f, 12f, 1)
        val t = caber(titulo, letra(contexto, R.font.bricolage_800, cores.sobreLatao), util, a - s.height - 12, 26f, 14f, 2)
        val y = (a - t.height - 2 - s.height) / 2
        t.em(it, x, y); s.em(it, x, y + t.height + 2)
    })
    carta.setContentDescription(R.id.conteudo, "$titulo. $texto")
    carta.setViewVisibility(R.id.marcar, View.GONE)
    fileira(contexto, false, listOf(carta))
}

fun vistaDeUm(contexto: Context, widget: Int, largura: Int, altura: Int): RemoteViews {
    val cores = coresDe(contexto)
    val v = moldura(contexto, cores).semMoldura()
    val l = largura.coerceAtLeast(80).toFloat()
    val a = altura.coerceAtLeast(40).toFloat()
    val h = Repositorio.habitos.value.ativos().find { it.id == Ajustes.habitoDoWidget(widget) }
    if (h == null) {
        v.aviso(contexto, "Escolha um hábito", "Toque aqui", l, a, cores)
        val escolher = Intent(contexto, EscolherHabitoActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(contexto, widget, escolher, FIXO))
        return v
    }
    v.setOnClickPendingIntent(android.R.id.background, abrirApp(contexto))
    v.fileira(contexto, false, listOf(carta(contexto, h, l, a, LocalDate.now(), cores)))
    return v
}

/** O que cabe no widget de vários: as fileiras do que falta fazer, e embaixo as do resto. */
class Arrumacao(val faltam: List<List<Habito>>, val resto: List<List<Habito>>, val escondidos: Int)

fun arrumar(habitos: List<Habito>, hoje: LocalDate, l: Float, a: Float): Arrumacao {
    val (faltam, resto) = habitos.partition { it.pendente(hoje) }
    val cabem = ((a + VAO) / (BAIXA + VAO)).toInt().coerceAtLeast(1)
    val colunas = if (l >= LARGO) 2 else 1
    // Uma carta por fileira enquanto couber, guardando uma fileira para o que já foi feito.
    val folgado = faltam.size + (if (resto.isEmpty()) 0 else 1) <= cabem
    val cartas = faltam.chunked(if (folgado) 1 else colunas).take(cabem)
    val feitos = resto.chunked(colunas).take(cabem - cartas.size)
    return Arrumacao(cartas, feitos, habitos.size - (cartas + feitos).sumOf { it.size })
}

fun vistaDeVarios(contexto: Context, largura: Int, altura: Int): RemoteViews {
    val cores = coresDe(contexto)
    val v = moldura(contexto, cores)
    val hoje = LocalDate.now()
    val habitos = Repositorio.habitos.value.noPainel(hoje)
    v.setOnClickPendingIntent(android.R.id.background, abrirApp(contexto))
    if (habitos.isEmpty()) {
        v.semMoldura().aviso(contexto, "Nenhum hábito", "Crie o primeiro no app", largura.toFloat(), altura.toFloat(), cores)
        return v
    }
    // Muito baixo, a moldura sai para a joia continuar com a área de toque inteira.
    val margem = if (altura >= BAIXA + 2 * MARGEM) MARGEM else 0
    if (margem == 0) v.semMoldura()
    val l = (largura - 2 * margem).coerceAtLeast(80).toFloat()
    var a = (altura - 2 * margem).coerceAtLeast(40).toFloat()
    val comTopo = a >= TOPO + BAIXA
    if (comTopo) a -= TOPO
    val tudo = arrumar(habitos, hoje, l, a)
    if (comTopo) v.topo(contexto, habitos, tudo.escondidos, hoje, l, cores)

    // Com cartas em cima, o que já foi feito fica baixo; sem elas, ocupa o widget todo.
    val baixas = if (tudo.faltam.isEmpty()) 0 else tudo.resto.size
    val altas = tudo.faltam.size + tudo.resto.size - baixas
    val alta = (a - baixas * (BAIXA + VAO) - (altas - 1) * VAO) / altas
    fun por(fileiras: List<List<Habito>>, baixa: Boolean) = fileiras.forEach { f ->
        val cada = (l - (f.size - 1) * VAO) / f.size
        v.fileira(contexto, baixa, f.map { carta(contexto, it, cada, if (baixa) BAIXA else alta, hoje, cores) })
    }
    por(tudo.faltam, false)
    por(tudo.resto, baixas > 0)
    return v
}

/** Quanto falta e, à direita, um losango por hábito, aceso se feito. Se nem todos couberam, diz quantos ficaram de fora. */
private fun RemoteViews.topo(contexto: Context, habitos: List<Habito>, escondidos: Int, hoje: LocalDate, l: Float, cores: Cores) {
    val n = habitos.count { it.pendente(hoje) }
    val titulo = if (n == 0) "Tudo feito" else if (n == 1) "Falta 1" else "Faltam $n"
    val mais = if (escondidos > 0) "mais $escondidos no app" else ""
    setViewVisibility(R.id.topo, View.VISIBLE)
    setContentDescription(R.id.topo, listOf(titulo, mais).filter { it.isNotEmpty() }.joinToString(", "))
    setImageViewBitmap(R.id.topo, emDp(contexto, l, TOPO) { c ->
        val x = 12f
        val t = letra(contexto, R.font.bricolage_800, if (n == 0) cores.acao else cores.texto).apply { textSize = 22f; letterSpacing = -.03f }
        c.drawText(titulo, x, 23f, t)
        val livre = l - 2 * x - t.measureText(titulo) - 12
        val m = letra(contexto, R.font.bricolage_500, cores.apoio).apply { textSize = 14f }
        if (mais.isNotEmpty()) {
            if (m.measureText(mais) <= livre) c.drawText(mais, l - x - m.measureText(mais), 22f, m)
        } else if (habitos.size > 1 && habitos.size * 15f <= livre) habitos.forEachIndexed { i, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cores.habito(h.cor).toArgb(); strokeWidth = 1.6f }
            val r = if (h.feitoEm(hoje, hoje)) 4.4f else 3.6f.also { p.style = Paint.Style.STROKE }
            c.save(); c.translate(l - x - (habitos.size - i) * 15f + 8, 15.5f); c.rotate(45f)
            c.drawRoundRect(-r, -r, r, r, 1.4f, 1.4f, p)
            c.restore()
        }
    })
}

/** Aberta ao pôr um widget de um hábito só na tela inicial. */
class EscolherHabitoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val resposta = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        setResult(RESULT_CANCELED, resposta)
        // Esta tela é aberta pelo Android, mas outro app também consegue chamar: só vale para um widget nosso.
        if (AppWidgetManager.getInstance(this).getAppWidgetInfo(widget)?.provider?.packageName != packageName) return finish()
        setContent {
            Moldura {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Topo({ finish() })
                    Column(Modifier.padding(20.dp)) {
                        Titulo("Qual hábito?")
                        Spacer(Modifier.height(20.dp))
                        val ativos = Repositorio.habitos.value.ativos()
                        if (ativos.isEmpty()) Text("Crie um hábito no app primeiro.", style = Letra.corpo)
                        ativos.forEach { h ->
                            Cartao(Cor.atual.habito(h.cor), Modifier.padding(bottom = 10.dp).clickable {
                                Ajustes.ligarWidget(widget, h.id)
                                desenhar(this@EscolherHabitoActivity, AppWidgetManager.getInstance(this@EscolherHabitoActivity), widget)
                                setResult(RESULT_OK, resposta)
                                finish()
                            }) { Text("${h.emoji} ${h.nome}", style = Letra.nome) }
                        }
                    }
                }
            }
        }
    }
}
