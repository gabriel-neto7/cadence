package com.gabrielneto.cadence

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.time.LocalDate

fun imagemDoProgresso(contexto: Context, h: Habito, hoje: LocalDate): Bitmap {
    val cores = coresDe(contexto)
    val l = 1080
    val margem = 80f
    val semanas = 26
    val larguraGrade = l - 2 * margem
    val a = (470 + larguraGrade / proporcaoDaGrade(semanas) + 90).toInt()
    return imagem(l, a) { c ->
        c.drawColor(cores.fundo.toArgb())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cores.raio.toArgb() }
        val raio = RectF(l * .8f - 1600, a * .5f - 1600, l * .8f + 1600, a * .5f + 1600)
        for (g in 0 until 40) c.drawArc(raio, g * 9f, 4f, true, p)
        p.style = Paint.Style.STROKE
        p.color = cores.latao.toArgb()
        p.strokeWidth = 6f
        c.drawRect(30f, 30f, l - 30f, a - 30f, p)
        p.strokeWidth = 2f
        c.drawRect(42f, 42f, l - 42f, a - 42f, p)

        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(contexto, R.font.limelight)
            textSize = 84f
            color = cores.texto.toArgb()
        }
        val titulo = TextUtils.ellipsize(h.nome, t, larguraGrade, TextUtils.TruncateAt.END).toString()
        c.drawText(titulo, margem, 180f, t)
        val s = h.sequencia(hoje)
        t.textSize = 64f
        t.color = cores.habito(h.cor).toArgb()
        c.drawText("${s.atual} ${s.unidade}", margem, 300f, t)
        t.typeface = ResourcesCompat.getFont(contexto, R.font.josefin_600)
        t.textSize = 38f
        t.color = cores.apoio.toArgb()
        c.drawText("Melhor sequência: ${s.melhor}.  Constância: ${h.constancia(hoje)}%", margem, 370f, t)
        c.translate(margem, 440f)
        pintarGrade(c, h, hoje, primeiraSemana(hoje, semanas), semanas, larguraGrade, cores)
    }
}

fun compartilhar(contexto: Context, h: Habito, hoje: LocalDate) {
    val arquivo = File(contexto.cacheDir, "imagens").apply { mkdirs() }.resolve("progresso.png")
    arquivo.outputStream().use { imagemDoProgresso(contexto, h, hoje).compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", arquivo)
    val envio = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    envio.clipData = ClipData.newRawUri(null, uri)
    contexto.startActivity(Intent.createChooser(envio, "Compartilhar progresso"))
}
