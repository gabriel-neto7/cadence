package com.gabrielneto.cadence

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", PT)

@Composable
fun TelaHabito(
    h: Habito, hoje: LocalDate, aoVoltar: () -> Unit, aoEditar: () -> Unit, aoNumeros: () -> Unit,
    aoTocar: (LocalDate) -> Unit, aoSegurar: (LocalDate) -> Unit, aoCompartilhar: () -> Unit,
) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    val cor = Cor.atual.habito(h.cor)
    if (h.tarefa) Topo(aoVoltar, "Editar" to aoEditar) else Topo(aoVoltar, "Estatísticas" to aoNumeros, "Editar" to aoEditar)
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
        Titulo("${h.emoji} ${h.nome}", cor)
        Spacer(Modifier.height(10.dp))
        if (h.descricao.isNotBlank()) Text(h.descricao, style = Letra.corpo)
        val medido = h.registro != Registro.SIM_NAO && h.tipo == Tipo.CRIAR
        Text(
            when {
                medido && h.ritmo == Ritmo.DIARIO -> "${h.comUnidade(h.meta)} por dia"
                medido -> "${h.comUnidade(h.meta)}, ${h.ritmoTexto().lowercase()}"
                else -> h.ritmoTexto()
            }, style = Letra.apoio,
        )

        val s = h.sequencia(hoje)
        Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (!h.tarefa) "${s.atual} ${s.unidade}" else if (s.atual > 0) "Feita" else "Para fazer", style = Letra.numero)
                if (!h.tarefa) Text(
                    h.metaSequencia?.let { if (s.atual >= it) "Meta de $it alcançada" else "Sequência atual. Meta: $it" } ?: "Sequência atual",
                    style = Letra.apoio,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Losango(h, hoje, hoje, { aoTocar(hoje) }, { aoSegurar(hoje) }, lado = 64.dp)
                Text(h.diaTexto(hoje, hoje), style = Letra.apoio)
            }
        }
        if (!h.tarefa) Grade(h, hoje, 26)

        if (!h.tarefa) Calendario(h, hoje, aoTocar, aoSegurar)

        Secao("Notas")
        if (h.notas.isEmpty()) Text(if (h.tarefa) "Segure o losango para escrever uma nota." else "Segure um dia no calendário para escrever uma nota.", style = Letra.apoio)
        h.notas.toSortedMap(reverseOrder()).forEach { (dia, texto) ->
            Cartao(cor, Modifier.padding(bottom = 10.dp).clickable(onClickLabel = "Editar") { aoSegurar(dia) }) {
                Text(if (dia.year == hoje.year) dia.escrita() else "${dia.escrita()} de ${dia.year}", style = Letra.rotulo)
                Text(texto, Modifier.padding(top = 3.dp), style = Letra.corpo)
            }
        }
        if (!h.tarefa) Principal("Compartilhar progresso", Modifier.padding(top = 20.dp), cheio = false, aoClicar = aoCompartilhar)
    }
}

@Composable
private fun Calendario(h: Habito, hoje: LocalDate, aoTocar: (LocalDate) -> Unit, aoSegurar: (LocalDate) -> Unit) {
    var atras by rememberSaveable { mutableStateOf(0) }
    val mes = YearMonth.from(hoje).minusMonths(atras.toLong())
    Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Text(mes.format(MES).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = Letra.nome)
        Acao("Anterior") { atras++ }
        if (atras > 0) Acao("Próximo") { atras-- }
    }
    DiasDoMes(h, mes, mes.lengthOfMonth(), hoje, aoTocar, aoSegurar)
}

/** Os dias de um mês, do dia 1 até [ultimo], em semanas que começam na segunda. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DiasDoMes(h: Habito, mes: YearMonth, ultimo: Int, hoje: LocalDate, aoTocar: (LocalDate) -> Unit, aoSegurar: (LocalDate) -> Unit) = Column {
    val cor = Cor.atual.habito(h.cor)
    Row(Modifier.padding(bottom = 4.dp).clearAndSetSemantics { }) {
        DIAS_CURTOS.forEach { Text(it, Modifier.weight(1f), style = Letra.rotulo.copy(textAlign = TextAlign.Center)) }
    }
    val vazias = mes.atDay(1).dayOfWeek.value - 1
    val celulas = List(vazias) { null } + (1..ultimo).map { mes.atDay(it) }
    celulas.chunked(7).forEach { semana ->
        Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
            for (i in 0..6) {
                val dia = semana.getOrNull(i)
                if (dia == null) { Spacer(Modifier.weight(1f)); continue }
                val f = h.fracao(dia, hoje)
                val futuro = dia > hoje
                val forma = RoundedCornerShape(3.dp)
                Box(
                    Modifier.weight(1f).height(44.dp).clip(forma)
                        .background(if (futuro || f == 0f) Color.Transparent else if (f >= 1f) cor else lerp(Cor.cartao, cor, .15f + f * .3f))
                        .then(if (dia == hoje) Modifier.border(2.dp, Cor.texto, forma) else Modifier)
                        .then(
                            if (futuro) Modifier else Modifier.combinedClickable(
                                role = Role.Button, onLongClickLabel = "Editar o dia", onLongClick = { aoSegurar(dia) },
                                // No sim ou não, um toque corrige o dia. Nos outros, abre a quantidade.
                                onClick = { if (h.registro == Registro.SIM_NAO) aoTocar(dia) else aoSegurar(dia) },
                            ).semantics { contentDescription = "${h.nome}, ${dia.escrita()}"; stateDescription = h.diaTexto(dia, hoje) }
                        ),
                    Alignment.Center,
                ) {
                    val tinta = if (f >= 1f && !futuro) Cor.atual.sobreHabito else if (futuro) Cor.apoio.copy(alpha = .5f) else Cor.texto
                    Text("${dia.dayOfMonth}", Modifier.clearAndSetSemantics { }, style = Letra.rotulo.copy(color = tinta))
                    if (dia in h.notas) Canvas(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(7.dp)) {
                        val m = size.width / 2
                        drawPath(Path().apply { moveTo(m, 0f); lineTo(2 * m, m); lineTo(m, 2 * m); lineTo(0f, m); close() }, tinta)
                    }
                }
            }
        }
    }
}

@Composable
fun TelaNumeros(habitos: List<Habito>, h: Habito, hoje: LocalDate, aoVoltar: () -> Unit, aoTrocar: (Habito) -> Unit, aoCompartilhar: () -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        var ano by rememberSaveable { mutableStateOf(hoje.year) }
        val cor = Cor.atual.habito(h.cor)
        Topo(aoVoltar)
        if (habitos.size > 1) Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp),
        ) {
            habitos.forEach { o ->
                val sim = o.id == h.id
                Box(
                    Modifier.size(48.dp).clip(CANTO).background(if (sim) Cor.cartao else Color.Transparent)
                        .border(if (sim) 2.dp else 1.dp, if (sim) Cor.latao else Cor.linha, CANTO)
                        .selectable(sim, role = Role.Tab) { aoTrocar(o) }.semantics { contentDescription = o.nome },
                    Alignment.Center,
                ) { Text(o.emoji, Modifier.clearAndSetSemantics { }, style = Letra.nome) }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 32.dp)) {
            Titulo(h.nome, cor)
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                Text("$ano", Modifier.weight(1f), style = Letra.nome)
                if (ano > h.inicio.year) Acao("${ano - 1}") { ano-- }
                if (ano < hoje.year) Acao("${ano + 1}") { ano++ }
            }
            val primeira = segunda(LocalDate.of(ano, 1, 1))
            val fim = LocalDate.of(ano, 12, 31)
            Grade(h, hoje, (ChronoUnit.WEEKS.between(primeira, fim) + 1).toInt(), primeira = primeira, de = LocalDate.of(ano, 1, 1), ate = minOf(fim, hoje))

            val r = h.resumo(ano, hoje)
            val s = h.sequencia(hoje)
            val total = when {
                h.tipo == Tipo.LARGAR -> "dias limpos"
                h.registro == Registro.SIM_NAO -> "dias feitos"
                h.unidade.isNotBlank() -> "${h.unidade} no ano"
                else -> "no total"
            }
            Spacer(Modifier.height(14.dp))
            Quadros(cor, numero(r.total) to total, "${r.taxa}%" to "do planejado")
            Quadros(cor, "${s.atual}" to "${s.unidade} agora", "${s.melhor}" to "melhor sequência")
            Quadros(cor, "${h.constancia(hoje)}%" to "de constância. Uma folga não zera, só pesa um pouco.")

            Secao("Por mês")
            Barras(r.porMes, cor)
            Principal("Compartilhar progresso", Modifier.padding(top = 26.dp), cheio = false, aoClicar = aoCompartilhar)
        }
    }

@Composable
private fun Quadros(cor: Color, vararg itens: Pair<String, String>) =
    Row(Modifier.padding(bottom = 10.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
        itens.forEach { (valor, legenda) ->
            Column(Modifier.weight(1f).fillMaxHeight().background(Cor.cartao, CANTO).border(1.dp, Cor.linha, CANTO)) {
                LinhaDupla(Modifier.fillMaxWidth(), cor)
                Column(Modifier.padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 11.dp)) {
                    Text(valor, style = Letra.numero)
                    Text(legenda, style = Letra.apoio)
                }
            }
        }
    }

/** Barras com ponta de arranha-céu. */
@Composable
private fun Barras(valores: List<Double>, cor: Color) {
    val maior = valores.max().coerceAtLeast(1e-9)
    val meses = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")
    val fala = valores.mapIndexedNotNull { i, v -> if (v > 0) "${meses[i]} ${numero(v)}" else null }.joinToString().ifEmpty { "Sem registros" }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = fala }) {
        val linha = Cor.linha
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val vao = 7.dp.toPx()
            val l = (size.width - vao * 11) / 12
            valores.forEachIndexed { i, v ->
                if (v <= 0) return@forEachIndexed
                val x = i * (l + vao)
                val topo = size.height * (1 - (v / maior).toFloat())
                val ponta = minOf(8.dp.toPx(), size.height - topo)
                drawPath(Path().apply {
                    moveTo(x, size.height); lineTo(x, topo + ponta); lineTo(x + l / 2, topo); lineTo(x + l, topo + ponta); lineTo(x + l, size.height); close()
                }, cor)
            }
            drawRect(linha, androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
        }
        Row(Modifier.padding(top = 5.dp).clearAndSetSemantics { }) {
            meses.forEach { Text(it.take(1), Modifier.weight(1f), style = Letra.rotulo.copy(textAlign = TextAlign.Center)) }
        }
    }
}
