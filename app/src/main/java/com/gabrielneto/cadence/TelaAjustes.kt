package com.gabrielneto.cadence

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun quandoFoi(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val dia = if (t.toLocalDate() == LocalDate.now()) "hoje" else t.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT))
    return "$dia às ${horaTexto(t.hour * 60 + t.minute)}"
}

@Composable
private fun Chave(texto: String, ligada: Boolean, aoMudar: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(ligada, role = Role.Switch, onValueChange = aoMudar).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(texto, Modifier.weight(1f), style = Letra.corpo)
    Switch(ligada, null)
}

@Composable
fun TelaAjustes(
    habitos: List<Habito>, aoVoltar: () -> Unit, aoTema: (TemaApp) -> Unit, aoRevisao: (Int?) -> Unit,
    aoRestaurar: (Habito) -> Unit, aoApagar: (Habito) -> Unit, aoExportar: () -> Unit, aoImportar: () -> Unit,
    aoPedidos: (Boolean) -> Unit, aoConectar: () -> Unit, aoEnviar: () -> Unit, aoBuscarCopias: () -> Unit, aoDesconectar: () -> Unit,
) {
    var hora by remember { mutableStateOf(false) }
    var apagando by remember { mutableStateOf<Habito?>(null) }
    val arquivados = habitos.filter { it.arquivado }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Topo(aoVoltar)
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Titulo("Ajustes")
            Secao("Tema")
            Opcoes(TemaApp.entries.map { it to it.nome }, Ajustes.tema, aoTema)

            Secao("Ao marcar")
            Chave("Som", Ajustes.som, Ajustes::mudarSom)
            Chave("Vibração", Ajustes.vibracao, Ajustes::mudarVibracao)

            Secao("Revisar o dia")
            Row(
                Modifier.fillMaxWidth().toggleable(Ajustes.revisao != null, role = Role.Switch) { aoRevisao(if (it) 21 * 60 else null) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Um aviso por dia com o que ainda falta.", Modifier.weight(1f).padding(end = 12.dp), style = Letra.corpo)
                Switch(Ajustes.revisao != null, null)
            }
            Ajustes.revisao?.let { Acao("Às ${horaTexto(it)}. Mudar horário") { hora = true } }

            if (arquivados.isNotEmpty()) {
                Secao("Arquivados")
                arquivados.forEach { h ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                        Text("${h.emoji} ${h.nome}", Modifier.weight(1f), style = Letra.corpo)
                        Acao("Restaurar") { aoRestaurar(h) }
                        Acao("Apagar", Cor.atual.erro) { apagando = h }
                    }
                }
            }
            val feitas = habitos.tarefasFeitas(LocalDate.now())
            if (feitas.isNotEmpty()) {
                Secao("Tarefas feitas")
                feitas.forEach { h ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                        Text("${h.emoji} ${h.nome}", Modifier.weight(1f), style = Letra.corpo)
                        Acao("Apagar", Cor.atual.erro) { apagando = h }
                    }
                }
            }
            Secao("Backup no Google Drive")
            if (!Ajustes.nuvem) {
                Text(
                    "Envia sozinho para a sua conta Google, minutos depois de cada mudança. Se perder o celular, é só entrar com a mesma conta no novo.",
                    style = Letra.corpo,
                )
                Principal("Conectar Google Drive", Modifier.padding(top = 12.dp), aoClicar = aoConectar)
            } else {
                val erro = Ajustes.erroDaNuvem
                if (erro != null) {
                    Text("O backup parou. $erro", style = Letra.corpo.copy(color = Cor.atual.erro))
                    Principal("Entrar de novo", Modifier.padding(vertical = 12.dp), aoClicar = aoConectar)
                }
                Text(
                    Ajustes.ultimoEnvio?.let { "Último envio: ${quandoFoi(it)}." } ?: if (erro == null) "Primeiro envio a caminho." else "Nada foi enviado ainda.",
                    style = Letra.corpo,
                )
                Ajustes.conta?.let { Text("Conta: $it", style = Letra.corpo) }
                Text("Ficam guardadas as cópias dos últimos ${Nuvem.GUARDAR} dias de uso.", style = Letra.apoio)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Acao("Enviar agora", aoClicar = aoEnviar)
                    Acao("Restaurar do Drive", aoClicar = aoBuscarCopias)
                    Acao("Desconectar", Cor.apoio, aoDesconectar)
                }
                Secao("Pedidos ao Claude")
                Row(
                    Modifier.fillMaxWidth().toggleable(Ajustes.pedidos, role = Role.Switch, onValueChange = aoPedidos),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Aceitar mudanças pedidas ao Claude no computador ligado a esta conta. Deixe desligado se não usa.",
                        Modifier.weight(1f).padding(end = 12.dp), style = Letra.corpo,
                    )
                    Switch(Ajustes.pedidos, null)
                }
                if (Ajustes.pedidos) {
                    Text(
                        Ajustes.ultimaBusca?.let { "Última busca: ${quandoFoi(it)}. ${Ajustes.erroDaBusca ?: ""}".trim() } ?: "Procurando pedidos.",
                        style = if (Ajustes.erroDaBusca == null) Letra.apoio else Letra.apoio.copy(color = Cor.atual.erro),
                    )
                    Acao("Buscar agora") { aoPedidos(true) }
                }
            }

            Secao("Backup em arquivo")
            Text("Guarda hábitos, histórico e notas num arquivo seu, na pasta que você escolher.", style = Letra.corpo)
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                if (habitos.isNotEmpty()) Acao("Salvar backup", aoClicar = aoExportar)
                Acao("Restaurar backup", aoClicar = aoImportar)
            }
            Secao("Widgets")
            Text("Na tela inicial do celular, segure um espaço vazio, toque em Widgets e procure Cadence.", style = Letra.corpo)
        }
    }
    if (hora) EscolherHora(Ajustes.revisao ?: (21 * 60), { hora = false }) { aoRevisao(it); hora = false }
    apagando?.let { h ->
        Confirmar("Apagar ${h.nome}?", "O histórico e as notas deste hábito vão embora, sem volta.", "Apagar hábito", { apagando = null }) { aoApagar(h) }
    }
}
