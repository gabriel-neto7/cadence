package com.gabrielneto.cadence

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

// O que o dono do app pede ao Claude no computador chega aqui como um arquivo na pasta do Cadence no Drive.

/** Campos que um pedido pode definir. O id e o histórico só mudam por dentro do app ou por "marcar". */
private val CAMPOS = setOf(
    "nome", "descricao", "emoji", "cor", "tipo", "registro", "meta", "unidade", "passo", "ritmo", "vezes",
    "dias", "data", "metaSequencia", "categoria", "lembretes",
)

private fun Habito.com(campos: JSONObject): Habito {
    val raiz = JSONObject(listOf(this).paraJson())
    val o = raiz.getJSONArray("habitos").getJSONObject(0)
    campos.keys().forEach { k ->
        require(k in CAMPOS) { "Campo desconhecido: $k" }
        o.put(k, campos.get(k))
    }
    return lerJson(raiz.toString()).single()
}

/** Aplica um pedido inteiro ou, se algo estiver errado, lança um erro e não aplica nada. */
fun List<Habito>.atender(texto: String, hoje: LocalDate): Pair<List<Habito>, String> {
    conferirNiveis(texto)
    val raiz = JSONObject(texto)
    require(raiz.getString("app") == "cadence-pedido" && raiz.getInt("versao") == 1) { "Pedido de outra versão" }
    val acoes = raiz.getJSONArray("acoes")
    require(acoes.length() in 1..MAX_ACOES) { "Pedido vazio ou com ações demais" }
    var lista = this
    require(size + acoes.length() <= MAX_HABITOS) { "Hábitos demais" }
    val textos = (0 until acoes.length()).map { i ->
        val a = acoes.getJSONObject(i)
        val acao = a.getString("acao")
        if (acao == "criar") {
            val campos = a.getJSONObject("habito")
            require(campos.optString("nome").isNotBlank()) { "O nome é obrigatório" }
            val h = Habito(lista.proximoId(), "novo", cor = lista.size, criadoEm = hoje).com(campos)
            lista = lista.salvar(h)
            return@map "Criado: ${h.nome}."
        }
        // O nome vai junto do id: se não baterem, a lista mudou e o pedido está velho.
        val h = lista.find { it.id == a.getInt("id") && it.nome == a.getString("nome") }
        requireNotNull(h) { "Não achei ${a.getString("nome")}" }
        when (acao) {
            "editar" -> { lista = lista.salvar(h.com(a.getJSONObject("campos"))); "Mudado: ${h.nome}." }
            "marcar" -> {
                val dia = LocalDate.parse(a.getString("dia"))
                require(dia in DIAS_VALIDOS) { "Dia fora do calendário do app" }
                require(dia <= hoje) { "Não dá para marcar um dia que ainda não chegou" }
                lista = lista.salvar(h.comValor(dia, a.getDouble("valor"))); "Marcado: ${h.nome}."
            }
            "arquivar" -> { lista = lista.salvar(h.copy(arquivado = true)); "Arquivado: ${h.nome}." }
            "restaurar" -> { lista = lista.salvar(h.copy(arquivado = false)); "Restaurado: ${h.nome}." }
            "apagar" -> { lista = lista.filter { it.id != h.id }; "Apagado: ${h.nome}." }
            else -> throw IllegalArgumentException("Ação desconhecida: $acao")
        }
    }
    // A demanda é o que a pessoa pediu, em palavras. Sem ela, vale a lista do que mudou.
    return lista to raiz.optString("demanda").trim().take(MAX_TEXTO).ifEmpty { textos.distinct().joinToString(" ") }
}

fun aplicarPedido(contexto: Context, pedido: String, texto: String): String {
    var antes = emptyList<Habito>()
    var dito = ""
    Repositorio.mudar { l -> antes = l; l.atender(texto, LocalDate.now()).also { dito = it.second }.first }
    Ajustes.anotarAplicado(pedido)
    // Refaz os lembretes só do que mudou.
    val depois = Repositorio.habitos.value
    (antes - depois.toSet()).forEach { cancelar(contexto, it.id) }
    (depois - antes.toSet()).forEach { agendar(contexto, it) }
    return dito
}
