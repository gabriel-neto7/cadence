package com.gabrielneto.cadence

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZonedDateTime

const val MAX_LEMBRETES = 3
val TODOS_OS_DIAS = (1..7).toSet()
private const val VERSAO_ARQUIVO = 3

enum class Tipo { CRIAR, LARGAR }
enum class Registro { SIM_NAO, CONTAGEM, MEDIDA }
/** DIAS: nos dias da semana escolhidos. UMA_VEZ: tarefa com data, que some do painel no dia seguinte ao de feita. */
enum class Ritmo { DIARIO, INTERVALO, SEMANA, MES, DIAS, UMA_VEZ }

/** Dias: 1 = segunda, 7 = domingo. */
data class Lembrete(val minutos: Int, val dias: Set<Int> = TODOS_OS_DIAS)

data class Habito(
    val id: Int,
    val nome: String,
    val descricao: String = "",
    val emoji: String = "⭐",
    val cor: Int = 0,
    val tipo: Tipo = Tipo.CRIAR,
    val registro: Registro = Registro.SIM_NAO,
    /** Em CRIAR é o mínimo do dia; em LARGAR, o máximo permitido. */
    val meta: Double = 1.0,
    val unidade: String = "",
    /** Quanto cada toque soma. */
    val passo: Double = 1.0,
    val ritmo: Ritmo = Ritmo.DIARIO,
    /** INTERVALO: a cada N dias. SEMANA e MES: N vezes no período. */
    val vezes: Int = 1,
    val metaSequencia: Int? = null,
    val lembretes: List<Lembrete> = emptyList(),
    val categoria: String = "",
    val arquivado: Boolean = false,
    val criadoEm: LocalDate = LocalDate.now(),
    val valores: Map<LocalDate, Double> = emptyMap(),
    val notas: Map<LocalDate, String> = emptyMap(),
    /** Só em DIAS. 1 = segunda, 7 = domingo. */
    val dias: Set<Int> = TODOS_OS_DIAS,
    /** Só em UMA_VEZ. */
    val data: LocalDate? = null,
) {
    val inicio: LocalDate = valores.keys.minOrNull()?.let { minOf(it, criadoEm) } ?: criadoEm
    val limite: Double get() = if (registro == Registro.SIM_NAO) 0.0 else meta

    fun valor(dia: LocalDate) = valores[dia] ?: 0.0

    fun feitoEm(dia: LocalDate, hoje: LocalDate = LocalDate.now()): Boolean = when (tipo) {
        Tipo.CRIAR -> valor(dia) >= if (registro == Registro.SIM_NAO) 1.0 else meta
        Tipo.LARGAR -> dia in inicio..hoje && valor(dia) <= limite
    }

    val tarefa: Boolean get() = ritmo == Ritmo.UMA_VEZ

    /** Dia em que a tarefa foi feita, ou null. */
    fun feitaEm(hoje: LocalDate): LocalDate? = if (!tarefa) null else valores.keys.filter { feitoEm(it, hoje) }.minOrNull()

    /** Quanto do dia está completo, de 0 a 1. */
    fun fracao(dia: LocalDate, hoje: LocalDate = LocalDate.now()): Float = when {
        feitoEm(dia, hoje) -> 1f
        tipo == Tipo.LARGAR || registro == Registro.SIM_NAO -> 0f
        else -> (valor(dia) / meta).toFloat().coerceIn(0f, 1f)
    }

    fun comValor(dia: LocalDate, valor: Double) = copy(
        valores = if (valor <= 0 || dia !in DIAS_VALIDOS) valores - dia
        else valores + (dia to BigDecimal(valor.coerceAtMost(VALOR_MAXIMO)).setScale(3, RoundingMode.HALF_UP).toDouble()),
    )

    /** O que um toque faz: liga e desliga no sim ou não, soma nos outros. */
    fun tocar(dia: LocalDate) = when {
        registro != Registro.SIM_NAO -> comValor(dia, valor(dia) + passo)
        valor(dia) > 0 -> comValor(dia, 0.0)
        else -> comValor(dia, 1.0)
    }

    fun comNota(dia: LocalDate, texto: String) =
        copy(notas = if (texto.isBlank() || dia !in DIAS_VALIDOS) notas - dia else notas + (dia to texto.trim()))
}

private fun ehEmoji(c: Int) = c in 0x1F000..0x1FAFF || c in 0x2600..0x27BF || c in 0x2300..0x23FF || c in 0x2B00..0x2BFF

/** O último emoji de um texto, inteiro: com tom de pele, bandeira e família. Null se só houver letras. */
fun ultimoEmoji(texto: String): String? {
    val partes = mutableListOf<MutableList<Int>>()
    texto.codePoints().toArray().forEach { c ->
        val p = partes.lastOrNull()
        val bandeira = c in 0x1F1E6..0x1F1FF && p?.size == 1 && p[0] in 0x1F1E6..0x1F1FF
        val junta = c == 0x200D || c == 0xFE0F || c == 0x20E3 || c in 0x1F3FB..0x1F3FF || c in 0xE0020..0xE007F
        if (p != null && (junta || bandeira || p.last() == 0x200D)) p += c else partes += mutableListOf(c)
    }
    // Símbolos como ▶️, ©️ e 1️⃣ só são emoji com a marca que vem depois deles.
    return partes.lastOrNull { p -> ehEmoji(p[0]) || (p.size > 1 && (0xFE0F in p || 0x20E3 in p)) }?.joinToString("") { String(Character.toChars(it)) }
}

fun List<Habito>.ativos() = filter { !it.arquivado }
/** O que aparece no painel e nos widgets: os ativos, sem as tarefas feitas em outro dia. */
fun List<Habito>.noPainel(hoje: LocalDate) = ativos().filter { h -> h.feitaEm(hoje)?.let { it >= hoje } ?: true }
fun List<Habito>.tarefasFeitas(hoje: LocalDate) = ativos() - noPainel(hoje).toSet()
/** Tarefa não tem sequência nem constância. */
fun List<Habito>.comEstatisticas() = ativos().filter { !it.tarefa }
fun List<Habito>.trocar(id: Int, mudar: (Habito) -> Habito) = map { if (it.id == id) mudar(it) else it }
fun List<Habito>.proximoId() = (maxOfOrNull { it.id } ?: 0) + 1

fun List<Habito>.salvar(novo: Habito): List<Habito> {
    validar(novo)
    return if (none { it.id == novo.id }) this + novo else trocar(novo.id) { novo }
}

/** Põe os ativos na ordem pedida. Os arquivados ficam no fim. */
fun List<Habito>.naOrdem(ids: List<Int>) = sortedBy { h -> ids.indexOf(h.id).let { if (it < 0) Int.MAX_VALUE else it } }

private fun validar(h: Habito) {
    require(h.id in IDS_VALIDOS) { "Número do hábito inválido" }
    require(h.nome.isNotBlank()) { "O nome é obrigatório" }
    require((listOf(h.nome, h.descricao, h.emoji, h.unidade, h.categoria) + h.notas.values).all { it.length <= MAX_TEXTO }) { "Texto longo demais" }
    require(h.meta > 0 && h.meta <= VALOR_MAXIMO && h.passo > 0 && h.passo <= VALOR_MAXIMO) { "Meta e passo precisam ser maiores que zero e menores que um bilhão" }
    require((h.valores.keys + h.notas.keys + h.criadoEm + listOfNotNull(h.data)).all { it in DIAS_VALIDOS }) { "Data fora do calendário do app" }
    require(h.dias.isNotEmpty() && TODOS_OS_DIAS.containsAll(h.dias)) { "Dias da semana inválidos" }
    require(!h.tarefa || (h.data != null && h.tipo == Tipo.CRIAR)) { "Tarefa precisa de data" }
    require(h.vezes in 1..366) { "Frequência inválida" }
    require(h.lembretes.size <= MAX_LEMBRETES) { "Lembretes demais" }
    require(h.lembretes.all { it.minutos in 0..1439 && it.dias.isNotEmpty() && TODOS_OS_DIAS.containsAll(it.dias) }) { "Lembrete inválido" }
    require(h.metaSequencia == null || h.metaSequencia in 1..100_000) { "Meta de sequência inválida" }
    require(h.valores.values.all { it > 0 && it <= VALOR_MAXIMO }) { "Registro inválido" }
}

fun proximoDisparo(agora: ZonedDateTime, lembrete: Lembrete): ZonedDateTime = (0L..7L).asSequence()
    .map { agora.toLocalDate().plusDays(it) }
    .filter { it.dayOfWeek.value in lembrete.dias }
    .map { it.atTime(lembrete.minutos / 60, lembrete.minutos % 60).atZone(agora.zone) }
    .first { it.isAfter(agora) }

fun horaTexto(minutos: Int) = "%02d:%02d".format(minutos / 60, minutos % 60)

/** 2.0 vira "2" e 7.5 vira "7,5". */
fun numero(v: Double): String =
    BigDecimal(v).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')

fun lerNumero(texto: String): Double? = texto.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it <= VALOR_MAXIMO }

fun List<Habito>.paraJson(): String = JSONObject()
    .put("app", "habitos")
    .put("versao", VERSAO_ARQUIVO)
    .put("habitos", JSONArray().also { lista ->
        forEach { h ->
            lista.put(
                JSONObject()
                    .put("id", h.id).put("nome", h.nome).put("descricao", h.descricao)
                    .put("emoji", h.emoji).put("cor", h.cor)
                    .put("tipo", h.tipo.name).put("registro", h.registro.name)
                    .put("meta", h.meta).put("unidade", h.unidade).put("passo", h.passo)
                    .put("ritmo", h.ritmo.name).put("vezes", h.vezes)
                    .put("dias", JSONArray(h.dias.sorted())).put("data", h.data?.toString() ?: JSONObject.NULL)
                    .put("metaSequencia", h.metaSequencia ?: JSONObject.NULL)
                    .put("categoria", h.categoria).put("arquivado", h.arquivado)
                    .put("criadoEm", h.criadoEm.toString())
                    .put("lembretes", JSONArray().also { l ->
                        h.lembretes.forEach { l.put(JSONObject().put("minutos", it.minutos).put("dias", JSONArray(it.dias.sorted()))) }
                    })
                    .put("valores", JSONObject().also { o -> h.valores.toSortedMap().forEach { (d, v) -> o.put(d.toString(), v) } })
                    .put("notas", JSONObject().also { o -> h.notas.toSortedMap().forEach { (d, n) -> o.put(d.toString(), n) } })
            )
        }
    })
    .toString(1)

/** Lê backups do antigo Hábitos 1.0 e do Cadence. O campo "app" continua "habitos" nos dois. Lança exceção se o arquivo não for válido. */
fun lerJson(texto: String, hoje: LocalDate = LocalDate.now()): List<Habito> {
    conferirNiveis(texto)
    val raiz = JSONObject(texto)
    require(raiz.getString("app") == "habitos") { "Arquivo de outro app" }
    val versao = raiz.getInt("versao")
    require(versao in 1..VERSAO_ARQUIVO) { "Backup de uma versão mais nova" }
    val lista = raiz.getJSONArray("habitos")
    require(lista.length() <= MAX_HABITOS) { "Hábitos demais" }
    val habitos = (0 until lista.length()).map { i ->
        val o = lista.getJSONObject(i)
        if (versao == 1) lerV1(o, i, hoje) else lerV2(o)
    }
    habitos.forEach(::validar)
    require(habitos.map { it.id }.toSet().size == habitos.size) { "Hábitos repetidos" }
    return habitos
}

private fun lerV1(o: JSONObject, posicao: Int, hoje: LocalDate): Habito {
    val dias = o.getJSONArray("dias").let { a -> (0 until a.length()).map { LocalDate.parse(a.getString(it)) } }
    return Habito(
        id = o.getInt("id"),
        nome = o.getString("nome"),
        descricao = o.getString("criterio"),
        cor = posicao,
        lembretes = if (o.isNull("lembrete")) emptyList() else listOf(Lembrete(o.getInt("lembrete"))),
        arquivado = o.getBoolean("pausado"),
        criadoEm = dias.minOrNull() ?: hoje,
        valores = dias.associateWith { 1.0 },
    )
}

private fun lerV2(o: JSONObject): Habito {
    fun <T> porDia(chave: String, ler: (JSONObject, String) -> T) =
        o.getJSONObject(chave).let { m -> m.keys().asSequence().associate { LocalDate.parse(it) to ler(m, it) } }
    val lembretes = o.getJSONArray("lembretes")
    return Habito(
        id = o.getInt("id"), nome = o.getString("nome"), descricao = o.getString("descricao"),
        emoji = ultimoEmoji(o.getString("emoji")) ?: "⭐", cor = o.getInt("cor"),
        tipo = Tipo.valueOf(o.getString("tipo")), registro = Registro.valueOf(o.getString("registro")),
        meta = o.getDouble("meta"), unidade = o.getString("unidade"), passo = o.getDouble("passo"),
        ritmo = Ritmo.valueOf(o.getString("ritmo")), vezes = o.getInt("vezes"),
        metaSequencia = if (o.isNull("metaSequencia")) null else o.getInt("metaSequencia"),
        categoria = o.getString("categoria"), arquivado = o.getBoolean("arquivado"),
        criadoEm = LocalDate.parse(o.getString("criadoEm")),
        lembretes = (0 until lembretes.length()).map { i ->
            val l = lembretes.getJSONObject(i)
            val dias = l.getJSONArray("dias")
            Lembrete(l.getInt("minutos"), (0 until dias.length()).map { dias.getInt(it) }.toSet())
        },
        valores = porDia("valores") { m, k -> m.getDouble(k) },
        notas = porDia("notas") { m, k -> m.getString(k) },
        // Não existiam na versão 2 do arquivo.
        dias = o.optJSONArray("dias")?.let { d -> (0 until d.length()).map { d.getInt(it) }.toSet() } ?: TODOS_OS_DIAS,
        data = if (o.isNull("data")) null else LocalDate.parse(o.getString("data")),
    )
}
