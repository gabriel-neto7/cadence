package com.gabrielneto.cadence

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import java.io.File
import java.time.LocalDate

/** Abre o app de verdade, usa como uma pessoa usaria e fotografa as telas em app/build/telas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w393dp-h852dp-xxhdpi")
class AppTest {
    @get:Rule val tela = createAndroidComposeRule<MainActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val hoje = LocalDate.now()
    private val habitos get() = Repositorio.habitos.value
    private val alarmes get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @Before fun preparar() = tela.runOnUiThread {
        Ajustes.mudarTema(TemaApp.ESCURO); Ajustes.mudarVisao(Visao.GRADE); Ajustes.mudarRevisao(null)
        Repositorio.mudar { emptyList() }
    }

    private fun gravar(nome: String, b: Bitmap) =
        File(File("build/telas").apply { mkdirs() }, "$nome.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun foto(nome: String) {
        tela.waitForIdle()
        tela.runOnUiThread {
            val raiz = tela.activity.window.decorView
            gravar(nome, Bitmap.createBitmap(raiz.width, raiz.height, Bitmap.Config.ARGB_8888).also { raiz.draw(Canvas(it)) })
        }
    }

    private fun exemplo(): List<Habito> {
        fun dias(n: Int, corte: Int, v: Double = 1.0) = (1L..170L).filter { (it * it * n + it) % 11 < corte }.associate { hoje.minusDays(it) to v }
        val ini = hoje.minusDays(170)
        return listOf(
            Habito(1, "Estudar IA", "Abri a aula e fiz 10 minutos", "🤖", 0, lembretes = listOf(Lembrete(1200)), categoria = "Estudo", criadoEm = ini, valores = dias(3, 8)),
            Habito(2, "Beber água", "", "💧", 1, registro = Registro.MEDIDA, meta = 2.0, unidade = "litros", passo = .5, metaSequencia = 30, categoria = "Saúde",
                criadoEm = ini, valores = dias(2, 7, 2.0) + dias(5, 2) + (hoje to 1.0), notas = mapOf(hoje.minusDays(2) to "Esqueci a garrafa em casa.")),
            Habito(3, "Treinar", "", "🏋️", 2, ritmo = Ritmo.SEMANA, vezes = 4, categoria = "Saúde", criadoEm = ini, valores = dias(7, 6)),
            Habito(4, "Sem refrigerante", "", "🥤", 3, tipo = Tipo.LARGAR, criadoEm = ini, valores = dias(4, 1)),
        )
    }
    private fun carregar() = tela.runOnUiThread { Repositorio.mudar { exemplo() } }
    private fun losango(nome: String) = tela.onNodeWithContentDescription("$nome, hoje")

    @Test fun `criar habito de medida pela tela e guardar`() {
        foto("1-vazio")
        tela.onNodeWithText("Criar hábito").performClick()
        tela.onNodeWithText("Escreva o nome do hábito.").performScrollTo()
        tela.onNodeWithContentDescription("Nome").performScrollTo().performTextInput("Beber água")
        tela.onNodeWithText("Medida").performScrollTo().performClick()
        tela.onNodeWithContentDescription("Meta do dia").performScrollTo().performTextReplacement("1,5")
        tela.onNodeWithContentDescription("Unidade").performTextInput("litros")
        tela.onNodeWithContentDescription("Cada toque soma").performScrollTo().performTextReplacement("0,5")
        foto("2-novo")
        tela.onAllNodesWithText("Criar hábito").onLast().performScrollTo().performClick()

        losango("Beber água").performClick()
        tela.onNodeWithText("0,5 de 1,5 litros").assertExists()
        repeat(2) { losango("Beber água").performClick() }
        tela.onNodeWithText("Tudo feito\nhoje").assertExists()
        tela.runOnUiThread { Repositorio.iniciar(app) } // relê do disco, como quando o celular reinicia
        assertEquals(1.5, habitos.single().valor(hoje), 0.0)
        assertTrue(habitos.single().feitoEm(hoje, hoje))
    }

    @Test fun `painel nas tres visoes e nos temas`() {
        carregar()
        losango("Estudar IA").performClick()
        foto("3-grade")
        tela.onNodeWithText("7 dias").performClick(); foto("4-sete-dias")
        val antigo = hoje.minusDays(6)
        val antes = habitos[0].feitoEm(antigo, hoje)
        tela.onNodeWithContentDescription("Estudar IA, " + antigo.format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", PT))).performClick()
        assertNotEquals(antes, habitos[0].feitoEm(antigo, hoje))
        tela.onNodeWithText("Colunas").performClick(); foto("5-dupla")
        tela.onNodeWithText("Saúde").performClick()
        losango("Estudar IA").assertDoesNotExist(); losango("Treinar").assertExists()
        tela.runOnUiThread { Ajustes.mudarTema(TemaApp.CLARO); Ajustes.mudarVisao(Visao.GRADE) }
        foto("6-claro")
    }

    @Test fun `abrir habito calendario e numeros`() {
        carregar()
        tela.onNodeWithText("💧 Beber água").performClick()
        foto("7-habito")
        tela.onNodeWithText("Esqueci a garrafa em casa.").performScrollTo().assertIsDisplayed()
        tela.onNodeWithText("Anterior").performScrollTo().performClick()
        tela.onNodeWithText("Próximo").assertExists()
        tela.onNodeWithText("Estatísticas").performScrollTo().performClick()
        foto("8-numeros")
    }

    @Test fun `editar mantem historico arquivar cancela e restaurar volta`() {
        carregar()
        val antes = habitos[0].valores
        tela.runOnUiThread { agendarTudo(app) }
        assertEquals(1, alarmes.size)
        tela.onNodeWithText("🤖 Estudar IA").performClick()
        tela.onNodeWithText("Editar").performClick()
        tela.onNodeWithContentDescription("Nome").performTextReplacement("Estudar")
        tela.onNodeWithText("Salvar mudanças").performScrollTo().performClick()
        assertEquals("Estudar", habitos[0].nome); assertEquals(antes, habitos[0].valores)
        tela.onNodeWithText("Editar").performClick()
        tela.onNodeWithText("Arquivar").performScrollTo().performClick()
        assertTrue(habitos.first { it.id == 1 }.arquivado); assertEquals(0, alarmes.size)
        tela.onNodeWithText("Ajustes").performClick()
        foto("9-ajustes")
        tela.onNodeWithText("Restaurar").performScrollTo().performClick()
        assertFalse(habitos.first { it.id == 1 }.arquivado); assertEquals(1, alarmes.size)
        assertEquals(antes, habitos.first { it.id == 1 }.valores)
    }

    @Test fun `criar com dia fixo e tarefa pela tela`() {
        tela.onNodeWithText("Criar hábito").performClick()
        tela.onNodeWithContentDescription("Nome").performScrollTo().performTextInput("Estudar IA")
        tela.onNodeWithText("Dias fixos").performScrollTo().performClick()
        foto("10-dias-fixos")
        tela.onAllNodesWithText("Criar hábito").onLast().performScrollTo().performClick()
        assertEquals(Ritmo.DIAS, habitos.single().ritmo); assertEquals(setOf(hoje.dayOfWeek.value), habitos.single().dias)

        tela.onNodeWithText("Criar hábito").performScrollTo().performClick()
        tela.onNodeWithContentDescription("Nome").performScrollTo().performTextInput("Pagar a conta de luz")
        tela.onNodeWithText("Uma vez só").performScrollTo().performClick()
        tela.onAllNodesWithText("Criar hábito").onLast().performScrollTo().performClick()
        assertEquals(hoje, habitos[1].data)
        foto("11-painel-com-tarefa")
        losango("Pagar a conta de luz").performClick()
        tela.onNodeWithText("Feita").assertExists()
        tela.onNodeWithText("Pagar a conta de luz", substring = true).performClick()
        tela.onNodeWithText("Compartilhar progresso").assertDoesNotExist()
        foto("12-tarefa")
    }

    @Test fun `pedido do computador muda a lista os lembretes e nao repete`() {
        carregar()
        val texto = """{"app":"cadence-pedido","versao":1,"acoes":[{"acao":"criar","habito":{"nome":"Alongar","lembretes":[{"minutos":420,"dias":[1,2,3,4,5,6,7]}]}},{"acao":"apagar","id":1,"nome":"Estudar IA"}]}"""
        tela.runOnUiThread { agendarTudo(app); assertEquals("Criado: Alongar. Apagado: Estudar IA.", aplicarPedido(app, "p1", texto)) }
        assertEquals(listOf("Beber água", "Treinar", "Sem refrigerante", "Alongar"), habitos.map { it.nome })
        assertEquals("sai o da apagada e entra o da nova", 1, alarmes.size)
        assertTrue(Ajustes.jaAplicado("p1")); assertFalse(Ajustes.jaAplicado("p2"))
        val antes = habitos
        tela.runOnUiThread { assertThrows(Exception::class.java) { aplicarPedido(app, "p2", texto) } }
        assertEquals(antes, habitos)
        assertFalse("desligado de fábrica", Ajustes.pedidos)
    }

    @Test fun `visao do mes marca dias e mostra as duas contas`() {
        tela.runOnUiThread { Repositorio.mudar { listOf(Habito(1, "Ler", "", "📚", 1, criadoEm = hoje.minusDays(60), valores = mapOf(hoje to 1.0))) } }
        tela.onNodeWithText("Mês").performClick()
        val mes = hoje.format(java.time.format.DateTimeFormatter.ofPattern("MMMM", PT))
        tela.onNodeWithText("1 de ${hoje.dayOfMonth}").assertExists(); tela.onNodeWithText("dias feitos em $mes").assertExists()
        tela.onNodeWithText("dia em sequência").assertExists()
        if (hoje.dayOfMonth > 3) {
            tela.onNodeWithContentDescription("Ler, " + hoje.withDayOfMonth(1).escrita()).performClick()
            tela.onNodeWithText("2 de ${hoje.dayOfMonth}").assertExists()
            assertEquals(2, habitos.single().feitosNoMes(hoje)); assertEquals(1, habitos.single().sequencia(hoje).atual)
        }
        carregar(); foto("13-mes")
    }

    @Test fun `caixa de emoji troca por outro e ignora letras`() {
        tela.onNodeWithText("Criar hábito").performClick()
        val caixa = tela.onNodeWithContentDescription("Emoji").performScrollTo()
        caixa.performTextInput("abc"); caixa.assertTextEquals("⭐")
        caixa.performTextInput("😎"); caixa.assertTextEquals("😎")
        caixa.performTextInput("😎"); caixa.assertTextEquals("😎")
        foto("14-emoji")
        caixa.performTextInputSelection(androidx.compose.ui.text.TextRange(0)); caixa.performTextInput("🎯"); caixa.assertTextEquals("🎯")
        caixa.performTextClearance(); caixa.performTextInput("oi"); caixa.performTextInput("👨‍👩‍👧"); caixa.assertTextEquals("👨‍👩‍👧")
    }

    /** Segura no nome de um hábito, arrasta até outro e solta um pouco depois do meio dele. */
    private fun arrastar(de: String, ate: String, foto: String? = null) {
        fun meio(nome: String) = tela.onNodeWithText(nome, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        tela.onNodeWithText(de, substring = true, useUnmergedTree = true).performScrollTo()
        val dedo = meio(de)
        tela.onRoot().performTouchInput { down(dedo); advanceEventTime(900); moveBy(androidx.compose.ui.geometry.Offset(1f, 1f)) }
        tela.waitForIdle()
        // Só depois de levantar: no Mês os cartões encolhem e mudam de lugar.
        val d = meio(ate) - meio(de)
        val passo = (d + androidx.compose.ui.geometry.Offset(0f, if (d.y > 1) 150f else if (d.y < -1) -150f else 0f)) / 12f
        repeat(12) { tela.onRoot().performTouchInput { moveBy(passo) }; tela.waitForIdle() }
        if (foto != null) foto(foto)
        tela.onRoot().performTouchInput { up() }
        tela.waitForIdle()
    }

    @Test fun `segurar e arrastar muda a ordem nas quatro visoes`() {
        assertEquals(listOf("Grade", "Colunas", "7 dias", "Mês"), Visao.entries.map { it.nome })
        for (v in Visao.entries) {
            tela.runOnUiThread { Ajustes.mudarVisao(v) }
            carregar()
            arrastar("Estudar IA", "Beber água", "15-arrastar-${v.name.lowercase()}")
            assertEquals("$v", listOf(2, 1, 3, 4), habitos.map { it.id })
            arrastar("Estudar IA", "Beber água")
            assertEquals("$v volta", listOf(1, 2, 3, 4), habitos.map { it.id })
            tela.onNodeWithText("Voltar").assertDoesNotExist()
        }
    }

    @Test fun `tocar no nome ainda abre e com filtro os outros ficam no lugar`() {
        carregar()
        tela.onNodeWithText("Estudar IA", substring = true, useUnmergedTree = true).performClick()
        tela.onNodeWithText("Voltar").performClick()
        assertEquals(listOf(1, 2, 3, 4), habitos.map { it.id })
        tela.onNodeWithText("Saúde").performClick()
        arrastar("Treinar", "Beber água")
        assertEquals("só os de Saúde trocam", listOf(1, 3, 2, 4), habitos.map { it.id })
        tela.onNodeWithText("Ajustes").performClick()
        tela.onNodeWithText("Ordem no painel").assertDoesNotExist()
    }

    @Test fun `lembrete avisa soma pela notificacao e se cala quando feito`() {
        carregar()
        val avisos = shadowOf(app.getSystemService(NotificationManager::class.java))
        fun chamar(i: Intent) = tela.runOnUiThread { LembreteReceiver().onReceive(app, i) }
        tela.runOnUiThread { Repositorio.mudar { l -> l.trocar(2) { it.copy(lembretes = listOf(Lembrete(600), Lembrete(900))) } }; agendarTudo(app) }
        assertEquals(3, alarmes.size)
        val lembrar = Intent(app, LembreteReceiver::class.java).setAction(ACAO_LEMBRAR).putExtra("id", 2).putExtra("n", 1)
        chamar(lembrar)
        val botao = avisos.allNotifications.single().actions.single()
        assertEquals("Somar 0,5 litros", botao.title)
        chamar(shadowOf(botao.actionIntent).savedIntent)
        assertEquals(1.5, habitos[1].valor(hoje), 0.0); assertEquals(1, avisos.size())
        chamar(shadowOf(botao.actionIntent).savedIntent)
        assertTrue(habitos[1].feitoEm(hoje, hoje)); assertEquals(0, avisos.size())
        chamar(lembrar); assertEquals(0, avisos.size())
        // Lembrete que já não existe.
        chamar(Intent(app, LembreteReceiver::class.java).setAction(ACAO_LEMBRAR).putExtra("id", 1)); assertEquals(0, avisos.size())
        // Aviso antigo de "Feito" tocado duas vezes não desmarca.
        val feito = Intent(app, LembreteReceiver::class.java).setAction(ACAO_FEITO).putExtra("id", 1).putExtra("dia", hoje.toString())
        chamar(feito); chamar(feito); assertTrue(habitos[0].feitoEm(hoje, hoje))
        chamar(Intent(app, LembreteReceiver::class.java).setAction(ACAO_REVISAR)); assertEquals(1, avisos.size())
    }

    @Test fun `widgets e imagem de compartilhar sao desenhados`() {
        carregar()
        fun ver(nome: String, v: RemoteViews, l: Int, a: Int) = tela.runOnUiThread {
            val d = app.resources.displayMetrics.density
            val vista = v.apply(app, FrameLayout(app))
            vista.measure(View.MeasureSpec.makeMeasureSpec((l * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((a * d).toInt(), View.MeasureSpec.EXACTLY))
            vista.layout(0, 0, vista.measuredWidth, vista.measuredHeight)
            gravar(nome, Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888).also { vista.draw(Canvas(it)) })
        }
        Ajustes.ligarWidget(50, 1); Ajustes.ligarWidget(52, 9)
        fun um(nome: String, id: Int, grade: Boolean, l: Int, a: Int) = ver(nome, vistaDeUm(app, id, grade, l, a), l, a)
        fun varios(nome: String, l: Int, a: Int) = ver(nome, vistaDeVarios(app, l, a), l, a)
        // As prévias da lista de widgets saem daqui: copiar para res/drawable-nodpi quando o desenho mudar.
        um("previa_pequeno", 50, false, 160, 76); um("previa_medio", 50, true, 320, 160); varios("previa_varios", 320, 250)
        um("w-sem-habito", 51, false, 131, 66); um("w-medio-baixo", 50, true, 291, 66)
        varios("w-varios-estreito", 131, 147)
        tela.runOnUiThread { Ajustes.mudarTema(TemaApp.CLARO) }
        um("w-claro-medio", 50, true, 291, 147); varios("w-claro-varios", 291, 228)
        // Os tamanhos do Redmi, medidos no print do Gabriel, com um hábito só.
        tela.runOnUiThread { Ajustes.mudarTema(TemaApp.ESCURO); Repositorio.mudar { listOf(Habito(9, "Ler 5 páginas", "", "📚", 1, criadoEm = hoje)) } }
        um("w-redmi-medio", 52, true, 291, 147); um("w-redmi-pequeno", 52, false, 131, 66); varios("w-redmi-varios", 291, 228)
        carregar()
        gravar("compartilhar", imagemDoProgresso(app, habitos[0], hoje))
        val antes = habitos[0].feitoEm(hoje, hoje)
        tela.runOnUiThread { LembreteReceiver().onReceive(app, Intent().setAction(ACAO_TOCAR).putExtra("id", 1)) }
        assertNotEquals(antes, habitos[0].feitoEm(hoje, hoje))
    }
}
