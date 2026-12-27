package com.gabrielneto.cadence

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as CorAndroid
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var hoje by mutableStateOf(LocalDate.now())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Moldura { Raiz(hoje) } }
    }

    // Quem deixa o app aberto de um dia para o outro volta e já vê o dia certo.
    override fun onResume() {
        super.onResume()
        hoje = LocalDate.now()
        if (Ajustes.pedidos) Nuvem.agendarPedidos(this)
    }
}

/** Tema, cor de fundo e barras do sistema combinando. */
@Composable
fun ComponentActivity.Moldura(conteudo: @Composable () -> Unit) {
    val cores = coresDe(Ajustes.tema, isSystemInDarkTheme())
    DisposableEffect(cores.escuro) {
        val barra = if (cores.escuro) SystemBarStyle.dark(CorAndroid.TRANSPARENT)
        else SystemBarStyle.light(CorAndroid.TRANSPARENT, CorAndroid.TRANSPARENT)
        enableEdgeToEdge(barra, barra)
        onDispose { }
    }
    Tema(cores) { Box(Modifier.fillMaxSize().background(cores.fundo).safeDrawingPadding()) { conteudo() } }
}

private fun contar(n: Int) = if (n == 1) "1 hábito" else "$n hábitos"

private fun Context.dizer(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_LONG).show()

@Composable
private fun Raiz(hoje: LocalDate) {
    val contexto = LocalContext.current
    val habitos by Repositorio.habitos.collectAsState()
    // Pilha de telas em texto: "painel/habito:3/editar:3".
    var pilha by rememberSaveable { mutableStateOf("painel") }
    var editando by remember { mutableStateOf<Pair<Int, LocalDate>?>(null) }
    var importar by remember { mutableStateOf<List<Habito>?>(null) }

    val abrir = { t: String -> pilha += "/$t" }
    val voltar = { pilha = pilha.substringBeforeLast('/', "painel") }
    val vista = LocalView.current
    LaunchedEffect(Unit) { Retorno.iniciar(contexto) }
    val tocar = { h: Habito, dia: LocalDate ->
        Repositorio.mudar { l -> l.trocar(h.id) { it.tocar(dia) } }
        val depois = Repositorio.habitos.value.find { it.id == h.id }
        // Desmarcar e registrar recaída não têm som nem vibração.
        if (depois != null && h.tipo == Tipo.CRIAR && depois.valor(dia) > h.valor(dia)) Retorno.marcou(vista, depois.feitoEm(dia, hoje))
        if (dia == hoje && Repositorio.habitos.value.find { it.id == h.id }?.feitoEm(hoje, hoje) == true) apagarAviso(contexto, h.id)
    }
    val segurar = { h: Habito, dia: LocalDate -> editando = h.id to dia }
    val apagar = { h: Habito -> cancelar(contexto, h.id); Repositorio.mudar { l -> l.filter { it.id != h.id } } }

    val pedirAviso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) contexto.dizer("Sem a permissão de notificação, o lembrete não aparece.")
    }
    val garantirAviso = {
        if (Build.VERSION.SDK_INT >= 33 &&
            contexto.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirAviso.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) try {
            contexto.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(habitos.paraJson().encodeToByteArray()) }
            contexto.dizer("Backup salvo.")
        } catch (e: Exception) {
            contexto.dizer("O backup não foi salvo. Escolha outra pasta e tente de novo.")
        }
    }
    val abrirArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) try {
            importar = lerJson(contexto.contentResolver.openInputStream(uri)!!.use { it.lerTexto() })
        } catch (e: Exception) {
            contexto.dizer("Este arquivo não é um backup do Cadence. Nada foi mudado.")
        }
    }

    val escopo = rememberCoroutineScope()
    var copias by remember { mutableStateOf<List<Copia>?>(null) }
    var token by remember { mutableStateOf("") }
    // O que fazer com o acesso ao Drive assim que ele chegar.
    var depois by remember { mutableStateOf<(String) -> Unit>({}) }
    fun recebeu(r: AuthorizationResult) = r.accessToken?.let { depois(it) } ?: contexto.dizer("O Google não liberou o acesso. Tente de novo.")
    val entrar = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        try {
            recebeu(Identity.getAuthorizationClient(contexto).getAuthorizationResultFromIntent(r.data))
        } catch (e: ApiException) {
            contexto.dizer("O Google Drive não foi conectado (código ${e.statusCode}).")
        }
    }
    val comAcesso = { fazer: (String) -> Unit ->
        depois = fazer
        Identity.getAuthorizationClient(contexto).authorize(Nuvem.pedido)
            .addOnSuccessListener { r ->
                val tela = r.pendingIntent
                if (r.hasResolution() && tela != null) entrar.launch(IntentSenderRequest.Builder(tela.intentSender).build()) else recebeu(r)
            }
            .addOnFailureListener { contexto.dizer("Não consegui falar com o Google. Confira a internet e tente de novo.") }
        Unit
    }
    val buscarCopias = { t: String ->
        token = t
        escopo.launch {
            try {
                val achadas = withContext(Dispatchers.IO) { Nuvem.listar(t) }
                if (achadas.isEmpty()) contexto.dizer("Ainda não há cópias nesta conta Google.") else copias = achadas
            } catch (e: Exception) {
                contexto.dizer("Não consegui buscar as cópias no Drive. Confira a internet e tente de novo.")
            }
        }
        Unit
    }

    BackHandler(pilha != "painel") { voltar() }
    val tela = pilha.substringAfterLast('/')
    val habito = tela.substringAfter(':', "").toIntOrNull()?.let { id -> habitos.find { it.id == id } }
    val categorias = habitos.map { it.categoria }.filter { it.isNotBlank() }.distinct()

    // O histórico abre como um balão por cima do painel, que continua montado atrás.
    val noBalao = tela.startsWith("habito") && habito != null
    val balao = remember { Animatable(0f) }
    var origem by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(noBalao, tela) { if (tela == "painel") balao.snapTo(0f) }
    if (tela == "painel" || noBalao) {
        Box(Modifier.atrasDoBalao(noBalao) { balao.value }) {
            TelaPainel(
                hoje, habitos, tocar, segurar, { h, de -> origem = de; abrir("habito:${h.id}") }, { abrir("novo") },
                { habitos.comEstatisticas().firstOrNull()?.let { abrir("numeros:${it.id}") } }, { abrir("ajustes") },
                { ids -> Repositorio.mudar { it.naOrdem(ids) } },
            )
        }
        if (noBalao) Balao(origem, balao, voltar) { fechar ->
            TelaHabito(
                habito!!, hoje, fechar, { abrir("editar:${habito.id}") }, { abrir("numeros:${habito.id}") },
                { tocar(habito, it) }, { segurar(habito, it) }, { compartilhar(contexto, habito, hoje) },
            )
        }
    } else key(pilha) {
        // A chave refaz a tela a cada troca, então a rolagem e os campos começam limpos.
        when {
            tela == "ajustes" -> TelaAjustes(
                habitos, voltar,
                aoTema = { Ajustes.mudarTema(it); atualizarWidgets(contexto) },
                aoRevisao = { Ajustes.mudarRevisao(it); agendarRevisao(contexto); if (it != null) garantirAviso() },
                aoRestaurar = { h ->
                    val ativo = h.copy(arquivado = false)
                    Repositorio.mudar { it.salvar(ativo) }
                    agendar(contexto, ativo)
                },
                aoApagar = apagar,
                aoExportar = { exportar.launch("cadence-$hoje.json") },
                aoImportar = { abrirArquivo.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                aoPedidos = { Ajustes.mudarPedidos(it); Nuvem.agendarPedidos(contexto); if (it) garantirAviso() },
                aoConectar = {
                    comAcesso { t ->
                        Ajustes.mudarNuvem(true)
                        Nuvem.agendarEnvio(contexto, agora = true)
                        // Num celular novo, oferece logo o que já está guardado.
                        if (habitos.isEmpty()) buscarCopias(t) else contexto.dizer("Google Drive conectado.")
                    }
                },
                aoEnviar = { Nuvem.agendarEnvio(contexto, agora = true); contexto.dizer("Enviando para o Google Drive.") },
                aoBuscarCopias = { comAcesso(buscarCopias) },
                aoDesconectar = { Nuvem.desligar(contexto); contexto.dizer("Backup desligado. As cópias já enviadas continuam no seu Drive.") },
            )
            tela == "novo" || (tela.startsWith("editar") && habito != null) -> TelaEditar(
                inicial = habito ?: Habito(id = 0, nome = "", cor = habitos.size, criadoEm = hoje),
                novo = habito == null, hoje = hoje, categorias = categorias, aoVoltar = voltar,
                aoSalvar = { editado ->
                    val h = if (habito == null) editado.copy(id = habitos.proximoId())
                    else editado.copy(valores = habito.valores, notas = habito.notas)
                    Repositorio.mudar { it.salvar(h) }
                    agendar(contexto, h)
                    if (h.lembretes.isNotEmpty()) garantirAviso()
                    voltar()
                },
                aoArquivar = {
                    val h = habito!!.copy(arquivado = true)
                    Repositorio.mudar { it.salvar(h) }
                    cancelar(contexto, h.id)
                    pilha = "painel"
                },
                aoApagar = { apagar(habito!!); pilha = "painel" },
            )
            tela.startsWith("numeros") && habito != null -> TelaNumeros(
                habitos.comEstatisticas(), habito, hoje, voltar,
                { pilha = pilha.substringBeforeLast('/') + "/numeros:${it.id}" }, { compartilhar(contexto, habito, hoje) },
            )
            // Hábito que deixou de existir, apagado por um pedido do computador.
            else -> LaunchedEffect(Unit) { pilha = "painel" }
        }
    }

    editando?.let { (id, dia) ->
        val h = habitos.find { it.id == id } ?: return@let
        EditarDia(h, dia, hoje, { editando = null }) { mudado -> Repositorio.mudar { it.salvar(mudado) } }
    }
    copias?.let { lista ->
        AlertDialog(
            onDismissRequest = { copias = null }, shape = CANTO, title = { Text("Qual cópia restaurar?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    lista.forEach { c ->
                        Acao("${c.dia.escrita()}, ${c.aparelho}") {
                            copias = null
                            escopo.launch {
                                try {
                                    importar = withContext(Dispatchers.IO) { Nuvem.baixar(token, c.id) }
                                } catch (e: Exception) {
                                    contexto.dizer("Não consegui abrir esta cópia. Nada foi mudado.")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Acao("Cancelar", Cor.apoio) { copias = null } },
        )
    }
    importar?.let { novos ->
        Confirmar(
            "Trocar tudo pelo backup?",
            "Sai o que está neste celular (${contar(habitos.size)}) e entra o que está no backup (${contar(novos.size)}).", "Trocar tudo",
            { importar = null },
        ) {
            habitos.forEach { cancelar(contexto, it.id) }
            Repositorio.mudar { novos }
            novos.forEach { agendar(contexto, it) }
            contexto.dizer("Backup restaurado.")
        }
    }
}
