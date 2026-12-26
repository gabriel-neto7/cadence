package com.gabrielneto.cadence

import java.io.InputStream
import java.time.LocalDate

// Limites do que entra no app por arquivo, pelo Drive ou por pedido. São bem maiores do que a tela deixa digitar:
// servem para barrar arquivo estragado ou feito de má-fé, que travaria o app toda vez que ele abrisse.

const val VALOR_MAXIMO = 1e9
const val MAX_HABITOS = 1_000
const val MAX_ACOES = 100
const val MAX_TEXTO = 2_000
private const val MAX_BYTES = 8 * 1024 * 1024
private const val MAX_NIVEIS = 20

/** As contas passam por todos os dias desde o começo do hábito: um começo no ano 1 esgota a memória. */
val DIAS_VALIDOS: ClosedRange<LocalDate> = LocalDate.of(2000, 1, 1)..LocalDate.of(2199, 12, 31)

/** O id vira código de alarme (id * 10) e número de notificação; os negativos são dos avisos do app. */
val IDS_VALIDOS = 1..200_000_000

/** Lê um texto de fora do app sem deixar um arquivo gigante tomar a memória. */
fun InputStream.lerTexto(): String {
    val saida = java.io.ByteArrayOutputStream()
    val parte = ByteArray(16 * 1024)
    while (true) {
        val n = read(parte)
        if (n < 0) return saida.toString("UTF-8")
        saida.write(parte, 0, n)
        require(saida.size() <= MAX_BYTES) { "Arquivo grande demais" }
    }
}

/** O leitor de JSON do Android chama a si mesmo a cada colchete aberto. Com milhares deles, o app fecha. */
fun conferirNiveis(json: String) {
    var nivel = 0
    var emTexto = false
    var pular = false
    json.forEach { c ->
        when {
            pular -> pular = false
            emTexto -> if (c == '\\') pular = true else if (c == '"') emTexto = false
            c == '"' -> emTexto = true
            c == '[' || c == '{' -> require(++nivel <= MAX_NIVEIS) { "Arquivo aninhado demais" }
            c == ']' || c == '}' -> nivel--
        }
    }
}
