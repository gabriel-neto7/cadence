package com.gabrielneto.cadence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Confere o BUGS.md, para a regra não depender de alguém lembrar dela. */
class BugsTest {
    private val testes = File("src/test").walkTopDown().filter { it.extension == "kt" }
        .flatMap { Regex("@Test[^\\n]*fun `([^`]+)`").findAll(it.readText()).map { m -> m.groupValues[1] } }.toSet()

    private fun linhas(texto: String, titulo: String) = texto.substringAfter("## $titulo\n", "").substringBefore("\n## ")
        .lines().filter { it.matches(Regex("\\| *\\d+ *\\|.*")) }.map { l -> l.trim('|', ' ').split(" | ").map { it.trim() } }

    private fun conferir(texto: String): Int {
        val corrigidos = linhas(texto, "Corrigidos")
        val abertos = linhas(texto, "Abertos")
        corrigidos.forEach { c ->
            require(c.size == 7 && c.none { it.isBlank() }) { "Bug ${c[0]}: preencha todas as colunas" }
            require(c[6].trim('`') in testes) { "Bug ${c[0]}: não existe o teste ${c[6]}" }
        }
        abertos.forEach { a -> require("seguran" !in a[2].lowercase()) { "Bug ${a[0]}: falha de segurança só aparece depois de corrigida" } }
        val numeros = (corrigidos + abertos).map { it[0].toInt() }
        require(numeros.toSet().size == numeros.size) { "Número de bug repetido" }
        return numeros.size
    }

    @Test fun `todo bug registrado tem um teste`() {
        assertTrue(conferir(File("../BUGS.md").readText().replace("\r\n", "\n")) >= 10)
    }

    @Test fun `registro errado de bug e recusado`() {
        val bom = "| 1 | 2026-12-26 | dados | errado | certo | 2.0.7 | `resumo do ano` |"
        assertEquals(1, conferir("## Corrigidos\n$bom\n"))
        listOf(
            "## Corrigidos\n${bom.replace("resumo do ano", "teste que nao existe")}\n",
            "## Corrigidos\n${bom.replace("certo", " ")}\n",
            "## Corrigidos\n$bom\n$bom\n",
            "## Corrigidos\n$bom\n\n## Abertos\n| 2 | 2026-12-26 | Segurança | errado | certo |\n",
        ).forEach { assertThrows(it, IllegalArgumentException::class.java) { conferir(it) } }
    }

    /** Regra do Gabriel: versão com teste reprovado não sai, nem o commit entra. */
    @Test fun `apk e commit dependem dos testes`() {
        val gradle = File("build.gradle.kts").readText()
        assertTrue(Regex("\"packageRelease\"[^\n]*dependsOn\\(\"testDebugUnitTest\"\\)").containsMatchIn(gradle))
        assertTrue("testDebugUnitTest" in File("../.githooks/pre-commit").readText())
    }
}
