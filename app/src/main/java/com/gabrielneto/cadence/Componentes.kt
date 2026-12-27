package com.gabrielneto.cadence

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val PT: Locale = Locale.forLanguageTag("pt-BR")
val DATA_LONGA: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", PT)
fun LocalDate.escrita() = format(DATA_LONGA).replaceFirstChar { it.uppercase() }
val DIAS_CURTOS = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")
val CANTO = RoundedCornerShape(6.dp)
val CANTO_CARTA = RoundedCornerShape(26.dp)
private val RETO = RoundedCornerShape(3.dp)

/** Barra do topo: linha dupla de latão, um título ou "Voltar" à esquerda e ações à direita. */
@Composable
fun Topo(aoVoltar: (() -> Unit)? = null, vararg acoes: Pair<String, () -> Unit>) = Column {
    LinhaDupla(Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(30.dp), Alignment.CenterVertically) {
        if (aoVoltar == null) Text("Cadence", style = Letra.titulo.copy(fontSize = Letra.placa.fontSize * 1.15f))
        else Acao("Voltar", Cor.texto, aoVoltar)
        Spacer(Modifier.weight(1f))
        acoes.forEach { (texto, clicar) -> Acao(texto, Cor.apoio, clicar) }
    }
}

@Composable
fun LinhaDupla(modificador: Modifier, cor: Color = Cor.latao) = Canvas(modificador.height(5.dp)) {
    drawRect(cor, size = Size(size.width, 1.dp.toPx()))
    drawRect(cor, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
}

@Composable
fun Titulo(texto: String, cor: Color = Cor.latao) {
    Text(texto, Modifier.semantics { heading() }, style = Letra.titulo)
    LinhaDupla(Modifier.padding(top = 12.dp).width(48.dp), cor)
}

@Composable
fun Secao(texto: String, modificador: Modifier = Modifier) =
    Text(texto, modificador.padding(top = 26.dp, bottom = 8.dp).semantics { heading() }, style = Letra.nome)

@Composable
fun Acao(texto: String, cor: Color = Cor.acao, aoClicar: () -> Unit) = Box(
    Modifier.clip(RETO).clickable(role = Role.Button, onClick = aoClicar).heightIn(min = 48.dp),
    Alignment.CenterStart,
) { Text(texto, style = Letra.placa.copy(color = cor)) }

@Composable
fun Principal(texto: String, modificador: Modifier = Modifier, ativo: Boolean = true, cheio: Boolean = true, aoClicar: () -> Unit) = Box(
    modificador.fillMaxWidth().heightIn(min = 52.dp).clip(RETO)
        .background(if (cheio && ativo) Cor.latao else Color.Transparent)
        .border(2.dp, if (!ativo) Cor.borda else if (cheio) Cor.latao else Cor.acao, RETO)
        .clickable(ativo, role = Role.Button, onClick = aoClicar).padding(horizontal = 16.dp),
    Alignment.Center,
) {
    val cor = if (!ativo) Cor.apoio else if (cheio) Cor.atual.sobreLatao else Cor.texto
    Text(texto, style = Letra.botao.copy(color = cor, textAlign = TextAlign.Center))
}

@Composable
fun Cartao(cor: Color, modificador: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) = Column(
    modificador.fillMaxWidth().clip(CANTO).background(Cor.cartao).border(1.dp, Cor.linha, CANTO)
        .drawBehind { drawRect(cor, size = Size(3.dp.toPx(), size.height)) }
        .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 12.dp),
    content = conteudo,
)

/** Escolha única em linha. */
@Composable
fun <T> Opcoes(itens: List<Pair<T, String>>, escolhido: T, aoEscolher: (T) -> Unit) = Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup().border(1.dp, Cor.borda, RETO).clip(RETO),
) {
    itens.forEach { (valor, texto) ->
        val sim = valor == escolhido
        Box(
            Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                .background(if (sim) Cor.latao else Color.Transparent)
                .selectable(sim, role = Role.RadioButton) { aoEscolher(valor) }.padding(horizontal = 4.dp, vertical = 8.dp),
            Alignment.Center,
        ) {
            Text(
                texto, style = if (sim) Letra.botao.copy(fontSize = Letra.rotulo.fontSize, color = Cor.atual.sobreLatao, textAlign = TextAlign.Center)
                else Letra.rotulo.copy(textAlign = TextAlign.Center),
            )
        }
    }
}

@Composable
fun Campo(
    rotulo: String, valor: String, modificador: Modifier = Modifier, exemplo: String = "", numerico: Boolean = false,
    limite: Int = 80, linhas: Int = 1, aoMudar: (String) -> Unit,
) = Column(modificador) {
    if (rotulo.isNotEmpty()) Text(rotulo, Modifier.padding(bottom = 6.dp), style = Letra.rotulo)
    OutlinedTextField(
        value = valor, onValueChange = { aoMudar(it.take(limite)) },
        placeholder = { Text(exemplo, style = Letra.corpo.copy(color = Cor.apoio.copy(alpha = .75f))) },
        textStyle = Letra.corpo, shape = RETO, singleLine = linhas == 1, minLines = linhas,
        keyboardOptions = if (numerico) KeyboardOptions(keyboardType = KeyboardType.Decimal)
        else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Cor.cartao, unfocusedContainerColor = Cor.cartao, cursorColor = Cor.acao, focusedBorderColor = Cor.acao,
        ),
        modifier = Modifier.fillMaxWidth().semantics { if (rotulo.isNotEmpty()) contentDescription = rotulo },
    )
}

@Composable
fun Grade(
    h: Habito, hoje: LocalDate, semanas: Int, modificador: Modifier = Modifier,
    primeira: LocalDate = primeiraSemana(hoje, semanas), de: LocalDate = primeira, ate: LocalDate = hoje,
) {
    val cores = Cor.atual
    Canvas(modificador.fillMaxWidth().aspectRatio(proporcaoDaGrade(semanas)).clearAndSetSemantics { }) {
        drawIntoCanvas { pintarGrade(it.nativeCanvas, h, hoje, primeira, semanas, size.width, cores, de, ate) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EscolherHora(minutos: Int, aoFechar: () -> Unit, aoEscolher: (Int) -> Unit) {
    val relogio = rememberTimePickerState(minutos / 60, minutos % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = aoFechar, shape = CANTO,
        confirmButton = { Acao("Usar este horário") { aoEscolher(relogio.hour * 60 + relogio.minute) } },
        dismissButton = { Box(Modifier.padding(end = 20.dp)) { Acao("Cancelar", Cor.apoio, aoFechar) } },
        text = { TimePicker(relogio) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EscolherData(dia: LocalDate, aoFechar: () -> Unit, aoEscolher: (LocalDate) -> Unit) {
    val estado = rememberDatePickerState(dia.toEpochDay() * 86_400_000L)
    DatePickerDialog(
        onDismissRequest = aoFechar, shape = CANTO,
        confirmButton = { Acao("Usar esta data") { estado.selectedDateMillis?.let { aoEscolher(LocalDate.ofEpochDay(it / 86_400_000L)) } } },
        dismissButton = { Box(Modifier.padding(end = 20.dp)) { Acao("Cancelar", Cor.apoio, aoFechar) } },
    ) { DatePicker(estado) }
}

@Composable
fun Confirmar(titulo: String, texto: String, acao: String, aoFechar: () -> Unit, aoConfirmar: () -> Unit) = AlertDialog(
    onDismissRequest = aoFechar, shape = CANTO, title = { Text(titulo) }, text = { Text(texto) },
    confirmButton = { Acao(acao, Cor.atual.erro) { aoFechar(); aoConfirmar() } },
    dismissButton = { Box(Modifier.padding(end = 20.dp)) { Acao("Cancelar", Cor.apoio, aoFechar) } },
)

/** Corrige a quantidade e a nota de um dia. */
@Composable
fun EditarDia(h: Habito, dia: LocalDate, hoje: LocalDate, aoFechar: () -> Unit, aoSalvar: (Habito) -> Unit) {
    var feito by remember { mutableStateOf(h.valor(dia) > 0) }
    var quanto by remember { mutableStateOf(if (h.valor(dia) > 0) numero(h.valor(dia)) else "") }
    var nota by remember { mutableStateOf(h.notas[dia] ?: "") }
    val valor = if (h.registro == Registro.SIM_NAO) (if (feito) 1.0 else 0.0) else if (quanto.isBlank()) 0.0 else lerNumero(quanto)
    AlertDialog(
        onDismissRequest = aoFechar, shape = CANTO,
        title = { Text(dia.escrita()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (h.registro == Registro.SIM_NAO) Opcoes(
                    if (h.tipo == Tipo.CRIAR) listOf(true to "Feito", false to "Não feito") else listOf(false to "Dia limpo", true to "Recaída"),
                    feito,
                ) { feito = it }
                else Campo(if (h.unidade.isBlank()) "Quantidade" else "Quantidade (${h.unidade})", quanto, numerico = true, limite = 9) { quanto = it }
                Campo("Nota", nota, exemplo = "O que ajudou? O que atrapalhou?", limite = 300, linhas = 2) { nota = it }
            }
        },
        confirmButton = {
            Acao("Salvar dia") { if (valor != null && valor >= 0) { aoSalvar(h.comValor(dia, valor).comNota(dia, nota)); aoFechar() } }
        },
        dismissButton = { Box(Modifier.padding(end = 20.dp)) { Acao("Cancelar", Cor.apoio, aoFechar) } },
    )
}
