package com.gabrielneto.cadence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DadosTest {
    private val hoje = LocalDate.of(2026, 12, 24) // quinta
    private val zona = ZoneId.of("America/Sao_Paulo")
    private fun dias(vararg atras: Long, v: Double = 1.0) = atras.associate { hoje.minusDays(it) to v }
    private fun h(id: Int = 1, inicio: Long = 30) = Habito(id, "Hábito $id", criadoEm = hoje.minusDays(inicio))

    @Test fun `le o arquivo da versao 1`() {
        val texto = """{"app":"habitos","versao":1,"habitos":[
            {"id":1,"nome":"Estudar IA","criterio":"Abri a aula","lembrete":1200,"pausado":false,"dias":["2026-12-20","2026-12-23"]},
            {"id":4,"nome":"Ler","criterio":"5 páginas","lembrete":null,"pausado":true,"dias":[]}]}"""
        val (a, b) = lerJson(texto, hoje)
        assertEquals("Abri a aula", a.descricao)
        assertEquals(listOf(Lembrete(1200)), a.lembretes)
        assertEquals(LocalDate.of(2026, 12, 20), a.criadoEm)
        assertTrue(a.feitoEm(LocalDate.of(2026, 12, 23), hoje))
        assertFalse(a.feitoEm(LocalDate.of(2026, 12, 22), hoje))
        assertTrue(b.arquivado && b.lembretes.isEmpty() && b.criadoEm == hoje)
        assertEquals(listOf(a, b), lerJson(listOf(a, b).paraJson(), hoje))
    }

    @Test fun `backup volta igual com tudo preenchido`() {
        val cheio = Habito(
            7, "Água \"boa\"", "desc", "💧", 3, Tipo.LARGAR, Registro.MEDIDA, 2.5, "litros", 0.3, Ritmo.INTERVALO, 3, 30,
            listOf(Lembrete(0, setOf(1, 7)), Lembrete(1439)), "Saúde", true, hoje, dias(1, 2, v = 0.75), mapOf(hoje to "nota\ncom linha"),
        )
        assertEquals(listOf(cheio, h()), lerJson(listOf(cheio, h()).paraJson(), hoje))
    }

    @Test fun `arquivo estranho ou invalido e recusado`() {
        listOf(
            "oi", "{}", """{"app":"outro","versao":1,"habitos":[]}""", """{"app":"habitos","versao":99,"habitos":[]}""",
            listOf(h(1), h(1)).paraJson(), listOf(h().copy(nome = " ")).paraJson(), listOf(h().copy(meta = 0.0)).paraJson(),
            listOf(h().copy(lembretes = listOf(Lembrete(5000)))).paraJson(), listOf(h().copy(lembretes = listOf(Lembrete(60, emptySet())))).paraJson(),
            listOf(h().copy(lembretes = List(4) { Lembrete(60) })).paraJson(),
        ).forEach { t -> assertThrows(t, Exception::class.java) { lerJson(t) } }
    }

    @Test fun `toque liga e desliga ou soma sem erro de centavos`() {
        assertTrue(h().tocar(hoje).feitoEm(hoje, hoje))
        assertFalse(h().tocar(hoje).tocar(hoje).feitoEm(hoje, hoje))
        var agua = h().copy(registro = Registro.MEDIDA, meta = 0.3, passo = 0.1)
        repeat(3) { agua = agua.tocar(hoje) }
        assertTrue(agua.feitoEm(hoje, hoje))
        assertEquals("0,3", numero(agua.valor(hoje)))
        assertEquals(.5f, h().copy(registro = Registro.CONTAGEM, meta = 8.0).comValor(hoje, 4.0).fracao(hoje, hoje))
    }

    @Test fun `sequencia diaria nao quebra enquanto hoje esta em aberto`() {
        assertEquals(Sequencia(3, 4, "dias"), h().copy(valores = dias(1, 2, 3, 6, 7, 8, 9)).sequencia(hoje))
        assertEquals(4, h().copy(valores = dias(0, 1, 2, 3)).sequencia(hoje).atual)
        assertEquals(Sequencia(0, 1, "dias"), h().copy(valores = dias(2)).sequencia(hoje))
    }

    @Test fun `largar conta dias limpos ate a recaida`() {
        val l = h(inicio = 9).copy(tipo = Tipo.LARGAR)
        assertEquals(Sequencia(10, 10, "dias"), l.sequencia(hoje))
        assertEquals(Sequencia(4, 5, "dias"), l.copy(valores = dias(4)).sequencia(hoje))
        assertEquals(0, l.tocar(hoje).sequencia(hoje).atual)
        assertFalse("antes de começar não conta", l.feitoEm(hoje.minusDays(10), hoje))
        val cafe = l.copy(registro = Registro.CONTAGEM, meta = 2.0)
        assertTrue(cafe.comValor(hoje, 2.0).feitoEm(hoje, hoje))
        assertFalse(cafe.comValor(hoje, 3.0).feitoEm(hoje, hoje))
        assertFalse(l.pendente(hoje))
    }

    @Test fun `sequencia por semana mes e intervalo`() {
        // Semana atual: seg 21 a qui 24. Anterior: 14 a 20.
        val s = h().copy(ritmo = Ritmo.SEMANA, vezes = 2, valores = dias(1, 5, 7, 12, 14))
        assertEquals(Sequencia(2, 2, "semanas"), s.sequencia(hoje))
        assertTrue(s.pendente(hoje))
        assertFalse(s.copy(valores = s.valores + dias(2)).pendente(hoje))
        val m = h(inicio = 80).copy(ritmo = Ritmo.MES, vezes = 1, valores = mapOf(LocalDate.of(2026, 10, 9) to 1.0, LocalDate.of(2026, 11, 2) to 1.0))
        assertEquals(Sequencia(2, 2, "meses"), m.sequencia(hoje))
        val i = h().copy(ritmo = Ritmo.INTERVALO, vezes = 3, valores = dias(2, 5, 8, 15))
        assertEquals(Sequencia(3, 3, "seguidas"), i.sequencia(hoje))
        assertFalse(i.pendente(hoje))
        assertTrue(i.pendente(hoje.plusDays(1)))
        assertEquals(0, i.sequencia(hoje.plusDays(2)).atual)
    }

    @Test fun `resumo do ano`() {
        val r = h(inicio = 9).copy(valores = dias(0, 1, 2, 3, 4)).resumo(2026, hoje)
        assertEquals(5.0, r.total, 0.0)
        assertEquals(50, r.taxa)
        assertEquals(5.0, r.porMes[11], 0.0)
        assertEquals(0, h().resumo(2025, hoje).taxa)
        val agua = h(inicio = 1).copy(registro = Registro.MEDIDA, meta = 2.0, valores = mapOf(hoje to 2.5, hoje.minusDays(1) to 1.0))
        assertEquals(3.5, agua.resumo(2026, hoje).total, 0.0)
        assertEquals(50, agua.resumo(2026, hoje).taxa)
    }

    @Test fun `uma folga pesa pouco na constancia`() {
        val cheio = h(inicio = 99).copy(valores = (0L..99L).associate { hoje.minusDays(it) to 1.0 })
        val comFolga = cheio.comValor(hoje.minusDays(1), 0.0)
        assertEquals(99, cheio.constancia(hoje))
        assertTrue(comFolga.constancia(hoje) in 94..96)
        assertEquals("hoje em aberto não baixa", cheio.constancia(hoje.minusDays(1)), cheio.comValor(hoje, 0.0).constancia(hoje))
        assertEquals(0, h().constancia(hoje))
    }

    @Test fun `proximo lembrete respeita hora e dia da semana`() {
        val agora = ZonedDateTime.of(2026, 12, 31, 20, 0, 0, 0, zona) // quinta
        assertEquals(agora.plusMinutes(1), proximoDisparo(agora, Lembrete(1201)))
        assertEquals(agora.plusDays(1), proximoDisparo(agora, Lembrete(1200)))
        assertEquals(agora.plusDays(4), proximoDisparo(agora, Lembrete(1200, setOf(1))))
        assertEquals(agora.plusDays(7), proximoDisparo(agora, Lembrete(1200, setOf(4))))
    }

    @Test fun `ordem nova deixa arquivados no fim`() {
        val l = listOf(h(1), h(2).copy(arquivado = true), h(3)).naOrdem(listOf(3, 1))
        assertEquals(listOf(3, 1, 2), l.map { it.id })
    }

    @Test fun `numeros com virgula`() {
        assertEquals("7,5", numero(7.5)); assertEquals("10", numero(10.0)); assertEquals(1.5, lerNumero("1,5")!!, 0.0)
        assertEquals(null, lerNumero("abc")); assertEquals(null, lerNumero("NaN"))
    }

    @Test fun `copias no drive uma por dia as antigas saem e vazio nunca sobe`() {
        val drive = linkedMapOf<String, Pair<String, String>>() // id -> nome, texto
        val original = Nuvem.http
        Nuvem.http = { metodo, url, _, _, corpo ->
            val id = url.substringAfter("files/", "").substringBefore('?')
            when (metodo) {
                "GET" -> if (id.isNotEmpty()) drive.getValue(id).second
                    else """{"files":[${drive.entries.joinToString { """{"id":"${it.key}","name":"${it.value.first}"}""" }}]}"""
                "POST" -> { val p = corpo!!.split("\r\n\r\n"); val n = Regex("cadence_[^\"]*json").find(corpo)!!.value
                    drive["id${drive.size}-$n"] = n to p[2].substringBefore("\r\n--"); "" }
                "PATCH" -> { drive[id] = drive.getValue(id).first to corpo!!; "" }
                else -> { drive.remove(id); "" }
            }
        }
        try {
            fun mandar(l: List<Habito>, inst: String, dia: LocalDate) = Nuvem.enviar("t", l, inst, "Redmi_13/Pro", dia)
            mandar(listOf(h(9)), "outro", hoje.minusDays(90))
            for (d in 40L downTo 0L) mandar(listOf(h()), "meu", hoje.minusDays(d))
            assertEquals("30 deste celular e 1 do outro", 31, drive.size)
            mandar(listOf(h(), h(2)), "meu", hoje)
            mandar(emptyList(), "meu", hoje)
            assertEquals(31, drive.size)
            val copias = Nuvem.listar("t")
            assertEquals(hoje, copias.first().dia); assertEquals("Redmi13Pro", copias.first().aparelho)
            assertEquals(listOf(h(), h(2)), Nuvem.baixar("t", copias.first().id))
            assertEquals(listOf(h(9)), Nuvem.baixar("t", copias.last().id))
        } finally { Nuvem.http = original }
    }

    @Test fun `dia fixo so conta nos dias escolhidos`() {
        // 24 é quinta. Quintas feitas: 17 e 10. A quarta feita não entra na conta.
        val q = h().copy(ritmo = Ritmo.DIAS, dias = setOf(4), valores = dias(7, 14, 1))
        assertEquals("Toda quinta", q.ritmoTexto())
        assertEquals("Seg, qua e sex", q.copy(dias = setOf(5, 1, 3)).ritmoTexto())
        assertEquals("Todo sábado", q.copy(dias = setOf(6)).ritmoTexto())
        assertEquals(Sequencia(2, 2, "seguidas"), q.sequencia(hoje))
        assertTrue(q.pendente(hoje)); assertFalse(q.pendente(hoje.plusDays(1)))
        assertEquals(3, q.tocar(hoje).sequencia(hoje).atual)
        assertEquals("quinta sem fazer quebra", 0, q.sequencia(hoje.plusDays(1)).atual)
        assertEquals(q.constancia(hoje), q.constancia(hoje.minusDays(1)))
        assertEquals(listOf(q), lerJson(listOf(q).paraJson(), hoje))
        assertThrows(Exception::class.java) { emptyList<Habito>().salvar(q.copy(dias = emptySet())) }
    }

    @Test fun `tarefa espera a data atrasa e some depois de feita`() {
        val t = h().copy(ritmo = Ritmo.UMA_VEZ, data = hoje.plusDays(7))
        assertFalse(t.pendente(hoje)); assertTrue(t.pendente(hoje.plusDays(7))); assertTrue("atrasada", t.pendente(hoje.plusDays(9)))
        val feita = t.comValor(hoje, 1.0)
        assertFalse(feita.pendente(hoje.plusDays(8)))
        assertEquals(listOf(feita), listOf(feita).noPainel(hoje))
        assertTrue(listOf(feita).noPainel(hoje.plusDays(1)).isEmpty())
        assertEquals(listOf(feita), listOf(feita).tarefasFeitas(hoje.plusDays(1)))
        assertEquals(listOf(h(2)), listOf(t, h(2)).comEstatisticas())
        assertEquals(listOf(feita), lerJson(listOf(feita).paraJson(), hoje))
        assertThrows(Exception::class.java) { emptyList<Habito>().salvar(t.copy(data = null)) }
    }

    @Test fun `le o backup da versao 2 sem os campos novos`() {
        val raiz = org.json.JSONObject(listOf(h()).paraJson()).put("versao", 2)
        raiz.getJSONArray("habitos").getJSONObject(0).apply { remove("dias"); remove("data") }
        assertEquals(listOf(h()), lerJson(raiz.toString(), hoje))
    }

    @Test fun `mes conta dias feitos e sequencia separados`() {
        val l = h(inicio = 40).copy(valores = dias(0, 1, 3, 10, 22, 23, 24, 30))
        assertEquals("1 e 2 de dezembro entram; 30/11 e 24/11 não", 6, l.feitosNoMes(hoje))
        assertEquals(2, l.sequencia(hoje).atual)
        assertEquals(1, h().copy(valores = dias(0)).feitosNoMes(hoje))
        assertEquals("largar conta dia limpo desde o começo", 5, h(inicio = 4).copy(tipo = Tipo.LARGAR).feitosNoMes(hoje))
    }

    @Test fun `campo de emoji so aceita emoji`() {
        listOf("😀", "👍🏽", "👨‍👩‍👧‍👦", "🇧🇷", "❤️", "1️⃣", "⭐", "⌚", "🏴󠁧󠁢󠁥󠁮󠁧󠁿", "🏋️‍♀️").forEach { assertEquals(it, ultimoEmoji(it)); assertEquals(it, ultimoEmoji("a😺$it")) }
        listOf("", "abc", "Ler 5", "123", "çã", " ", "#", "©").forEach { assertEquals(null, ultimoEmoji(it)) }
        assertEquals("texto antigo no lugar do emoji vira estrela", "⭐", lerJson(listOf(h().copy(emoji = "oi")).paraJson(), hoje).single().emoji)
    }

    @Test fun `demanda aparece no lugar da lista do que mudou`() {
        val acao = """{"acao":"marcar","id":1,"nome":"Hábito 1","dia":"2026-12-2%d","valor":1}"""
        val p = pedido(acao.format(1), acao.format(2))
        assertEquals("Marcado: Hábito 1.", listOf(h()).atender(p, hoje).second)
        assertEquals("adicionar o hábito Beber água", listOf(h()).atender(p.replaceFirst("{", """{"demanda":"adicionar o hábito Beber água","""), hoje).second)
    }

    private fun pedido(vararg acoes: String) = """{"app":"cadence-pedido","versao":1,"acoes":[${acoes.joinToString()}]}"""

    @Test fun `pedido cria edita marca e apaga`() {
        val base = listOf(h(3).copy(nome = "Ler", valores = dias(1), notas = mapOf(hoje to "n")))
        val (l, dito) = base.atender(pedido(
            """{"acao":"criar","habito":{"nome":"Estudar IA","emoji":"🤖","ritmo":"DIAS","dias":[4],"lembretes":[{"minutos":1200,"dias":[4]}]}}""",
            """{"acao":"criar","habito":{"nome":"Pagar conta","ritmo":"UMA_VEZ","data":"2026-12-31"}}""",
            """{"acao":"criar","habito":{"nome":"Refrigerante","tipo":"LARGAR"}}""",
            """{"acao":"editar","id":3,"nome":"Ler","campos":{"nome":"Ler 5 páginas"}}""",
            """{"acao":"marcar","id":3,"nome":"Ler 5 páginas","dia":"2026-12-24","valor":1}""",
        ), hoje)
        assertEquals(listOf(3, 4, 5, 6), l.map { it.id })
        assertEquals("histórico e nota ficam", base[0].copy(nome = "Ler 5 páginas").comValor(hoje, 1.0), l[0])
        assertEquals(setOf(4), l[1].dias); assertEquals(listOf(Lembrete(1200, setOf(4))), l[1].lembretes)
        assertEquals(LocalDate.of(2026, 12, 31), l[2].data); assertEquals(Tipo.LARGAR, l[3].tipo)
        assertTrue(dito.startsWith("Criado: Estudar IA."))
        assertEquals(l - l[1], l.atender(pedido("""{"acao":"apagar","id":4,"nome":"Estudar IA"}"""), hoje).first)
    }

    @Test fun `pedido errado nao muda nada`() {
        val bom = """{"acao":"criar","habito":{"nome":"A"}}"""
        listOf(
            """{"acao":"criar","habito":{}}""", """{"acao":"criar","habito":{"nome":"B","valores":{}}}""", """{"acao":"criar","habito":{"nome":"B","id":1}}""",
            """{"acao":"criar","habito":{"nome":"B","ritmo":"UMA_VEZ"}}""", """{"acao":"apagar","id":1,"nome":"Outro"}""", """{"acao":"explodir","id":1,"nome":"Hábito 1"}""",
            """{"acao":"marcar","id":1,"nome":"Hábito 1","dia":"2026-12-25","valor":1}""",
        ).forEach { assertThrows(it, Exception::class.java) { listOf(h()).atender(pedido(bom, it), hoje) } }
        assertThrows(Exception::class.java) { listOf(h()).atender("""{"app":"habitos","versao":1,"acoes":[$bom]}""", hoje) }
    }

    @Test fun `pedido na nuvem e aplicado uma vez e respondido`() {
        val drive = linkedMapOf<String, Pair<String, String>>(
            "b" to ("cadence-pedido_0002.json" to "dois"), "a" to ("cadence-pedido_0001.json" to "um"),
            "c" to ("cadence-pedido_0003.json" to "ruim"), "d" to ("cadence-pedido_0000.json" to "velho"), "e" to ("cadence_x_y_2026-12-24.json" to "copia"),
        )
        val original = Nuvem.http
        Nuvem.http = { metodo, url, _, _, corpo ->
            val id = url.substringAfter("files/", "").substringBefore('?')
            when (metodo) {
                "GET" -> if (id.isNotEmpty()) drive.getValue(id).second else """{"files":[${drive.entries.joinToString { """{"id":"${it.key}","name":"${it.value.first}"}""" }}]}"""
                "POST" -> { val n = Regex("cadence-resposta_[^\"]*json").find(corpo!!)!!.value; drive[n] = n to corpo; "" }
                else -> { drive.remove(id); "" }
            }
        }
        try {
            val vistos = mutableListOf<String>()
            val feitos = Nuvem.atender("t", { it == "0000" }) { _, t -> vistos += t; require(t != "ruim") { "defeito" }; "Criado: $t." }
            assertEquals(listOf("um", "dois", "ruim"), vistos)
            assertEquals(listOf("Criado: um.", "Criado: dois."), feitos)
            assertEquals(setOf("e", "cadence-resposta_0001.json", "cadence-resposta_0002.json", "cadence-resposta_0003.json"), drive.keys)
            assertTrue("defeito" in drive.getValue("cadence-resposta_0003.json").second)
        } finally { Nuvem.http = original }
    }

    /** O Android da Xiaomi ignora o peso de fonte variável e mostra a letra fina demais para ler. */
    @Test fun `meta pela metade acende so parte da joia`() {
        assertEquals(listOf(0, 1, 4, 7, 8), listOf(0f, .01f, .5f, .99f, 1f).map { facetas(it) })
    }

    @Test fun `nenhuma fonte e variavel`() {
        val fontes = java.io.File("src/main/res/font").listFiles()!!
        assertTrue(fontes.size >= 5)
        fontes.forEach { f ->
            val b = f.readBytes()
            val tabelas = (0 until ((b[4].toInt() and 255) shl 8 or (b[5].toInt() and 255))).map { String(b, 12 + it * 16, 4, Charsets.US_ASCII) }
            assertFalse("${f.name} é variável", "fvar" in tabelas)
        }
    }

    /** Letra sobre as caixas preenchidas: contraste mínimo de 4,5 (WCAG AA) nos três temas. */
    @Test fun `texto sobre caixa preenchida tem contraste`() {
        fun luz(c: androidx.compose.ui.graphics.Color) = listOf(c.red to .2126, c.green to .7152, c.blue to .0722)
            .sumOf { (v, p) -> p * if (v <= .03928f) v / 12.92 else Math.pow((v + .055) / 1.055, 2.4) }
        fun contraste(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) =
            listOf(luz(a), luz(b)).sorted().let { (x, y) -> (y + .05) / (x + .05) }
        listOf(TemaApp.CLARO, TemaApp.ESCURO, TemaApp.PRETO).map { coresDe(it, false) }.forEach { c ->
            assertTrue(contraste(c.sobreLatao, c.latao) >= 7)
            listOf(c.texto, c.apoio, c.acao, c.erro).forEach { assertTrue(contraste(it, c.fundo) >= 4.5 && contraste(it, c.cartao) >= 4.5) }
            CORES_DE_HABITO.indices.forEach { assertTrue(contraste(c.sobreHabito, c.habito(it)) >= 4.5); assertTrue("carta $it", contraste(c.sobreHabito, c.carta(it)) >= 4.5) }
        }
    }

    /**
     * Com outro nome interno, o Android trata como outro app: não atualiza por cima e o login do Google para.
     * Só mudar com o ok do Gabriel, junto com a credencial no Google Cloud e o registro de desenvolvedor.
     */
    @Test fun `nome interno nunca muda sozinho`() {
        val gradle = java.io.File("build.gradle.kts").readText()
        assertTrue("applicationId = \"com.gabrielneto.cadence\"" in gradle)
        assertFalse("applicationIdSuffix" in gradle)
    }
}
