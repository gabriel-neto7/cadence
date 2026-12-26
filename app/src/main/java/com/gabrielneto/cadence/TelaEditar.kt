package com.gabrielneto.cadence

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private val EMOJIS = "⭐ 📚 🤖 💻 🏋️ 🏃 🚶 🚴 🧘 💧 🥗 🍎 ☕ 🥤 🍺 🚭 😴 🛏️ ⏰ ✍️ 🎸 🎨 🧹 🦷 💊 💰 📵 🙏 🐶 🌱 🗣️ 🧠".split(" ")

private val GuardaHabito = Saver<MutableState<Habito>, String>(
    // O nome pode estar vazio no meio da digitação, e a leitura exige um nome.
    save = { listOf(it.value.copy(nome = "." + it.value.nome, dias = it.value.dias.ifEmpty { TODOS_OS_DIAS }, tipo = if (it.value.tarefa) Tipo.CRIAR else it.value.tipo)).paraJson() },
    restore = { t -> mutableStateOf(lerJson(t).single().let { it.copy(nome = it.nome.drop(1)) }) },
)

@Composable
fun TelaEditar(
    inicial: Habito, novo: Boolean, hoje: LocalDate, categorias: List<String>,
    aoVoltar: () -> Unit, aoSalvar: (Habito) -> Unit, aoArquivar: () -> Unit, aoApagar: () -> Unit,
) {
    var h by rememberSaveable(saver = GuardaHabito) { mutableStateOf(inicial) }
    var meta by rememberSaveable { mutableStateOf(numero(inicial.meta)) }
    var passo by rememberSaveable { mutableStateOf(numero(inicial.passo)) }
    var vezes by rememberSaveable { mutableStateOf("${inicial.vezes}") }
    var sequencia by rememberSaveable { mutableStateOf(inicial.metaSequencia?.toString() ?: "") }
    var hora by remember { mutableStateOf<Int?>(null) }
    var escolherData by remember { mutableStateOf(false) }
    var apagando by remember { mutableStateOf(false) }

    val medido = h.registro != Registro.SIM_NAO
    val comVezes = h.tipo == Tipo.CRIAR && h.ritmo in listOf(Ritmo.SEMANA, Ritmo.MES, Ritmo.INTERVALO)
    val teto = when (h.ritmo) { Ritmo.SEMANA -> 7; Ritmo.MES -> 31; else -> 366 }
    val nMeta = if (medido) lerNumero(meta)?.takeIf { it > 0 } else 1.0
    val nPasso = if (medido) lerNumero(passo)?.takeIf { it > 0 } else 1.0
    val nVezes = if (comVezes) vezes.toIntOrNull()?.takeIf { it in 1..teto } else 1
    val nSequencia = sequencia.toIntOrNull()?.takeIf { it > 0 }
    val falta = when {
        h.nome.isBlank() -> "Escreva o nome do hábito."
        nMeta == null || nPasso == null -> "A meta e o toque precisam ser números maiores que zero."
        nVezes == null -> "A frequência precisa ser um número de 1 a $teto."
        h.tipo == Tipo.CRIAR && h.ritmo == Ritmo.DIAS && h.dias.isEmpty() -> "Escolha ao menos um dia da semana."
        sequencia.isNotBlank() && nSequencia == null -> "A meta de sequência precisa ser um número inteiro."
        h.lembretes.any { it.dias.isEmpty() } -> "Escolha ao menos um dia em cada lembrete."
        else -> null
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Topo(aoVoltar)
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), Arrangement.spacedBy(18.dp)) {
            Column { Titulo(if (novo) "Novo hábito" else "Editar hábito", Cor.atual.habito(h.cor)) }
            Campo("Nome", h.nome, exemplo = "Beber água") { h = h.copy(nome = it) }
            Campo("O que conta como feito (opcional)", h.descricao, exemplo = "Abri a aula e fiz 10 minutos", limite = 120) { h = h.copy(descricao = it) }

            Grupo("Emoji") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CaixaDeEmoji(h.emoji) { h = h.copy(emoji = it) }
                    Text("Toque no quadrado e escolha qualquer emoji do seu teclado.", Modifier.padding(start = 14.dp), style = Letra.apoio)
                }
                Text("Ou use uma sugestão", Modifier.padding(top = 12.dp), style = Letra.rotulo)
                Row {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        EMOJIS.forEach { e ->
                            Box(Modifier.size(48.dp).clip(CANTO).clickable(role = Role.Button) { h = h.copy(emoji = e) }, Alignment.Center) {
                                Text(e, style = Letra.nome)
                            }
                        }
                    }
                }
            }
            Grupo("Cor") {
                Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.SpaceBetween) {
                    CORES_DE_HABITO.indices.forEach { i ->
                        val sim = Math.floorMod(h.cor, CORES_DE_HABITO.size) == i
                        Canvas(
                            Modifier.weight(1f).height(48.dp).selectable(sim, role = Role.RadioButton) { h = h.copy(cor = i) }
                                .semantics { contentDescription = NOMES_DE_COR[i] },
                        ) {
                            fun losango(r: Float) = Path().apply {
                                moveTo(center.x, center.y - r); lineTo(center.x + r, center.y); lineTo(center.x, center.y + r); lineTo(center.x - r, center.y); close()
                            }
                            drawPath(losango(14.dp.toPx()), Cor.atual.habito(i))
                            if (sim) drawPath(losango(19.dp.toPx()), Cor.texto, style = Stroke(2.dp.toPx()))
                        }
                    }
                }
            }
            Grupo("Você quer") {
                Opcoes(listOf(Tipo.CRIAR to "Criar", Tipo.LARGAR to "Largar"), h.tipo) { h = h.copy(tipo = it) }
                if (h.tipo == Tipo.LARGAR) Text(
                    if (medido) "O dia conta como limpo enquanto você não passar do máximo." else "Cada dia conta como limpo. Toque no losango só se tiver uma recaída.",
                    Modifier.padding(top = 8.dp), style = Letra.apoio,
                )
            }
            Grupo("Como marcar") {
                Opcoes(listOf(Registro.SIM_NAO to "Sim ou não", Registro.CONTAGEM to "Contagem", Registro.MEDIDA to "Medida"), h.registro) { h = h.copy(registro = it) }
            }
            if (medido) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Campo(if (h.tipo == Tipo.CRIAR) "Meta do dia" else "Máximo do dia", meta, Modifier.weight(1f), numerico = true, limite = 9) { meta = it }
                    Campo("Unidade", h.unidade, Modifier.weight(1f), exemplo = if (h.registro == Registro.MEDIDA) "litros" else "copos", limite = 16) { h = h.copy(unidade = it) }
                }
                Campo("Cada toque soma", passo, numerico = true, limite = 9) { passo = it }
            }
            if (h.tipo == Tipo.CRIAR) Grupo("Frequência") {
                Opcoes(
                    listOf(Ritmo.DIARIO to "Todo dia", Ritmo.SEMANA to "Semana", Ritmo.MES to "Mês", Ritmo.INTERVALO to "Intervalo"), h.ritmo,
                ) { h = h.copy(ritmo = it) }
                Spacer(Modifier.height(8.dp))
                Opcoes(listOf(Ritmo.DIAS to "Dias fixos", Ritmo.UMA_VEZ to "Uma vez só"), h.ritmo) {
                    h = h.copy(ritmo = it, data = h.data ?: hoje, dias = if (h.dias == TODOS_OS_DIAS) setOf(hoje.dayOfWeek.value) else h.dias)
                }
                if (h.ritmo == Ritmo.DIAS) {
                    Spacer(Modifier.height(10.dp))
                    DiasDaSemana(h.dias) { h = h.copy(dias = it) }
                }
                if (h.tarefa) Acao("${h.data!!.escrita()}. Mudar data") { escolherData = true }
                if (comVezes) {
                    Spacer(Modifier.height(14.dp))
                    val rotulo = when (h.ritmo) { Ritmo.SEMANA -> "Vezes por semana"; Ritmo.MES -> "Vezes por mês"; else -> "Uma vez a cada quantos dias" }
                    Campo(rotulo, vezes, numerico = true, limite = 3) { vezes = it }
                }
            }
            if (!h.tarefa || h.tipo == Tipo.LARGAR) Campo("Meta de sequência (opcional)", sequencia, exemplo = "30", numerico = true, limite = 4) { sequencia = it }

            Grupo("Categoria (opcional)") {
                Campo("", h.categoria, Modifier.semantics { contentDescription = "Categoria" }, exemplo = "Saúde", limite = 24) { h = h.copy(categoria = it) }
                val outras = categorias.filter { it != h.categoria }
                if (outras.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(20.dp)) {
                    outras.forEach { c -> Acao(c) { h = h.copy(categoria = c) } }
                }
            }
            Grupo("Lembretes (${h.lembretes.size} de $MAX_LEMBRETES)") {
                h.lembretes.forEachIndexed { n, l ->
                    Lembrar(l, { hora = n }, { h = h.copy(lembretes = h.lembretes - l) }) { novoL ->
                        h = h.copy(lembretes = h.lembretes.mapIndexed { i, x -> if (i == n) novoL else x })
                    }
                }
                if (h.lembretes.size < MAX_LEMBRETES) Acao("Adicionar lembrete") { hora = h.lembretes.size }
            }

            Column {
                if (falta != null) Text(falta, Modifier.padding(bottom = 10.dp), style = Letra.apoio)
                Principal(if (novo) "Criar hábito" else "Salvar mudanças", ativo = falta == null) {
                    aoSalvar(
                        h.copy(
                            // Largar é sempre todo dia. Os dias só valem em "Dias fixos", e a data em "Uma vez só".
                            ritmo = if (h.tipo == Tipo.LARGAR) Ritmo.DIARIO else h.ritmo,
                            dias = if (h.tipo == Tipo.CRIAR && h.ritmo == Ritmo.DIAS) h.dias else TODOS_OS_DIAS,
                            data = if (h.tipo == Tipo.CRIAR && h.tarefa) h.data else null,
                            nome = h.nome.trim(), descricao = h.descricao.trim(), emoji = ultimoEmoji(h.emoji) ?: "⭐",
                            unidade = if (medido) h.unidade.trim() else "", categoria = h.categoria.trim(),
                            meta = nMeta!!, passo = nPasso!!, vezes = nVezes!!, metaSequencia = if (h.tarefa) null else nSequencia,
                        )
                    )
                }
                if (!novo) Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(28.dp)) {
                    Acao("Arquivar", aoClicar = aoArquivar)
                    Acao("Apagar", Cor.atual.erro) { apagando = true }
                }
            }
        }
    }

    hora?.let { n ->
        EscolherHora(h.lembretes.getOrNull(n)?.minutos ?: (20 * 60), { hora = null }) { m ->
            h = h.copy(lembretes = if (n == h.lembretes.size) h.lembretes + Lembrete(m) else h.lembretes.mapIndexed { i, x -> if (i == n) x.copy(minutos = m) else x })
            hora = null
        }
    }
    if (escolherData) EscolherData(h.data ?: hoje, { escolherData = false }) { h = h.copy(data = it); escolherData = false }
    if (apagando) Confirmar(
        "Apagar ${inicial.nome}?", "O histórico e as notas deste hábito vão embora, sem volta. Para guardar, use Arquivar.", "Apagar hábito",
        { apagando = false }, aoApagar,
    )
}

/** Mostra um emoji só, do tamanho da caixa. Escolher outro troca; letras são ignoradas. */
@Composable
private fun CaixaDeEmoji(emoji: String, aoMudar: (String) -> Unit) {
    // Tira o emoji atual, esteja ele antes ou depois do novo: o que sobra é o que a pessoa escolheu.
    BasicTextField(
        TextFieldValue(emoji, TextRange(emoji.length)),
        { novo -> if (novo.text.isEmpty()) aoMudar("") else ultimoEmoji(novo.text.replaceFirst(emoji, ""))?.let(aoMudar) },
        Modifier.size(56.dp).clip(CANTO).background(Cor.cartao).border(1.dp, Cor.borda, CANTO).semantics { contentDescription = "Emoji" },
        textStyle = Letra.nome.copy(fontSize = Letra.numero.fontSize, lineHeight = Letra.numero.lineHeight, textAlign = TextAlign.Center),
        singleLine = true, cursorBrush = SolidColor(Color.Transparent),
    ) { campo -> Box(contentAlignment = Alignment.Center) { campo() } }
}

@Composable
private fun Grupo(rotulo: String, conteudo: @Composable ColumnScope.() -> Unit) = Column {
    Text(rotulo, Modifier.padding(bottom = 6.dp), style = Letra.rotulo)
    conteudo()
}

@Composable
private fun Lembrar(l: Lembrete, aoHora: () -> Unit, aoTirar: () -> Unit, aoMudar: (Lembrete) -> Unit) = Column(
    Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(CANTO).background(Cor.cartao).border(1.dp, Cor.linha, CANTO).padding(horizontal = 12.dp, vertical = 4.dp),
) {
    Row {
        Acao("Às ${horaTexto(l.minutos)}", aoClicar = aoHora)
        Spacer(Modifier.weight(1f))
        Acao("Remover", Cor.apoio, aoTirar)
    }
    DiasDaSemana(l.dias, Modifier.padding(bottom = 8.dp)) { aoMudar(l.copy(dias = it)) }
}

@Composable
private fun DiasDaSemana(dias: Set<Int>, modificador: Modifier = Modifier, aoMudar: (Set<Int>) -> Unit) =
    Row(modificador, Arrangement.spacedBy(4.dp)) {
        DIAS_CURTOS.forEachIndexed { i, nome ->
            val sim = (i + 1) in dias
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(3.dp)).background(if (sim) Cor.latao else Color.Transparent)
                    .border(1.dp, if (sim) Cor.latao else Cor.linha, RoundedCornerShape(3.dp))
                    .toggleable(sim, role = Role.Checkbox) { aoMudar(if (it) dias + (i + 1) else dias - (i + 1)) },
                Alignment.Center,
            ) { Text(nome, style = if (sim) Letra.botao.copy(fontSize = Letra.rotulo.fontSize, color = Cor.atual.sobreLatao) else Letra.rotulo) }
        }
    }
