package com.gabrielneto.cadence

import android.app.Application
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** As regras do painel novo, escolhidas pelo Gabriel em 26/12/2026. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w393dp-h852dp-xxhdpi")
class PainelTest {
    @get:Rule val tela = createAndroidComposeRule<MainActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val hoje = LocalDate.now()
    private val habitos get() = Repositorio.habitos.value
    private val nomes = listOf("Estudar", "Beber água", "Correr", "Ler")

    @Before fun preparar() = tela.runOnUiThread {
        Ajustes.mudarVisao(Visao.GRADE); Ajustes.mudarSom(true); Ajustes.mudarVibracao(true)
        Repositorio.mudar {
            nomes.mapIndexed { i, n -> Habito(i + 1, n, "", "⭐", i, criadoEm = hoje.minusDays(9), registro = if (i == 1) Registro.MEDIDA else Registro.SIM_NAO, meta = if (i == 1) 2.0 else 1.0, unidade = if (i == 1) "litros" else "") } +
                Habito(5, "Sem refrigerante", "", "🥤", 4, tipo = Tipo.LARGAR, criadoEm = hoje.minusDays(9))
        }
    }

    private fun joia(nome: String) = tela.onNodeWithContentDescription("$nome, hoje")
    private fun alto(nome: String) = joia(nome).fetchSemanticsNode().boundsInRoot.top
    private fun deCimaParaBaixo() = (nomes + "Sem refrigerante").sortedBy { alto(it) }

    @Test fun `feito desce para a pilha e desmarcar traz de volta`() {
        assertEquals(nomes + "Sem refrigerante", deCimaParaBaixo())
        joia("Estudar").performClick()
        assertEquals(listOf("Beber água", "Correr", "Ler", "Estudar", "Sem refrigerante"), deCimaParaBaixo())
        assertEquals("a ordem escolhida pela pessoa não muda", listOf(1, 2, 3, 4, 5), habitos.map { it.id })
        joia("Estudar").performClick()
        assertEquals(nomes + "Sem refrigerante", deCimaParaBaixo())
    }

    @Test fun `habito de largar nao conta como pendente e fica por ultimo`() {
        // Mesmo sendo o primeiro na ordem da pessoa.
        tela.runOnUiThread { Repositorio.mudar { it.takeLast(1) + it.dropLast(1) } }
        tela.onNodeWithText("Faltam\nquatro hoje").assertExists()
        listOf("Estudar", "Correr", "Ler").forEach { joia(it).performClick() }
        repeat(2) { joia("Beber água").performClick() }
        tela.onNodeWithText("Tudo feito\nhoje").assertExists()
        assertEquals("Sem refrigerante", deCimaParaBaixo().last())
    }

    @Test fun `toques seguidos contam todos sem esperar a animacao`() {
        tela.mainClock.autoAdvance = false
        nomes.forEach { joia(it).performClick(); tela.mainClock.advanceTimeByFrame() }
        assertEquals(listOf(1.0, 1.0, 1.0, 1.0), habitos.take(4).map { it.valor(hoje) })
        tela.mainClock.autoAdvance = true
    }

    @Test fun `som e vibracao respondem ao marcar e se calam nos ajustes`() {
        val vista = shadowOf((tela.activity.window.decorView as android.view.ViewGroup).let { achar(it)!! })
        fun tocou(som: Int) = shadowOf(Retorno.sons!!).wasResourcePlayed(som)
        fun limpar() { shadowOf(Retorno.sons!!).clearPlayed() }
        limpar() // o som é um só para o processo inteiro, e outros testes já tocaram
        joia("Beber água").performClick()
        assertTrue(tocou(R.raw.marcar_parte)); assertFalse(tocou(R.raw.marcar_completo))
        joia("Beber água").performClick()
        assertTrue(tocou(R.raw.marcar_completo))
        assertEquals(android.view.HapticFeedbackConstants.CONFIRM, vista.lastHapticFeedbackPerformed())

        joia("Estudar").performClick(); limpar(); joia("Estudar").performClick() // desmarca
        assertFalse(tocou(R.raw.marcar_parte) || tocou(R.raw.marcar_completo))
        joia("Sem refrigerante").performClick() // recaída
        assertFalse(tocou(R.raw.marcar_parte) || tocou(R.raw.marcar_completo))

        tela.onNodeWithText("Ajustes").performClick()
        tela.onNodeWithText("Som").performScrollTo().performClick(); tela.onNodeWithText("Vibração").performScrollTo().performClick()
        assertFalse(Ajustes.som || Ajustes.vibracao)
        tela.runOnUiThread { Ajustes.iniciar(app) }
        assertFalse("continua desligado depois de fechar o app", Ajustes.som || Ajustes.vibracao)
        tela.onNodeWithText("Voltar").performClick()
        joia("Beber água").performClick()
        assertFalse("mudo", tocou(R.raw.marcar_parte) || tocou(R.raw.marcar_completo))
        assertNotEquals(android.view.HapticFeedbackConstants.CLOCK_TICK, vista.lastHapticFeedbackPerformed())
    }

    /** A visão do Compose, que é quem vibra. */
    private fun achar(v: View): View? = if (v is androidx.compose.ui.node.RootForTest) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { achar(g.getChildAt(it)) } }

    @Test fun `botoes do painel tem 48 dp ou mais`() {
        tela.runOnUiThread { Repositorio.mudar { l -> l.trocar(1) { it.copy(categoria = "Estudo") } } }
        for (v in Visao.entries) {
            tela.runOnUiThread { Ajustes.mudarVisao(v) }
            tela.waitForIdle()
            // Os dias do calendário do mês ficam de fora: sete numa linha não cabem com essa largura.
            val botoes = tela.onAllNodes(hasClickAction() and !hasContentDescription(" de ", substring = true) or hasContentDescription(", hoje", substring = true)).fetchSemanticsNodes()
            assertTrue(botoes.size > 8)
            val minimo = with(tela.density) { 48.dp.toPx() } - 1
            botoes.forEach { b ->
                val nome = "$v ${b.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }} ${b.config.getOrElse(SemanticsProperties.Text) { emptyList() }}"
                assertTrue("$nome alto ${b.size.height}", b.size.height >= minimo)
                if (v != Visao.DIAS) assertTrue("$nome largo ${b.size.width}", b.size.width >= minimo)
            }
        }
    }

    @Test fun `historico abre por cima esconde o painel do leitor e fecha tocando fora`() {
        tela.onNodeWithText("⭐ Ler").performClick()
        tela.onNodeWithText("Voltar").assertExists()
        joia("Correr").assertDoesNotExist()
        tela.onRoot().performTouchInput { click(Offset(width / 2f, 8f)) }
        tela.onNodeWithText("Voltar").assertDoesNotExist()
        joia("Correr").assertExists()
    }

    @Test fun `arrastar so muda quem foi arrastado`() {
        assertEquals(listOf(2, 1, 3), encaixar(listOf(1, 2, 3), listOf(1, 2, 3), listOf(2, 1, 3)))
        assertEquals("com filtro", listOf(1, 3, 2, 4), encaixar(listOf(1, 2, 3, 4), listOf(2, 3), listOf(3, 2)))
        // Na tela a pilha dos feitos fica embaixo, mas isso não vira a ordem da pessoa.
        assertEquals(listOf(1, 3, 2, 4), encaixar(listOf(1, 2, 3, 4), listOf(2, 3, 4, 1), listOf(3, 2, 4, 1)))
        assertEquals(listOf(1, 2), encaixar(listOf(1, 2), listOf(2, 1), listOf(2, 1)))
    }
}
