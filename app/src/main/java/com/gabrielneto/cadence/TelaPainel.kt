package com.gabrielneto.cadence

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val POR_EXTENSO = listOf("", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez")

/** Subtítulo do cartão: o andamento de hoje ou, no sim ou não, a descrição. */
private fun Habito.resumoCurto(hoje: LocalDate) = when {
    tarefa -> when {
        feitaEm(hoje) != null -> "Feita"
        data!! < hoje -> "Atrasada: ${data.escrita().replaceFirstChar { it.lowercase() }}"
        data == hoje -> "Hoje"
        else -> data.escrita()
    }
    tipo == Tipo.LARGAR && registro == Registro.SIM_NAO -> sequencia(hoje).let { "${it.atual} ${it.unidade} sem recaída" }
    registro != Registro.SIM_NAO -> diaTexto(hoje, hoje)
    ritmo == Ritmo.SEMANA -> "${feitosNoPeriodo(hoje)} de $vezes nesta semana"
    ritmo == Ritmo.MES -> "${feitosNoPeriodo(hoje)} de $vezes neste mês"
    descricao.isNotBlank() -> descricao
    else -> ritmoTexto()
}

@Composable
fun TelaPainel(
    hoje: LocalDate, habitos: List<Habito>,
    aoTocar: (Habito, LocalDate) -> Unit, aoSegurar: (Habito, LocalDate) -> Unit,
    aoAbrir: (Habito) -> Unit, aoCriar: () -> Unit, aoNumeros: () -> Unit, aoAjustes: () -> Unit, aoOrdem: (List<Int>) -> Unit,
) {
    val ativos = habitos.noPainel(hoje)
    val categorias = ativos.map { it.categoria }.filter { it.isNotBlank() }.distinct()
    var filtro by rememberSaveable { mutableStateOf("") }
    val filtrados = if (filtro in categorias) ativos.filter { it.categoria == filtro } else ativos
    val rolagem = rememberScrollState()
    val a = lembrarArrasto(rolagem)
    val visiveis = a.ordem?.let { o -> filtrados.sortedBy { h -> o.indexOf(h.id) } } ?: filtrados
    val ids = filtrados.map { it.id }
    // Com filtro, só os que aparecem trocam de lugar entre si; os outros ficam onde estão.
    val ordenar = { nova: List<Int> ->
        val fila = nova.iterator()
        val todos = ativos.map { it.id }
        val ordem = todos.map { if (it in nova) fila.next() else it }
        if (ordem != todos) aoOrdem(ordem)
    }
    val abre = { h: Habito, parte: String -> Modifier.alca(a, h.id, parte).clickable(onClickLabel = "Abrir") { aoAbrir(h) } }
    val nomeia = { h: Habito -> abre(h, "nome").moverPorVoz(ids, h.id, ordenar) }
    val faltam = ativos.count { it.pendente(hoje) }

    Column(Modifier.fillMaxSize().verticalScroll(rolagem).padding(bottom = 28.dp)) {
        if (ativos.comEstatisticas().isEmpty()) Topo(null, "Ajustes" to aoAjustes)
        else Topo(null, "Estatísticas" to aoNumeros, "Ajustes" to aoAjustes)
        when {
            ativos.isEmpty() -> Abertura(hoje, "Crie o primeiro", "hábito")
            faltam == 0 -> Abertura(hoje, "Tudo feito", "hoje")
            faltam == 1 -> Abertura(hoje, "Falta", "um hoje")
            else -> Abertura(hoje, "Faltam", "${POR_EXTENSO.getOrNull(faltam) ?: "$faltam"} hoje")
        }
        if (ativos.isEmpty()) {
            Text(
                "Pode ser algo para fazer, como ler 10 minutos, ou algo para largar, como refrigerante. Um só já serve para começar.",
                Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 12.dp), style = Letra.corpo,
            )
            Box(Modifier.padding(horizontal = 20.dp)) { Acao("Já tenho um backup", aoClicar = aoAjustes) }
        }
        if (ativos.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(22.dp)) {
                Visao.entries.forEach { v -> Aba(v.nome, Ajustes.visao == v) { Ajustes.mudarVisao(v) } }
            }
            if (categorias.isNotEmpty()) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(22.dp),
            ) {
                Aba("Todas", filtro !in categorias) { filtro = "" }
                categorias.forEach { c -> Aba(c, filtro == c) { filtro = c } }
            }
            Spacer(Modifier.height(6.dp))
        }
        val lista = Modifier.padding(horizontal = 16.dp).recebeArrasto(a, ids, ordenar)
        // Uma chave por visão: as posições de uma não servem para a outra.
        key(Ajustes.visao) {
            when (Ajustes.visao) {
                Visao.GRADE -> Column(lista) {
                    visiveis.forEach { h ->
                        key(h.id) {
                            Cartao(Cor.atual.habito(h.cor), Modifier.padding(bottom = 12.dp).arrastavel(a, h.id)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).clip(CANTO).then(nomeia(h))) {
                                        Text("${h.emoji} ${h.nome}", style = Letra.nome)
                                        Text(h.resumoCurto(hoje), style = Letra.apoio)
                                    }
                                    Losango(h, hoje, hoje, { aoTocar(h, hoje) }, { aoSegurar(h, hoje) }, Modifier.padding(start = 10.dp))
                                }
                                if (!h.tarefa) {
                                    Spacer(Modifier.height(9.dp))
                                    Grade(h, hoje, 26, abre(h, "grade"))
                                }
                            }
                        }
                    }
                }
                Visao.DUPLA -> DuasColunas(lista) {
                    visiveis.forEach { h ->
                        key(h.id) {
                            Cartao(Cor.atual.habito(h.cor), Modifier.arrastavel(a, h.id)) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${h.emoji} ${h.nome}", Modifier.weight(1f).then(nomeia(h)),
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, style = Letra.nome.copy(fontSize = Letra.nome.fontSize * .86f),
                                    )
                                    Losango(h, hoje, hoje, { aoTocar(h, hoje) }, { aoSegurar(h, hoje) }, lado = 48.dp)
                                }
                                Spacer(Modifier.height(8.dp))
                                if (h.tarefa) Text(h.resumoCurto(hoje), style = Letra.apoio)
                                else Grade(h, hoje, 12, abre(h, "grade"))
                            }
                        }
                    }
                }
                Visao.DIAS -> if (visiveis.isNotEmpty()) SeteDias(visiveis, hoje, a, ids, ordenar, nomeia, aoTocar, aoSegurar)
                Visao.MES -> ListaQueEncolhe(a, visiveis.map { it.id }, lista) {
                    visiveis.forEach { h ->
                        key(h.id) {
                            CartaoDoMes(h, hoje, a.pego != null, Modifier.arrastavel(a, h.id), nomeia(h), Modifier.alca(a, h.id, "contas"), { aoTocar(h, it) }, { aoSegurar(h, it) })
                        }
                    }
                }
            }
        }
        Principal("Criar hábito", Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), aoClicar = aoCriar)
    }
}

/** Uma coluna em que os itens podem encolher ao serem arrastados sem que o de baixo do dedo saia do lugar. */
@Composable
private fun ListaQueEncolhe(a: Arrasto, ids: List<Int>, modificador: Modifier, conteudo: @Composable () -> Unit) =
    Layout(conteudo, modificador.fillMaxWidth()) { itens, limites ->
        val partes = itens.map { it.measure(limites.copy(minHeight = 0)) }
        val pego = a.pego
        val (inicio, altura) = if (pego == null) 0 to partes.sumOf { it.height } else a.ancorar(partes.map { it.height }, ids.indexOf(pego))
        layout(limites.maxWidth, altura) {
            var y = inicio
            partes.forEach { it.place(0, y); y += it.height }
        }
    }

/** Dois por linha, com a mesma altura na linha. Todos têm o mesmo pai, para o arrastar não se perder ao trocar de linha. */
@Composable
private fun DuasColunas(modificador: Modifier, conteudo: @Composable () -> Unit) = Layout(conteudo, modificador.fillMaxWidth()) { itens, limites ->
    val vao = 12.dp.roundToPx()
    val largura = (limites.maxWidth - vao) / 2
    val linhas = itens.chunked(2).map { par ->
        val altura = par.maxOf { it.minIntrinsicHeight(largura) }
        par.map { it.measure(Constraints.fixed(largura, altura)) }
    }
    layout(limites.maxWidth, linhas.sumOf { it[0].height } + vao * (linhas.size - 1).coerceAtLeast(0)) {
        var y = 0
        linhas.forEach { l -> l.forEachIndexed { i, p -> p.place(i * (largura + vao), y) }; y += l[0].height + vao }
    }
}

/** O mês, do dia 1 até hoje, com quantos dias foram feitos e a sequência, que é outra conta. */
@Composable
private fun CartaoDoMes(
    h: Habito, hoje: LocalDate, encolhido: Boolean, item: Modifier, nome: Modifier, contas: Modifier, aoTocar: (LocalDate) -> Unit, aoSegurar: (LocalDate) -> Unit,
) =
    Cartao(Cor.atual.habito(h.cor), Modifier.padding(bottom = 12.dp).then(item)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${h.emoji} ${h.nome}", Modifier.weight(1f).clip(CANTO).then(nome).padding(vertical = 8.dp), style = Letra.nome)
            Losango(h, hoje, hoje, { aoTocar(hoje) }, { aoSegurar(hoje) }, Modifier.padding(start = 10.dp))
        }
        if (h.tarefa) Text(h.resumoCurto(hoje), style = Letra.apoio) else {
            val s = h.sequencia(hoje)
            val mes = hoje.format(DateTimeFormatter.ofPattern("MMMM", PT))
            Row(contas.padding(top = 4.dp, bottom = 12.dp), Arrangement.spacedBy(16.dp)) {
                Conta("${h.feitosNoMes(hoje)} de ${hoje.dayOfMonth}", if (h.tipo == Tipo.LARGAR) "dias limpos em $mes" else "dias feitos em $mes", Modifier.weight(1f))
                Conta("${s.atual}", if (s.unidade == "seguidas") "vezes em sequência" else "${s.unidade} em sequência", Modifier.weight(1f))
            }
            // Com os dias, cada cartão ocupa meia tela, e não haveria para onde arrastar.
            if (!encolhido) DiasDoMes(h, YearMonth.from(hoje), hoje.dayOfMonth, hoje, aoTocar, aoSegurar)
        }
    }

@Composable
private fun Conta(numero: String, texto: String, modificador: Modifier) = Column(modificador.semantics(mergeDescendants = true) { }) {
    Text(numero, style = Letra.numero)
    Text(texto, style = Letra.apoio)
}

/** Nome em cima e os sete dias embaixo: o nome cabe inteiro e cada dia tem espaço para o dedo. */
@Composable
private fun SeteDias(
    habitos: List<Habito>, hoje: LocalDate, a: Arrasto, ids: List<Int>, ordenar: (List<Int>) -> Unit, nomeia: (Habito) -> Modifier,
    aoTocar: (Habito, LocalDate) -> Unit, aoSegurar: (Habito, LocalDate) -> Unit,
) {
    val dias = (6L downTo 0L).map { hoje.minusDays(it) }
    Column(
        Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).fillMaxWidth()
            .background(Cor.cartao, CANTO).border(1.dp, Cor.linha, CANTO).padding(horizontal = 6.dp),
    ) {
        Row(Modifier.padding(vertical = 9.dp)) {
            dias.forEach {
                Text(
                    "${DIAS_CURTOS[it.dayOfWeek.value - 1]}\n${it.dayOfMonth}", Modifier.weight(1f),
                    style = Letra.rotulo.copy(textAlign = TextAlign.Center, color = if (it == hoje) Cor.texto else Cor.apoio),
                )
            }
        }
        Column(Modifier.recebeArrasto(a, ids, ordenar)) {
            habitos.forEach { h ->
                key(h.id) {
                    Column(Modifier.arrastavel(a, h.id).background(Cor.cartao).then(if (a.pego == h.id) Modifier.border(1.dp, Cor.latao, CANTO) else Modifier)) {
                        HorizontalDivider(color = Cor.linha)
                        Text(
                            "${h.emoji} ${h.nome}", Modifier.fillMaxWidth().then(nomeia(h)).padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = Letra.nome.copy(fontSize = Letra.nome.fontSize * .88f),
                        )
                        Row(Modifier.padding(bottom = 4.dp)) {
                            dias.forEach { d ->
                                Losango(h, d, hoje, { aoTocar(h, d) }, { aoSegurar(h, d) }, Modifier.weight(1f).height(48.dp), 34.dp, sinal = false)
                            }
                        }
                    }
                }
            }
        }
    }
}
