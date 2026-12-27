package com.gabrielneto.cadence

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDate
import kotlin.math.roundToInt

// Desenhos usados na tela, nos widgets e na imagem compartilhada.

private const val VAO = 0.18f

/** Largura dividida pela altura de uma grade com tantas semanas. */
fun proporcaoDaGrade(semanas: Int) = (semanas + VAO * (semanas - 1)) / (7 + VAO * 6)

/** Uma coluna por semana, de segunda a domingo. Só desenha os dias entre [de] e [ate]. */
fun pintarGrade(
    c: Canvas, h: Habito, hoje: LocalDate, primeira: LocalDate, semanas: Int, largura: Float, cores: Cores,
    de: LocalDate = primeira, ate: LocalDate = hoje,
) {
    val lado = largura / (semanas + VAO * (semanas - 1))
    val passo = lado * (1 + VAO)
    val canto = lado * .1f
    val cheio = cores.habito(h.cor)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    for (s in 0 until semanas) for (d in 0..6) {
        val dia = primeira.plusDays(s * 7L + d)
        if (dia < de || dia > ate) continue
        val x = s * passo
        val y = d * passo
        val f = h.fracao(dia, hoje)
        p.style = Paint.Style.FILL
        p.color = (if (f >= 1f) cheio else lerp(cores.vazio, cheio, f * .65f)).toArgb()
        c.drawRoundRect(x, y, x + lado, y + lado, canto, canto, p)
        if (dia == hoje) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = lado * .13f
            p.color = cores.texto.toArgb()
            c.drawRoundRect(x, y, x + lado, y + lado, canto, canto, p)
        }
    }
}

fun primeiraSemana(hoje: LocalDate, semanas: Int): LocalDate = segunda(hoje).minusWeeks(semanas - 1L)

/** O losango de marcar: enche de baixo para cima e fecha com o visto. */
fun pintarLosango(c: Canvas, h: Habito, dia: LocalDate, hoje: LocalDate, lado: Float, cores: Cores, cheio: Float, sinal: Boolean = true, traco: Float = .035f) {
    val feito = h.feitoEm(dia, hoje)
    val cor = cores.habito(h.cor).toArgb()
    val m = lado / 2
    fun losango(r: Float) = Path().apply { moveTo(m, m - r); lineTo(m + r, m); lineTo(m, m + r); lineTo(m - r, m); close() }
    val r = lado * (if (sinal) .40f else .42f)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cor }
    if (cheio > 0f) {
        c.save()
        c.clipRect(0f, m + r - 2 * r * cheio, lado, lado)
        c.drawPath(losango(r), p)
        c.restore()
    }
    p.style = Paint.Style.STROKE
    p.strokeWidth = lado * traco
    c.drawPath(losango(r), p)
    if (!sinal) return
    if (feito) c.drawPath(losango(lado * .47f), p.apply { strokeWidth = lado * .02f })
    p.strokeWidth = lado * .055f
    p.strokeCap = Paint.Cap.ROUND
    p.strokeJoin = Paint.Join.ROUND
    val a = lado * .12f
    when {
        feito -> {
            p.color = cores.sobreHabito.toArgb()
            c.drawPath(Path().apply { moveTo(m - a, m); lineTo(m - a * .2f, m + a * .8f); lineTo(m + a * 1.1f, m - a * .7f) }, p)
        }
        h.tipo == Tipo.LARGAR -> { c.drawLine(m - a, m - a, m + a, m + a, p); c.drawLine(m + a, m - a, m - a, m + a, p) }
        h.registro != Registro.SIM_NAO -> {
            // Metade de cada cor: o sinal aparece tanto sobre o cheio quanto sobre o vazio.
            val nivel = m + r - 2 * r * cheio
            fun mais(topo: Float, base: Float, tinta: Int) {
                c.save(); c.clipRect(0f, topo, lado, base); p.color = tinta
                c.drawLine(m - a, m, m + a, m, p); c.drawLine(m, m - a, m, m + a, p)
                c.restore()
            }
            mais(0f, nivel, cor)
            mais(nivel, lado, cores.sobreHabito.toArgb())
        }
    }
}

private val FORA = listOf(50f to 3f, 73.5f to 26.5f, 97f to 50f, 73.5f to 73.5f, 50f to 97f, 26.5f to 73.5f, 3f to 50f, 26.5f to 26.5f)
private val DENTRO = listOf(50f to 27f, 61.5f to 38.5f, 73f to 50f, 61.5f to 61.5f, 50f to 73f, 38.5f to 61.5f, 27f to 50f, 38.5f to 38.5f)
/** Quanto da cor do hábito fica em cada faceta; o resto é luz. */
private val LUZ = listOf(.92f, .76f, .58f, .64f, .80f, .96f, .70f, .84f)

/** Quantas das 8 facetas acendem. Meta começada acende ao menos uma, e só a meta completa acende todas. */
fun facetas(fracao: Float) = if (fracao <= 0f) 0 else if (fracao >= 1f) 8 else (fracao * 8).roundToInt().coerceIn(1, 7)

/**
 * A joia de marcar: 8 facetas que acendem em volta e a mesa no centro, com o visto.
 * [acesas] vai de 0 a 8 e aceita meio caminho; [fecho] vai de 0 a 1 e acende a mesa e desenha o visto.
 * [naCarta] é para quando o fundo já é da cor do hábito.
 */
fun pintarJoia(c: Canvas, cor: Color, cores: Cores, lado: Float, acesas: Float, fecho: Float, naCarta: Boolean = false, recaida: Boolean = false) {
    val k = lado / 100
    val branco = Color.White
    val apagada = if (naCarta) cores.sobreHabito.copy(alpha = .14f) else lerp(cores.cartao, cor, .13f)
    val linha = if (naCarta) cores.sobreHabito else lerp(cores.cartao, cor, .6f)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun forma(vararg q: Pair<Float, Float>) = Path().apply {
        moveTo(q[0].first * k, q[0].second * k); q.drop(1).forEach { lineTo(it.first * k, it.second * k) }; close()
    }
    fun parte(f: Path, acesa: Color, quanto: Float) {
        p.style = Paint.Style.FILL
        p.color = apagada.toArgb(); c.drawPath(f, p)
        if (quanto > 0f) { p.color = acesa.copy(alpha = quanto.coerceAtMost(1f)).toArgb(); c.drawPath(f, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f * k; p.color = linha.toArgb(); c.drawPath(f, p)
    }
    for (i in 0..7) {
        val j = (i + 1) % 8
        parte(forma(FORA[i], FORA[j], DENTRO[j], DENTRO[i]), if (naCarta) lerp(cor, branco, LUZ[i]) else lerp(branco, cor, LUZ[i]), acesas - i)
    }
    parte(forma(DENTRO[0], DENTRO[2], DENTRO[4], DENTRO[6]), if (naCarta) branco else cor, fecho)
    p.style = Paint.Style.STROKE; p.strokeWidth = 5.5f * k; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
    if (recaida) {
        p.color = (if (naCarta) cores.sobreHabito else cor).toArgb()
        c.drawLine(43f * k, 43f * k, 57f * k, 57f * k, p); c.drawLine(57f * k, 43f * k, 43f * k, 57f * k, p)
    } else if (fecho > 0f) {
        p.color = (if (naCarta) Color(0xFF001624) else cores.sobreHabito).toArgb()
        val inteiro = Path().apply { moveTo(41f * k, 50.5f * k); lineTo(47.5f * k, 57f * k); lineTo(60f * k, 44f * k) }
        val medida = PathMeasure(inteiro, false)
        c.drawPath(Path().also { medida.getSegment(0f, medida.length * fecho, it, true) }, p)
    }
}

/** A joia parada de um dia, para widgets e telas sem animação. */
fun pintarJoia(c: Canvas, h: Habito, dia: LocalDate, hoje: LocalDate, lado: Float, cores: Cores, naCarta: Boolean = false) {
    val feito = h.feitoEm(dia, hoje)
    pintarJoia(
        c, cores.habito(h.cor), cores, lado, if (feito) 8f else facetas(h.fracao(dia, hoje)).toFloat(), if (feito) 1f else 0f,
        naCarta, recaida = h.tipo == Tipo.LARGAR && !feito,
    )
}

fun imagem(largura: Int, altura: Int, pintar: (Canvas) -> Unit): Bitmap =
    Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).also { pintar(Canvas(it)) }
