package com.gabrielneto.cadence

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDate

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

fun imagem(largura: Int, altura: Int, pintar: (Canvas) -> Unit): Bitmap =
    Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888).also { pintar(Canvas(it)) }
