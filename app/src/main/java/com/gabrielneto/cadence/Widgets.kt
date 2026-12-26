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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Pequeno: um hábito e a semana. Médio: um hábito e a grade. Vários: uma linha por hábito, ou um cartão com a grade se sobrar altura. */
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
        else vistaDeUm(contexto, id, tipo == WidgetMedio::class.java.name, largura, altura),
    )
}

private fun tocar(contexto: Context, h: Habito) = PendingIntent.getBroadcast(
    contexto, h.id, Intent(contexto, LembreteReceiver::class.java).setAction(ACAO_TOCAR).putExtra("id", h.id), FIXO,
)

// Iguais aos números de widget.xml e das duas linhas.
private const val MARGEM = 12
private const val TOPO = 26
private const val MARCAR = 48f

private fun moldura(contexto: Context, cores: Cores) = RemoteViews(contexto.packageName, R.layout.widget).apply {
    setInt(android.R.id.background, "setBackgroundResource", when {
        !cores.escuro -> R.drawable.moldura_clara
        cores.fundo == Color.Black -> R.drawable.moldura_preta
        else -> R.drawable.moldura_noite
    })
    removeAllViews(R.id.linhas)
    setViewVisibility(R.id.topo, View.GONE)
}

/** Desenha em dp. O texto vira imagem porque a tela inicial não carrega as letras do app. */
private fun emDp(contexto: Context, l: Float, a: Float, pintar: (Canvas) -> Unit): Bitmap {
    val d = contexto.resources.displayMetrics.density
    return imagem((l * d).toInt().coerceAtLeast(1), (a * d).toInt().coerceAtLeast(1)) { it.scale(d, d); pintar(it) }
}

private fun letra(contexto: Context, fonte: Int, cor: Color) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    typeface = contexto.resources.getFont(fonte); color = cor.toArgb()
}

/** Emoji e nome juntos: o espaço que não quebra impede o emoji de ficar sozinho numa linha. */
private fun Habito.comEmoji() = if (emoji.isBlank()) nome else "$emoji\u00A0$nome"

/** Uma linha, se couber num tamanho bom de ler; senão, duas. */
private fun nomeDe(h: Habito, p: TextPaint, largura: Float, altura: Float, maior: Float, menor: Float, linhas: Int): StaticLayout {
    val uma = caber(h.comEmoji(), p, largura, altura, maior, 14f, 1)
    if (linhas == 1 || uma.getEllipsisCount(0) == 0) return uma
    p.textSize = menor
    val cabe = h.comEmoji().split(' ').all { p.measureText(it) <= largura }
    return caber(if (cabe) h.comEmoji() else h.nome, p, largura, altura, maior, menor, linhas)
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

private fun Canvas.dias(h: Habito, hoje: LocalDate, atras: IntRange, x: Float, y: Float, lado: Float, cores: Cores) {
    atras.reversed().forEachIndexed { i, n ->
        save(); translate(x + i * lado, y)
        val dia = hoje.minusDays(n.toLong())
        pintarLosango(this, h, dia, hoje, lado, cores, h.fracao(dia, hoje), sinal = false, traco = .075f)
        restore()
    }
}

/** Um hábito em pouca altura: nome e semana. Com largura, a semana fica ao lado; sem ela, embaixo. */
private fun pintarLinha(contexto: Context, c: Canvas, h: Habito, l: Float, a: Float, hoje: LocalDate, cores: Cores) {
    val util = l - MARCAR - 6
    val nome = letra(contexto, R.font.newsreader_650, cores.texto)
    if (util >= 180) {
        val lado = 17f
        c.dias(h, hoje, 1..6, util - 6 * lado, (a - lado) / 2, lado, cores)
        val espaco = util - 6 * lado - 8
        val n = nomeDe(h, nome, espaco, a, 17f, 14f, if (a >= 38) 2 else 1)
        val e = if (n.lineCount == 1 && a >= 40)
            caber(h.diaTexto(hoje, hoje), letra(contexto, R.font.serif_400, cores.apoio), espaco, 18f, 13.5f, 12f, 1) else null
        val y = (a - n.height - (e?.height ?: 0)) / 2
        n.em(c, 0f, y); e?.em(c, 0f, y + n.height)
    } else {
        val lado = (util / 7).coerceAtMost(14f)
        val n = nomeDe(h, nome, util, a - lado - 5, 22f, 12.5f, 2)
        val y = (a - n.height - 3 - lado) / 2
        n.em(c, 0f, y)
        c.dias(h, hoje, 0..6, 0f, y + n.height + 3, lado, cores)
    }
}

/** Um hábito com altura de sobra: nome, estado e quantas semanas couberem na largura toda. */
private fun pintarCartao(contexto: Context, c: Canvas, h: Habito, l: Float, a: Float, hoje: LocalDate, cores: Cores) {
    val util = l - MARCAR - 6
    val n = nomeDe(h, letra(contexto, R.font.newsreader_650, cores.texto), util, 26f, 19f, 14f, 1)
    val e = caber(h.diaTexto(hoje, hoje), letra(contexto, R.font.serif_400, cores.apoio), util, 19f, 14f, 12f, 1)
    val y = (MARCAR - n.height - e.height) / 2
    n.em(c, 0f, y); e.em(c, 0f, y + n.height)
    val alto = a - MARCAR - 4
    val larga = l - 4 // folga para o contorno do dia de hoje
    val semanas = (1..53).first { it == 53 || proporcaoDaGrade(it) >= larga / alto }
    c.save(); c.translate(2f, MARCAR + 4 + (alto - larga / proporcaoDaGrade(semanas)) / 2)
    pintarGrade(c, h, hoje, primeiraSemana(hoje, semanas), semanas, larga, cores)
    c.restore()
}

/** Abaixo desta altura a grade ficaria miúda demais. */
private const val CARTAO = 84f

private fun RemoteViews.habito(contexto: Context, h: Habito, l: Float, a: Float, hoje: LocalDate, cores: Cores, cartao: Boolean) {
    val linha = RemoteViews(contexto.packageName, if (cartao) R.layout.widget_cartao else R.layout.widget_linha)
    linha.setImageViewBitmap(R.id.conteudo, emDp(contexto, l, a) {
        if (cartao) pintarCartao(contexto, it, h, l, a, hoje, cores) else pintarLinha(contexto, it, h, l, a, hoje, cores)
    })
    linha.setContentDescription(R.id.conteudo, "${h.nome}: ${h.diaTexto(hoje, hoje)}")
    linha.setImageViewBitmap(R.id.marcar, imagem(150, 150) { pintarLosango(it, h, hoje, hoje, 150f, cores, h.fracao(hoje, hoje)) })
    linha.setContentDescription(R.id.marcar, "Marcar ${h.nome}")
    linha.setOnClickPendingIntent(R.id.marcar, tocar(contexto, h))
    addView(R.id.linhas, linha)
}

private fun RemoteViews.aviso(contexto: Context, titulo: String, texto: String, l: Float, a: Float, cores: Cores) {
    val linha = RemoteViews(contexto.packageName, R.layout.widget_linha)
    linha.setImageViewBitmap(R.id.conteudo, emDp(contexto, l, a) {
        val t = caber(titulo, letra(contexto, R.font.limelight, cores.acao), l, a / 2, 18f, 12f, 1)
        val s = caber(texto, letra(contexto, R.font.serif_400, cores.texto), l, a - t.height - 3, 15f, 11.5f, 1)
        val y = (a - t.height - 3 - s.height) / 2
        t.em(it, 0f, y); s.em(it, 0f, y + t.height + 3)
    })
    linha.setContentDescription(R.id.conteudo, "$titulo. $texto")
    linha.setViewVisibility(R.id.marcar, View.GONE)
    addView(R.id.linhas, linha)
}

fun vistaDeUm(contexto: Context, widget: Int, comGrade: Boolean, largura: Int, altura: Int): RemoteViews {
    val cores = coresDe(contexto)
    val v = moldura(contexto, cores)
    val l = (largura - 2 * MARGEM).coerceAtLeast(60).toFloat()
    val a = (altura - 2 * MARGEM).coerceAtLeast(30).toFloat()
    val h = Repositorio.habitos.value.ativos().find { it.id == Ajustes.habitoDoWidget(widget) }
    if (h == null) {
        v.aviso(contexto, "Cadence", "Escolha um hábito", l, a, cores)
        val escolher = Intent(contexto, EscolherHabitoActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(contexto, widget, escolher, FIXO))
        return v
    }
    v.setOnClickPendingIntent(android.R.id.background, abrirApp(contexto))
    v.habito(contexto, h, l, a, LocalDate.now(), cores, cartao = comGrade && a >= CARTAO && !h.tarefa)
    return v
}

fun vistaDeVarios(contexto: Context, largura: Int, altura: Int): RemoteViews {
    val cores = coresDe(contexto)
    val v = moldura(contexto, cores)
    val hoje = LocalDate.now()
    val habitos = Repositorio.habitos.value.noPainel(hoje)
    val l = (largura - 2 * MARGEM).coerceAtLeast(60).toFloat()
    var a = (altura - 2 * MARGEM).coerceAtLeast(30).toFloat()
    v.setOnClickPendingIntent(android.R.id.background, abrirApp(contexto))
    if (habitos.isEmpty()) {
        v.aviso(contexto, "Cadence", "Crie um hábito no app", l, a, cores)
        return v
    }
    if (a >= 110) {
        a -= TOPO
        val feitos = habitos.count { it.feitoEm(hoje, hoje) }
        val placar = "$feitos de ${habitos.size}"
        v.setViewVisibility(R.id.topo, View.VISIBLE)
        v.setImageViewBitmap(R.id.topo, emDp(contexto, l, TOPO.toFloat()) { c ->
            val p = letra(contexto, R.font.limelight, cores.acao).apply { textSize = 18f }
            c.drawText("Hoje", 0f, 17f, p)
            val n = letra(contexto, R.font.josefin_700, cores.texto).apply { textSize = 15f }
            c.drawText(placar, l - n.measureText(placar), 16f, n)
        })
        v.setContentDescription(R.id.topo, "Hoje, $placar feitos")
    }
    val mostrar = habitos.take((a / 40).toInt().coerceIn(1, 10))
    val cada = a / mostrar.size
    mostrar.forEach { v.habito(contexto, it, l, cada, hoje, cores, cartao = cada >= CARTAO && !it.tarefa) }
    return v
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
