package com.gabrielneto.cadence

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Regras dos widgets, conferidas na vista pronta, como a tela inicial a recebe. As fotos saem em app/build/telas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w393dp-h852dp-xxhdpi")
class WidgetsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val hoje = LocalDate.now()
    private val densidade get() = app.resources.displayMetrics.density
    private val feito = mapOf(hoje to 1.0)
    /** Do pequeno ao de tela quase cheia, com os do Redmi no meio. */
    private val tamanhos = listOf(110 to 48, 131 to 66, 131 to 147, 291 to 66, 291 to 147, 291 to 228, 380 to 700)

    @Before fun preparar() { Ajustes.mudarTema(TemaApp.ESCURO); por() }

    private fun por(vararg h: Habito) = Repositorio.mudar { h.toList() }
    private fun dias(n: Int) = (1L..170L).filter { (it * it * n + it) % 11 < 7 }.associate { hoje.minusDays(it) to 2.0 }
    private fun muitos(n: Int) = Array(n) { Habito(it + 1, "Hábito com nome comprido ${it + 1}", emoji = "📚", cor = it, valores = if (it % 3 == 0) feito else emptyMap()) }

    private fun montar(v: RemoteViews, l: Int, a: Int): View = v.apply(app, FrameLayout(app)).apply {
        fun px(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * densidade).toInt(), View.MeasureSpec.EXACTLY)
        measure(px(l), px(a)); layout(0, 0, measuredWidth, measuredHeight)
    }
    private fun varios(l: Int, a: Int) = montar(vistaDeVarios(app, l, a), l, a)
    private fun um(id: Int, l: Int, a: Int): View { Ajustes.ligarWidget(70, id); return montar(vistaDeUm(app, 70, l, a), l, a) }

    private fun imagens(v: View): List<ImageView> = when (v) {
        is ImageView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { imagens(v.getChildAt(it)) }
        else -> emptyList()
    }.filter { it.visibility == View.VISIBLE }
    private fun joias(v: View) = imagens(v).filter { it.id == R.id.marcar }
    private fun titulo(v: View) = imagens(v).first { it.id == R.id.topo }.contentDescription.toString()

    @Test fun `no widget de varios o que falta vem antes do que foi feito`() {
        por(Habito(1, "Feito", valores = feito), Habito(2, "Falta um"), Habito(3, "Também feito", valores = feito), Habito(4, "Falta outro"))
        assertEquals(listOf("Marcar Falta um", "Marcar Falta outro", "Marcar Feito", "Marcar Também feito"), joias(varios(291, 228)).map { it.contentDescription })
        assertEquals("Faltam 2", titulo(varios(291, 228)))
    }

    @Test fun `habito de largar nunca aparece como pendente no widget`() {
        // Um limpo e um com recaída hoje: nenhum dos dois é coisa a fazer.
        val limpo = Habito(1, "Sem refrigerante", tipo = Tipo.LARGAR, criadoEm = hoje.minusDays(9))
        por(limpo, limpo.copy(id = 2, nome = "Sem cigarro", valores = feito), Habito(3, "Ler"))
        val tudo = arrumar(Repositorio.habitos.value, hoje, 279f, 182f)
        assertEquals(listOf(3), tudo.faltam.flatten().map { it.id })
        assertEquals("Falta 1", titulo(varios(291, 228)))
        assertEquals("Marcar Ler", joias(varios(291, 228)).first().contentDescription)
        por(limpo)
        assertEquals("Tudo feito", titulo(varios(291, 228)))
        // O fundo é o do cartão, não a cor do hábito.
        val v = um(1, 131, 66)
        val foto = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        val cartao = coresDe(TemaApp.ESCURO, true).cartao
        assertEquals(cartao.blue, android.graphics.Color.blue(foto.getPixel(v.width / 2, (3 * densidade).toInt())) / 255f, .05f)
    }

    @Test fun `area de marcar tem ao menos 48dp em todo tamanho`() {
        por(*muitos(10))
        val minimo = (48 * densidade).toInt()
        tamanhos.forEach { (l, a) ->
            val vistas = listOf(um(2, l, a), varios(l, a))
            vistas.forEach { v ->
                assertTrue("$l x $a sem joia", joias(v).isNotEmpty())
                joias(v).forEach { assertTrue("$l x $a: ${it.width} x ${it.height}", it.width >= minimo && it.height >= minimo) }
            }
        }
    }

    /** O Android recusa o widget que passa de 1,5 tela em imagens. Aqui o teto é uma tela. */
    @Test fun `imagens do widget cabem na memoria permitida`() {
        por(*muitos(30))
        val tela = app.resources.displayMetrics.run { widthPixels * heightPixels * 4 }
        tamanhos.forEach { (l, a) ->
            val total = imagens(varios(l, a)).mapNotNull { (it.drawable as? BitmapDrawable)?.bitmap?.allocationByteCount }.sum()
            assertTrue("$l x $a usa $total de $tela", total in 1..tela)
        }
    }

    @Test fun `sem habito o widget avisa e nao quebra`() {
        tamanhos.forEach { (l, a) ->
            listOf(varios(l, a) to "Nenhum hábito", um(99, l, a) to "Escolha um hábito").forEach { (v, texto) ->
                assertTrue(joias(v).isEmpty())
                assertTrue(imagens(v).any { it.contentDescription?.startsWith(texto) == true })
            }
        }
    }

    @Test fun `a moldura volta quando o widget vazio ganha habitos`() {
        val v = varios(291, 228) as ViewGroup // vazio, sem margem
        assertEquals(0, v.paddingTop)
        por(Habito(1, "Ler"))
        vistaDeVarios(app, 291, 228).reapply(app, v) // a tela inicial reaproveita a mesma vista
        assertEquals((6 * densidade).toInt(), v.paddingTop)
    }

    @Test fun `habito que nao cabe no widget e avisado`() {
        por(*muitos(10))
        assertEquals("Faltam 6, mais 4 no app", titulo(varios(291, 228)))
        assertEquals(6, joias(varios(291, 228)).size)
        assertEquals(2, joias(varios(131, 147)).size) // o estreito do Redmi mostra dois, por 1dp
    }

    @Test fun `fotos dos widgets em cada estado`() {
        fun gravar(nome: String, v: View) = File(File("build/telas").apply { mkdirs() }, "w-$nome.png").outputStream().use {
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { b -> v.draw(Canvas(b)) }.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val ini = hoje.minusDays(170)
        val ia = Habito(1, "Estudar IA", emoji = "🤖", cor = 0, criadoEm = ini, valores = dias(3))
        val agua = Habito(2, "Beber água", emoji = "💧", cor = 1, registro = Registro.MEDIDA, meta = 2.0, unidade = "litros", passo = .5, criadoEm = ini, valores = dias(2) + (hoje to 1.0))
        val treino = Habito(3, "Treinar", emoji = "🏋️", cor = 2, ritmo = Ritmo.SEMANA, vezes = 7, criadoEm = ini, valores = dias(7))
        val largar = Habito(4, "Sem refrigerante", emoji = "🥤", cor = 3, tipo = Tipo.LARGAR, criadoEm = ini, valores = dias(4).filterKeys { it.dayOfMonth % 5 == 0 })
        val ler = Habito(5, "Ler", emoji = "📖", cor = 6, criadoEm = ini, valores = dias(5) + feito)
        val longo = Habito(6, "Revisar as anotações da semana inteira", emoji = "📝", cor = 5, criadoEm = ini, valores = dias(6))
        val umaTarefa = Habito(7, "Pagar a conta de luz", emoji = "💡", cor = 7, ritmo = Ritmo.UMA_VEZ, data = hoje, criadoEm = ini)
        listOf(TemaApp.ESCURO, TemaApp.CLARO, TemaApp.PRETO).forEach { tema ->
            Ajustes.mudarTema(tema)
            val t = tema.name.lowercase()
            por(ia, agua, treino, largar, ler, longo, umaTarefa)
            Repositorio.habitos.value.forEach { h ->
                gravar("$t-pequeno-${h.id}", um(h.id, 131, 66)); gravar("$t-medio-${h.id}", um(h.id, 291, 147)); gravar("$t-baixo-${h.id}", um(h.id, 291, 66))
            }
            gravar("$t-pequeno-vazio", um(99, 131, 66)); gravar("$t-medio-vazio", um(99, 291, 147))
            por(ia); gravar("$t-varios-1", varios(291, 228)); gravar("$t-estreito-1", varios(131, 147))
            por(ia, ler, agua, largar); gravar("$t-varios-4", varios(291, 228)); gravar("$t-estreito-4", varios(131, 147)); gravar("$t-varios-baixo", varios(291, 66))
            por(ler, largar, ia.copy(valores = ia.valores + feito)); gravar("$t-varios-feito", varios(291, 228)); gravar("$t-estreito-feito", varios(131, 147))
            por(ia, agua, treino, largar, ler, longo, umaTarefa, ia.copy(id = 8, nome = "Meditar", emoji = "🧘", cor = 4), ler.copy(id = 9), ler.copy(id = 10))
            gravar("$t-varios-10", varios(291, 228)); gravar("$t-varios-grande", varios(380, 500))
            por(ler, largar); gravar("$t-varios-2feitos", varios(291, 228)); por(); gravar("$t-varios-vazio", varios(291, 228))
        }
    }
}
