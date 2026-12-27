package com.gabrielneto.cadence

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private const val GRANDE = 116f
private const val COMPACTA = 60f

/** Tira [antes] da ordem antiga e põe [nova] no lugar: só quem foi arrastado muda, encostado no vizinho novo. */
internal fun encaixar(todos: List<Int>, antes: List<Int>, nova: List<Int>): List<Int> {
    if (antes == nova) return todos
    val movido = nova.first { m -> antes - m == nova - m }
    val i = nova.indexOf(movido)
    val sem = todos - movido
    return sem.toMutableList().apply { if (i > 0) add(sem.indexOf(nova[i - 1]) + 1, movido) else add(sem.indexOf(nova[1]), movido) }
}

@Composable
fun TelaPainel(
    hoje: LocalDate, habitos: List<Habito>,
    aoTocar: (Habito, LocalDate) -> Unit, aoSegurar: (Habito, LocalDate) -> Unit,
    aoAbrir: (Habito, Rect?) -> Unit, aoCriar: () -> Unit, aoNumeros: () -> Unit, aoAjustes: () -> Unit, aoOrdem: (List<Int>) -> Unit,
) {
    val ativos = habitos.noPainel(hoje)
    val categorias = ativos.map { it.categoria }.filter { it.isNotBlank() }.distinct()
    var filtro by rememberSaveable { mutableStateOf("") }
    val filtrados = if (filtro in categorias) ativos.filter { it.categoria == filtro } else ativos
    val visao = Ajustes.visao
    // Na Grade, a carta feita espera a joia acender antes de descer para a pilha.
    val naPilha = remember { mutableStateMapOf<Int, Boolean>() }
    ativos.forEach { h ->
        key(h.id) {
            val falta = h.pendente(hoje)
            LaunchedEffect(falta) {
                if (!falta && naPilha[h.id] == false) animate(0f, 1f, animationSpec = tween(420)) { _, _ -> }
                naPilha[h.id] = !falta
            }
        }
    }
    val compacta = { h: Habito -> naPilha[h.id] ?: !h.pendente(hoje) }
    // Pendentes, depois os feitos, e por último os de largar, em que tocar registra uma recaída.
    val emOrdem = if (visao == Visao.GRADE) filtrados.sortedBy { if (!compacta(it)) 0 else if (it.tipo == Tipo.CRIAR) 1 else 2 } else filtrados

    val rolagem = rememberScrollState()
    val a = lembrarArrasto(rolagem)
    val visiveis = a.ordem?.let { o -> emOrdem.sortedBy { h -> o.indexOf(h.id) } } ?: emOrdem
    val ids = emOrdem.map { it.id }
    val ordenar = { nova: List<Int> ->
        val todos = ativos.map { it.id }
        val ordem = encaixar(todos, ids, nova)
        if (ordem != todos) aoOrdem(ordem)
    }
    val abre = { h: Habito, parte: String -> Modifier.alca(a, h.id, parte).clickable(onClickLabel = "Abrir") { aoAbrir(h, a.naTela(h.id)) } }
    val nomeia = { h: Habito -> abre(h, "nome").moverPorVoz(ids, h.id, ordenar) }
    val faltam = ativos.count { it.pendente(hoje) }

    val festa = remember { Animatable(0f) }
    val antes = remember { intArrayOf(faltam) }
    LaunchedEffect(faltam) {
        val fechou = faltam == 0 && antes[0] > 0 && ativos.isNotEmpty()
        antes[0] = faltam
        if (fechou && ValueAnimator.areAnimatorsEnabled()) { festa.snapTo(0f); festa.animateTo(1f, tween(1500, delayMillis = 260, easing = LinearOutSlowInEasing)) }
    }
    // Só anima a entrada dos itens depois que a pessoa troca de visão, não ao abrir o app.
    var trocou by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().raios { festa.value }) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rolagem).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                Text("Cadence", Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, style = Letra.carta.copy(fontSize = Letra.carta.fontSize * .82f))
                if (ativos.comEstatisticas().isNotEmpty()) NoTopo("Estatísticas", aoNumeros)
                NoTopo("Ajustes", aoAjustes)
            }
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 18.dp)) {
                Text(hoje.escrita(), Modifier.padding(bottom = 6.dp), style = Letra.aba.copy(color = Cor.apoio, fontSize = Letra.miudo.fontSize))
                when {
                    ativos.isEmpty() -> Manchete("Crie o primeiro", "hábito")
                    faltam == 0 -> Manchete("Tudo feito", "hoje")
                    faltam == 1 -> Manchete("Falta", "um hoje")
                    else -> Manchete("Faltam", "${POR_EXTENSO.getOrNull(faltam) ?: "$faltam"} hoje")
                }
            }
            if (ativos.isEmpty()) {
                Text(
                    "Pode ser algo para fazer, como ler 10 minutos, ou algo para largar, como refrigerante. Um só já serve para começar.",
                    Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), style = Letra.miudo.copy(fontSize = Letra.aba.fontSize, color = Cor.texto),
                )
                Box(Modifier.padding(horizontal = 12.dp)) { NoTopo("Já tenho um backup", aoAjustes) }
            }
            if (categorias.isNotEmpty()) Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(),
                Arrangement.spacedBy(8.dp),
            ) {
                Categoria("Todas", filtro !in categorias) { filtro = "" }
                categorias.forEach { c -> Categoria(c, filtro == c) { filtro = c } }
            }
            val lista = Modifier.padding(horizontal = 16.dp).recebeArrasto(a, ids, ordenar)
            // Uma chave por visão: as posições de uma não servem para a outra.
            key(visao) {
                when (visao) {
                    Visao.GRADE -> Column(lista) {
                        visiveis.forEachIndexed { i, h ->
                            key(h.id) {
                                Carta(
                                    h, hoje, compacta(h), Modifier.padding(bottom = if (compacta(h)) 6.dp else 10.dp).arrastavel(a, h.id).entrar(i, trocou),
                                    nomeia(h), { aoTocar(h, hoje) }, { aoSegurar(h, hoje) },
                                )
                            }
                        }
                    }
                    Visao.DUPLA -> DuasColunas(lista) {
                        visiveis.forEachIndexed { i, h ->
                            key(h.id) {
                                Bloco(Modifier.arrastavel(a, h.id).entrar(i, trocou)) {
                                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${h.emoji} ${h.nome}", Modifier.weight(1f).heightIn(min = 48.dp).then(nomeia(h)).wrapContentHeight(),
                                            maxLines = 2, overflow = TextOverflow.Ellipsis, style = Letra.carta.copy(fontSize = 17.sp, lineHeight = 21.sp),
                                        )
                                        Joia(h, hoje, hoje, { aoTocar(h, hoje) }, { aoSegurar(h, hoje) }, lado = 50.dp)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (h.tarefa) Text(h.resumoCurto(hoje), style = Letra.miudo)
                                    else Grade(h, hoje, 12, abre(h, "grade"))
                                }
                            }
                        }
                    }
                    Visao.DIAS -> if (visiveis.isNotEmpty()) SeteDias(visiveis, hoje, a, ids, ordenar, trocou, nomeia, aoTocar, aoSegurar)
                    Visao.MES -> ListaQueEncolhe(a, visiveis.map { it.id }, lista) {
                        visiveis.forEachIndexed { i, h ->
                            key(h.id) {
                                BlocoDoMes(
                                    h, hoje, a.pego != null, Modifier.arrastavel(a, h.id).entrar(i, trocou), nomeia(h), Modifier.alca(a, h.id, "contas"),
                                    { aoTocar(h, it) }, { aoSegurar(h, it) },
                                )
                            }
                        }
                    }
                }
            }
            Box(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp).fillMaxWidth().heightIn(min = 56.dp).clip(CANTO_CARTA).background(Cor.latao)
                    .clickable(role = Role.Button, onClick = aoCriar),
                Alignment.Center,
            ) { Text("Criar hábito", style = Letra.aba.copy(fontSize = 18.sp, color = Cor.atual.sobreLatao)) }
        }
        if (ativos.isNotEmpty()) BarraDeVisoes(visao) { trocou = true; Ajustes.mudarVisao(it) }
    }
}

@Composable
private fun NoTopo(texto: String, aoClicar: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = aoClicar).heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center,
) { Text(texto, maxLines = 1, style = Letra.aba.copy(color = Cor.apoio)) }

@Composable
private fun Categoria(texto: String, ativa: Boolean, aoClicar: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (ativa) Cor.texto else Color.Transparent)
        .border(1.dp, if (ativa) Cor.texto else Cor.borda, RoundedCornerShape(24.dp))
        .selectable(ativa, role = Role.Tab, onClick = aoClicar).padding(horizontal = 18.dp),
    Alignment.Center,
) { Text(texto, style = Letra.aba.copy(color = if (ativa) Cor.fundo else Cor.texto)) }

/** A contagem do dia. Cada linha que muda sobe e dá lugar à nova; o leitor de tela lê as duas de uma vez. */
@Composable
private fun Manchete(linha1: String, linha2: String) = Column(
    Modifier.clearAndSetSemantics { text = AnnotatedString("$linha1\n$linha2"); heading(); liveRegion = LiveRegionMode.Polite },
) {
    listOf(linha1, linha2).forEach { linha ->
        AnimatedContent(
            linha, Modifier.fillMaxWidth().clipToBounds(),
            transitionSpec = { slideInVertically(tween(260)) { it } togetherWith slideOutVertically(tween(260)) { -it } using null }, label = "contagem",
        ) { Text(it, style = Letra.manchete) }
    }
}

/** Pendente é uma carta grande na cor do hábito. Feito é uma linha com a joia acesa. */
@Composable
private fun Carta(h: Habito, hoje: LocalDate, compacta: Boolean, item: Modifier, nome: Modifier, aoTocar: () -> Unit, aoSegurar: () -> Unit) {
    val cores = Cor.atual
    val cheia = cores.habito(h.cor)
    // 0 é carta, 1 é linha. O tamanho de verdade muda na hora; o desenho do fundo e da joia acompanha aos poucos.
    val t = animateFloatAsState(if (compacta) 1f else 0f, spring(.85f, 380f), label = "carta")
    val tinta = if (compacta) cores.texto else cores.sobreHabito
    Row(
        item.fillMaxWidth().heightIn(min = (if (compacta) COMPACTA else GRANDE).dp).drawBehind {
            val v = t.value.coerceIn(0f, 1f)
            val sobra = (GRANDE - COMPACTA).dp.toPx() * (if (compacta) 1 - v else -v)
            drawRoundRect(lerp(cheia, cores.cartao, v), size = Size(size.width, size.height + sobra), cornerRadius = CornerRadius(26.dp.toPx()))
        }.padding(start = 20.dp, end = if (compacta) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).heightIn(min = 48.dp).then(nome).padding(vertical = 6.dp), Arrangement.Center) {
            Text(
                "${h.emoji} ${h.nome}", maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = Letra.carta.copy(color = tinta, fontSize = if (compacta) 18.sp else 25.sp, lineHeight = if (compacta) 22.sp else 29.sp),
            )
            if (!compacta || h.tarefa || !h.feitoEm(hoje, hoje) || h.tipo == Tipo.LARGAR)
                Text(h.resumoCurto(hoje), maxLines = 2, overflow = TextOverflow.Ellipsis, style = Letra.miudo.copy(color = if (compacta) cores.apoio else tinta))
        }
        Joia(
            h, hoje, hoje, aoTocar, aoSegurar, Modifier.padding(start = 8.dp).graphicsLayer { val e = if (compacta) 1f + .8f * (1 - t.value) else 1f; scaleX = e; scaleY = e },
            if (compacta) 42.dp else 76.dp, naCarta = !compacta,
        )
    }
}

@Composable
private fun Bloco(modificador: Modifier, conteudo: @Composable ColumnScope.() -> Unit) =
    Column(modificador.fillMaxWidth().background(Cor.cartao, CANTO_CARTA).padding(14.dp), content = conteudo)

@Composable
private fun BarraDeVisoes(atual: Visao, aoMudar: (Visao) -> Unit) {
    val onde = animateFloatAsState(atual.ordinal.toFloat(), spring(.75f, 500f), label = "aba")
    val forma = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().background(Cor.cartao, forma).border(1.dp, Cor.linha, forma).padding(6.dp).selectableGroup()
            .drawBehind {
                val l = size.width / Visao.entries.size
                drawRoundRect(Cor.texto, Offset(onde.value * l, 0f), Size(l, size.height), CornerRadius(24.dp.toPx()))
            },
    ) {
        Visao.entries.forEach { v ->
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).selectable(v == atual, role = Role.Tab) { aoMudar(v) }, Alignment.Center) {
                Text(v.nome, maxLines = 1, softWrap = false, style = Letra.aba.copy(color = if (v == atual) Cor.fundo else Cor.texto))
            }
        }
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
private fun BlocoDoMes(
    h: Habito, hoje: LocalDate, encolhido: Boolean, item: Modifier, nome: Modifier, contas: Modifier, aoTocar: (LocalDate) -> Unit, aoSegurar: (LocalDate) -> Unit,
) =
    Bloco(Modifier.padding(bottom = 12.dp).then(item)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${h.emoji} ${h.nome}", Modifier.weight(1f).heightIn(min = 48.dp).then(nome).padding(vertical = 8.dp), style = Letra.carta.copy(fontSize = 21.sp))
            Joia(h, hoje, hoje, { aoTocar(hoje) }, { aoSegurar(hoje) }, Modifier.padding(start = 10.dp), 56.dp)
        }
        if (h.tarefa) Text(h.resumoCurto(hoje), style = Letra.miudo) else {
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
    Text(numero, style = Letra.conta)
    Text(texto, style = Letra.miudo)
}

/** Nome em cima e os sete dias embaixo: o nome cabe inteiro e cada dia tem espaço para o dedo. */
@Composable
private fun SeteDias(
    habitos: List<Habito>, hoje: LocalDate, a: Arrasto, ids: List<Int>, ordenar: (List<Int>) -> Unit, trocou: Boolean, nomeia: (Habito) -> Modifier,
    aoTocar: (Habito, LocalDate) -> Unit, aoSegurar: (Habito, LocalDate) -> Unit,
) {
    val dias = (6L downTo 0L).map { hoje.minusDays(it) }
    Column(
        Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).fillMaxWidth()
            .background(Cor.cartao, CANTO_CARTA).padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(vertical = 9.dp)) {
            dias.forEach {
                Text(
                    "${DIAS_CURTOS[it.dayOfWeek.value - 1]}\n${it.dayOfMonth}", Modifier.weight(1f),
                    style = Letra.miudo.copy(textAlign = TextAlign.Center, color = if (it == hoje) Cor.texto else Cor.apoio),
                )
            }
        }
        Column(Modifier.recebeArrasto(a, ids, ordenar)) {
            habitos.forEachIndexed { i, h ->
                key(h.id) {
                    Column(Modifier.arrastavel(a, h.id).entrar(i, trocou).background(Cor.cartao, CANTO_CARTA).then(if (a.pego == h.id) Modifier.border(1.dp, Cor.latao, CANTO_CARTA) else Modifier)) {
                        HorizontalDivider(color = Cor.linha)
                        Text(
                            "${h.emoji} ${h.nome}", Modifier.fillMaxWidth().heightIn(min = 48.dp).then(nomeia(h)).padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 2.dp).wrapContentHeight(),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = Letra.carta.copy(fontSize = 19.sp, lineHeight = 24.sp),
                        )
                        Row(Modifier.padding(bottom = 4.dp)) {
                            dias.forEach { d ->
                                Joia(h, d, hoje, { aoTocar(h, d) }, { aoSegurar(h, d) }, Modifier.weight(1f).height(48.dp), 34.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
