package com.gabrielneto.cadence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Abusos pensados: um backup ou um pedido feito de má-fé não pode travar nem fechar o app.
 * Um dado ruim que entrasse ficaria gravado, e o app travaria toda vez que abrisse.
 */
class SegurancaTest {
    private val hoje = LocalDate.of(2026, 12, 24)
    private val bom = Habito(1, "Ler", criadoEm = hoje)
    private fun recusa(h: Habito, porque: String) =
        assertThrows(porque, Exception::class.java) { lerJson(listOf(h).paraJson(), hoje) }

    private fun pedido(acao: String) = """{"app":"cadence-pedido","versao":1,"acoes":[$acao]}"""

    @Test(timeout = 20_000) fun `data absurda nao trava as contas`() {
        listOf("-999999999-01-01", "0001-01-01").forEach { d -> recusa(bom.copy(criadoEm = LocalDate.parse(d)), "criado em $d") }
        recusa(bom.copy(valores = mapOf(LocalDate.of(1, 1, 1) to 1.0)), "registro no ano 1")
        recusa(bom.copy(notas = mapOf(LocalDate.of(1, 1, 1) to "x")), "nota no ano 1")
        recusa(bom.copy(ritmo = Ritmo.UMA_VEZ, data = LocalDate.of(999999, 1, 1)), "tarefa no ano 999999")
        assertThrows(Exception::class.java) { listOf(bom).atender(pedido("""{"acao":"marcar","id":1,"nome":"Ler","dia":"0001-01-01","valor":1}"""), hoje) }
    }

    @Test fun `numero absurdo e recusado`() {
        recusa(bom.copy(meta = 1e300), "meta gigante")
        recusa(bom.copy(passo = 1e300), "passo gigante")
        recusa(bom.copy(valores = mapOf(hoje to 1e300)), "registro gigante")
        recusa(bom.copy(metaSequencia = Int.MAX_VALUE), "meta de sequência gigante")
        val texto = listOf(bom).paraJson()
        assertTrue("\"meta\": 1" in texto)
        assertThrows(Exception::class.java) { lerJson(texto.replace("\"meta\": 1", "\"meta\": \"Infinity\""), hoje) }
        // Somar sem parar também não pode passar do limite nem fechar o app.
        var h = bom.copy(registro = Registro.CONTAGEM, passo = VALOR_MAXIMO, meta = VALOR_MAXIMO)
        repeat(3) { h = h.tocar(hoje) }
        assertEquals(VALOR_MAXIMO, h.valor(hoje), 0.0)
    }

    /** O id vira código de alarme e de notificação: negativo ou perto do limite se confunde com outro. */
    @Test fun `id fora da faixa e recusado`() {
        listOf(-1, 0, Int.MAX_VALUE, 300_000_000).forEach { recusa(bom.copy(id = it), "id $it") }
    }

    @Test fun `texto gigante e recusado`() {
        val x = "x".repeat(20_000)
        listOf(bom.copy(nome = x), bom.copy(descricao = x), bom.copy(unidade = x), bom.copy(categoria = x), bom.copy(notas = mapOf(hoje to x)))
            .forEach { recusa(it, "texto gigante") }
        assertThrows(Exception::class.java) { listOf(bom).atender(pedido("""{"acao":"editar","id":1,"nome":"Ler","campos":{"nome":"$x"}}"""), hoje) }
    }

    @Test fun `habitos demais e acoes demais sao recusados`() {
        assertThrows(Exception::class.java) { lerJson((1..2000).map { bom.copy(id = it) }.paraJson(), hoje) }
        val muitas = (1..500).joinToString(",") { """{"acao":"criar","habito":{"nome":"H$it"}}""" }
        assertThrows(Exception::class.java) { emptyList<Habito>().atender(pedido(muitas), hoje) }
    }

    /** O leitor de JSON do Android entra num colchete por vez: milhares deles esgotam a memória e fecham o app. */
    @Test fun `colchetes sem fim sao recusados antes de ler`() {
        val fundo = "[".repeat(100_000)
        listOf<(String) -> Unit>({ lerJson(it, hoje) }, { listOf(bom).atender(it, hoje) }).forEach { ler ->
            val e = assertThrows(IllegalArgumentException::class.java) { ler("""{"app":"habitos","versao":3,"habitos":$fundo""") }
            assertTrue("${e.message}", "aninhado" in e.message!!)
        }
        // Colchete dentro de um texto é só texto.
        val nota = bom.copy(notas = mapOf(hoje to "[[[[{{{{ \"[[[[\\\" ".repeat(20)))
        assertEquals(listOf(nota.copy(notas = mapOf(hoje to nota.notas.getValue(hoje)))), lerJson(listOf(nota).paraJson(), hoje))
    }

    @Test fun `leitura para no limite de tamanho`() {
        val infinito = object : java.io.InputStream() { override fun read() = 'x'.code; override fun read(b: ByteArray, de: Int, n: Int) = n.also { b.fill(120, de, de + n) } }
        assertThrows(Exception::class.java) { infinito.lerTexto() }
        assertEquals("olá", "olá".byteInputStream().lerTexto())
    }

    /** O envio separa as partes com um texto fixo. Um hábito com esse texto no nome não pode abrir uma parte nova. */
    @Test fun `nome com o separador do envio continua sendo so nome`() {
        val mau = bom.copy(nome = "x\r\n--cadence-divisa--\r\n", notas = mapOf(hoje to "\r\n--cadence-divisa\r\nContent-Type: text/html\r\n\r\n"))
        val json = listOf(mau).paraJson()
        assertFalse(json.lineSequence().any { it.startsWith("--") })
        assertEquals(listOf(mau), lerJson(json, hoje))
    }

    @Test fun `texto com cara de html ou de codigo volta igual`() {
        val mau = bom.copy(nome = "<script>alert(1)</script>", descricao = "'; DROP TABLE x;--", categoria = "../../etc")
        assertEquals(listOf(mau), lerJson(listOf(mau).paraJson(), hoje))
    }

    /** Regra do Gabriel: a ponte com o Claude guarda o acesso ao Google e nunca entra neste repositório. */
    @Test fun `ponte com o claude fica fora do repositorio`() {
        val raiz = java.io.File("..").canonicalFile
        val achados = raiz.walkTopDown().onEnter { it.name !in setOf("build", ".gradle", ".kotlin", ".git", ".idea") }
            .filter { it.extension == "dpapi" || it.name.startsWith("ponte") || it.name == "cadence-ponte" }.map { it.name }.toList()
        assertEquals(emptyList<String>(), achados)
        assertTrue("not in this repository, on purpose" in java.io.File(raiz, "README.md").readText())
    }

    /** Nada que abra o acesso do Gabriel pode ir para o repositório público. */
    @Test fun `nenhum segredo caminho do pc ou dado pessoal no projeto`() {
        val raiz = java.io.File("..").canonicalFile
        val padroes = listOf(
            "AIza[0-9A-Za-z_-]{20,}", "-----BEGIN", "gh[pousr]_[A-Za-z0-9]{20,}", "ya29\\.", "GOCSPX-", "[0-9]{6,}-[a-z0-9]{20,}\\.apps\\.googleusercontent",
            "[A-Za-z0-9._%+-]+@(gmail|hotmail|outlook)\\.", "[Uu]sers[/\\\\]+[A-Z][a-z]+", "\\b[0-9]{3}\\.[0-9]{3}\\.[0-9]{3}-[0-9]{2}\\b",
        ).map(::Regex)
        val fora = setOf("build", ".gradle", ".kotlin", ".git", ".idea")
        val ignorados = java.io.File(raiz, ".gitignore").readLines()
        listOf("local.properties", "*.jks", "*.keystore", "chave.properties", "*.log", ".env", "*.dpapi", "*.apk").forEach { assertTrue(".gitignore sem $it", it in ignorados) }
        raiz.walkTopDown().onEnter { it.name !in fora }.filter { it.isFile && it.name != "local.properties" && it.extension in setOf("kt", "kts", "xml", "md", "txt", "properties", "yml") && it.name != "SegurancaTest.kt" }.forEach { f ->
            val t = f.readText()
            padroes.forEach { p -> assertFalse("${f.name}: ${p.pattern}", p.containsMatchIn(t)) }
        }
    }
}
