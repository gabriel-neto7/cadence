package com.gabrielneto.cadence

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit.DAYS
import kotlin.math.ceil

data class Sequencia(val atual: Int, val melhor: Int, val unidade: String)

fun segunda(dia: LocalDate): LocalDate = dia.minusDays(dia.dayOfWeek.value - 1L)

private fun datas(de: LocalDate, ate: LocalDate) = generateSequence(de) { it.plusDays(1) }.takeWhile { it <= ate }

/** Maior corrida de acertos e a corrida que chega até o fim. O último período em aberto não quebra a atual. */
private fun corridas(acertos: List<Boolean>, ultimoEmAberto: Boolean): Pair<Int, Int> {
    var corrida = 0
    var melhor = 0
    acertos.forEachIndexed { i, ok ->
        if (ok) corrida++ else if (!(ultimoEmAberto && i == acertos.lastIndex)) corrida = 0
        melhor = maxOf(melhor, corrida)
    }
    return corrida to melhor
}

fun Habito.sequencia(hoje: LocalDate): Sequencia {
    if (tipo == Tipo.LARGAR || ritmo == Ritmo.DIARIO) {
        val (a, m) = corridas(datas(inicio, hoje).map { feitoEm(it, hoje) }.toList(), tipo == Tipo.CRIAR)
        return Sequencia(a, m, if (a == 1) "dia" else "dias")
    }
    if (ritmo == Ritmo.DIAS) {
        val marcados = datas(inicio, hoje).filter { it.dayOfWeek.value in dias }.toList()
        val (a, m) = corridas(marcados.map { feitoEm(it, hoje) }, marcados.lastOrNull() == hoje)
        return Sequencia(a, m, "seguidas")
    }
    val feitos = valores.keys.filter { it <= hoje && feitoEm(it, hoje) }.sorted()
    return when (ritmo) {
        Ritmo.UMA_VEZ -> (if (feitos.isEmpty()) 0 else 1).let { Sequencia(it, it, "vez") }
        Ritmo.INTERVALO -> {
            var corrida = 0
            var melhor = 0
            feitos.forEachIndexed { i, d ->
                corrida = if (i > 0 && DAYS.between(feitos[i - 1], d) <= vezes) corrida + 1 else 1
                melhor = maxOf(melhor, corrida)
            }
            val viva = feitos.isNotEmpty() && DAYS.between(feitos.last(), hoje) <= vezes
            Sequencia(if (viva) corrida else 0, melhor, "seguidas")
        }
        Ritmo.SEMANA -> {
            val porSemana = feitos.groupingBy { segunda(it) }.eachCount()
            val semanas = generateSequence(segunda(inicio)) { it.plusWeeks(1) }.takeWhile { it <= hoje }
            val (a, m) = corridas(semanas.map { (porSemana[it] ?: 0) >= vezes }.toList(), true)
            Sequencia(a, m, if (a == 1) "semana" else "semanas")
        }
        else -> {
            val porMes = feitos.groupingBy { YearMonth.from(it) }.eachCount()
            val meses = generateSequence(YearMonth.from(inicio)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(hoje) }
            val (a, m) = corridas(meses.map { (porMes[it] ?: 0) >= vezes }.toList(), true)
            Sequencia(a, m, if (a == 1) "mês" else "meses")
        }
    }
}

/**
 * Constância de 0 a 100. Cada dia puxa a nota 5% para cima ou para baixo,
 * então uma folga depois de um período bom quase não pesa.
 */
fun Habito.constancia(hoje: LocalDate): Int {
    val feitos = valores.keys.filter { feitoEm(it, hoje) }.toSet()
    fun ultimos(dia: LocalDate, n: Int) = (0L until n).count { dia.minusDays(it) in feitos }
    var nota = 0.0
    datas(inicio, hoje).forEach { d ->
        // O dia de hoje ainda está aberto: só conta quando ajuda.
        if (d == hoje && tipo == Tipo.CRIAR && d !in feitos) return@forEach
        if (tipo == Tipo.CRIAR && ritmo == Ritmo.DIAS && d.dayOfWeek.value !in dias) return@forEach
        val x = if (tipo == Tipo.LARGAR) fracao(d, hoje).toDouble() else when (ritmo) {
            Ritmo.DIARIO, Ritmo.DIAS, Ritmo.UMA_VEZ -> fracao(d, hoje).toDouble()
            Ritmo.INTERVALO -> if (ultimos(d, vezes) > 0) 1.0 else 0.0
            Ritmo.SEMANA -> minOf(1.0, ultimos(d, 7) / vezes.toDouble())
            Ritmo.MES -> minOf(1.0, ultimos(d, 30) / vezes.toDouble())
        }
        nota += (x - nota) * 0.05
    }
    return Math.round(nota * 100).toInt()
}

/** Ainda falta fazer hoje? */
fun Habito.pendente(hoje: LocalDate): Boolean {
    if (tipo == Tipo.LARGAR || feitoEm(hoje, hoje)) return false
    val feitos = valores.keys.filter { it <= hoje && feitoEm(it, hoje) }
    return when (ritmo) {
        Ritmo.DIARIO -> true
        Ritmo.DIAS -> hoje.dayOfWeek.value in dias
        // Atrasada continua pendente até ser feita.
        Ritmo.UMA_VEZ -> feitos.isEmpty() && hoje >= data!!
        Ritmo.INTERVALO -> feitos.maxOrNull()?.let { DAYS.between(it, hoje) >= vezes } ?: true
        else -> feitosNoPeriodo(hoje) < vezes
    }
}

/** Quantas vezes já foi feito nesta semana, ou neste mês. */
fun Habito.feitosNoPeriodo(hoje: LocalDate): Int {
    val de = if (ritmo == Ritmo.MES) hoje.withDayOfMonth(1) else segunda(hoje)
    return datas(de, hoje).count { feitoEm(it, hoje) }
}

/** Dias feitos do começo do mês até hoje, em qualquer frequência. */
fun Habito.feitosNoMes(hoje: LocalDate) = datas(hoje.withDayOfMonth(1), hoje).count { feitoEm(it, hoje) }

/** Números de um ano. O total soma quantidades, ou conta dias no sim ou não e nos hábitos de largar. */
data class Resumo(val total: Double, val taxa: Int, val porMes: List<Double>)

fun Habito.resumo(ano: Int, hoje: LocalDate): Resumo {
    val de = maxOf(inicio, LocalDate.of(ano, 1, 1))
    val ate = minOf(hoje, LocalDate.of(ano, 12, 31))
    if (de > ate) return Resumo(0.0, 0, List(12) { 0.0 })
    val soma = registro != Registro.SIM_NAO && tipo == Tipo.CRIAR
    val porMes = DoubleArray(12)
    var feitos = 0
    datas(de, ate).forEach { d ->
        val ok = feitoEm(d, hoje)
        if (ok) feitos++
        porMes[d.monthValue - 1] += if (soma) valor(d) else if (ok) 1.0 else 0.0
    }
    val total = DAYS.between(de, ate) + 1.0
    val esperado = if (tipo == Tipo.LARGAR) total else when (ritmo) {
        Ritmo.DIARIO -> total
        Ritmo.DIAS -> maxOf(1.0, datas(de, ate).count { it.dayOfWeek.value in dias }.toDouble())
        Ritmo.UMA_VEZ -> 1.0
        Ritmo.INTERVALO -> ceil(total / vezes)
        Ritmo.SEMANA -> maxOf(1.0, total / 7 * vezes)
        Ritmo.MES -> maxOf(1.0, total / 30.44 * vezes)
    }
    return Resumo(porMes.sum(), (feitos / esperado * 100).toInt().coerceAtMost(100), porMes.toList())
}

fun Habito.ritmoTexto() = when {
    tipo == Tipo.LARGAR -> if (limite > 0) "Até ${comUnidade(limite)} por dia" else "Largar"
    ritmo == Ritmo.DIARIO -> "Todo dia"
    ritmo == Ritmo.DIAS -> diasTexto()
    ritmo == Ritmo.UMA_VEZ -> data!!.escrita()
    ritmo == Ritmo.INTERVALO -> if (vezes == 1) "Todo dia" else "A cada $vezes dias"
    ritmo == Ritmo.SEMANA -> if (vezes == 1) "1 vez por semana" else "$vezes vezes por semana"
    else -> if (vezes == 1) "1 vez por mês" else "$vezes vezes por mês"
}

private val DIAS_INTEIROS = listOf("segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo")

private fun Habito.diasTexto(): String {
    val d = dias.sorted()
    return when {
        d.size == 7 -> "Todo dia"
        d.size == 1 -> (if (d[0] >= 6) "Todo " else "Toda ") + DIAS_INTEIROS[d[0] - 1]
        else -> (d.dropLast(1).joinToString(", ") { DIAS_CURTOS[it - 1] } + " e " + DIAS_CURTOS[d.last() - 1]).replaceFirstChar { it.uppercase() }
    }
}

fun Habito.comUnidade(v: Double) = if (unidade.isBlank()) numero(v) else "${numero(v)} $unidade"

/** Como está o dia, em palavras. Usado na tela e pelo leitor de tela. */
fun Habito.diaTexto(dia: LocalDate, hoje: LocalDate): String = when {
    tipo == Tipo.LARGAR && registro == Registro.SIM_NAO -> if (feitoEm(dia, hoje)) "Dia limpo" else "Recaída"
    tipo == Tipo.LARGAR -> "${numero(valor(dia))} de no máximo ${comUnidade(limite)}"
    registro == Registro.SIM_NAO -> if (feitoEm(dia, hoje)) "Feito" else "Não feito"
    else -> "${numero(valor(dia))} de ${comUnidade(meta)}"
}
