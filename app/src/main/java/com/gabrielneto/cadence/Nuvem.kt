package com.gabrielneto.cadence

import android.content.Context
import android.os.Build
import androidx.work.*
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Uma cópia guardada no Drive. O nome diz de qual celular e de que dia ela é. */
data class Copia(val id: String, val aparelho: String, val dia: LocalDate)

class ErroDaNuvem(val codigo: Int) : IOException("Drive respondeu $codigo")

/**
 * Backup na conta Google de quem usa. O app só enxerga a própria pasta escondida (appDataFolder),
 * nunca os outros arquivos do Drive.
 */
object Nuvem {
    const val GUARDAR = 30
    private const val API = "https://www.googleapis.com/drive/v3/files"
    private const val ENVIO = "https://www.googleapis.com/upload/drive/v3/files"

    val pedido: AuthorizationRequest by lazy {
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata"))).build()
    }

    const val PEDIDO = "cadence-pedido_"
    const val RESPOSTA = "cadence-resposta_"

    /** Trocado nos testes. */
    var http: (metodo: String, url: String, token: String, tipo: String?, corpo: String?) -> String = ::pedir

    private fun nome(instalacao: String, aparelho: String, dia: LocalDate) =
        "cadence_${instalacao}_${aparelho.replace(Regex("[^A-Za-z0-9 -]"), "")}_$dia.json"

    private fun listarTudo(token: String): List<Pair<String, String>> {
        val achados = mutableListOf<Pair<String, String>>()
        var pagina = ""
        do {
            val r = JSONObject(http("GET", "$API?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name)$pagina", token, null, null))
            val f = r.getJSONArray("files")
            for (i in 0 until f.length()) f.getJSONObject(i).let { achados += it.getString("id") to it.getString("name") }
            pagina = r.optString("nextPageToken").let { if (it.isEmpty()) "" else "&pageToken=" + URLEncoder.encode(it, "UTF-8") }
        } while (pagina.isNotEmpty())
        return achados
    }

    private fun criar(token: String, nome: String, texto: String) {
        val limite = "cadence-divisa"
        val dados = JSONObject().put("name", nome).put("parents", org.json.JSONArray(listOf("appDataFolder")))
        val corpo = "--$limite\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$dados\r\n" +
            "--$limite\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$texto\r\n--$limite--\r\n"
        http("POST", "$ENVIO?uploadType=multipart", token, "multipart/related; boundary=$limite", corpo)
    }

    fun conta(token: String): String =
        JSONObject(http("GET", "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)", token, null, null)).getJSONObject("user").getString("emailAddress")

    /**
     * Aplica os pedidos na ordem em que foram feitos e responde a cada um com outro arquivo.
     * [aplicar] devolve o que mudou, em palavras, ou lança um erro sem ter mudado nada.
     */
    @Synchronized
    fun atender(token: String, jaAplicado: (String) -> Boolean, aplicar: (String, String) -> String): List<String> {
        val feitos = mutableListOf<String>()
        listarTudo(token).filter { it.second.startsWith(PEDIDO) }.sortedBy { it.second }.forEach { (id, nome) ->
            val pedido = nome.removePrefix(PEDIDO).removeSuffix(".json")
            if (!jaAplicado(pedido)) {
                val texto = http("GET", "$API/$id?alt=media", token, null, null)
                val r = JSONObject()
                try {
                    aplicar(pedido, texto).let { feitos += it; r.put("ok", true).put("texto", it) }
                } catch (e: Exception) {
                    r.put("ok", false).put("texto", e.message ?: "$e")
                }
                criar(token, "$RESPOSTA$pedido.json", r.toString())
            }
            http("DELETE", "$API/$id", token, null, null)
        }
        return feitos
    }

    fun listar(token: String): List<Copia> = listarTudo(token).mapNotNull { (id, nome) ->
        val p = nome.removeSuffix(".json").split("_")
        if (p.size != 4 || p[0] != "cadence") null else runCatching { Copia(id, p[2], LocalDate.parse(p[3])) }.getOrNull()
    }.sortedByDescending { it.dia }

    fun baixar(token: String, id: String): List<Habito> = lerJson(http("GET", "$API/$id?alt=media", token, null, null))

    /**
     * Uma cópia por dia e por celular. Guarda as últimas [GUARDAR] deste celular e não mexe nas dos outros.
     * Um envio por vez: dois juntos criariam duas cópias do mesmo dia.
     */
    @Synchronized
    fun enviar(token: String, habitos: List<Habito>, instalacao: String, aparelho: String, hoje: LocalDate) {
        // Um app recém-instalado e vazio não pode ocupar o lugar de uma cópia boa.
        if (habitos.isEmpty()) return
        val arquivo = nome(instalacao, aparelho, hoje)
        val existentes = listarTudo(token)
        val deHoje = existentes.find { it.second == arquivo }
        val texto = habitos.paraJson()
        if (deHoje != null) http("PATCH", "$ENVIO/${deHoje.first}?uploadType=media", token, "application/json; charset=UTF-8", texto)
        else criar(token, arquivo, texto)
        existentes.filter { it.second == arquivo && it.first != deHoje?.first }.forEach { http("DELETE", "$API/${it.first}", token, null, null) }
        existentes.filter { it.second.startsWith("cadence_${instalacao}_") && it.second != arquivo }
            .sortedByDescending { it.second.substringAfterLast('_') }.drop(GUARDAR - 1)
            .forEach { http("DELETE", "$API/${it.first}", token, null, null) }
    }

    private fun pedir(metodo: String, url: String, token: String, tipo: String?, corpo: String?): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            // O HttpURLConnection antigo não conhece PATCH em toda versão; o Drive aceita o cabeçalho abaixo.
            if (metodo == "PATCH") { c.requestMethod = "POST"; c.setRequestProperty("X-HTTP-Method-Override", "PATCH") } else c.requestMethod = metodo
            c.setRequestProperty("Authorization", "Bearer $token")
            if (corpo != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", tipo)
                c.outputStream.use { it.write(corpo.encodeToByteArray()) }
            }
            if (c.responseCode !in 200..299) throw ErroDaNuvem(c.responseCode)
            return c.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            c.disconnect()
        }
    }

    /** Envia pouco depois de cada mudança e, por garantia, uma vez por dia. */
    fun agendarEnvio(contexto: Context, agora: Boolean = false) {
        if (!Ajustes.nuvem) return
        val rede = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val espera = if (agora) 0L else 5L
        WorkManager.getInstance(contexto).enqueueUniqueWork(
            "envio", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<EnviarBackup>().setConstraints(rede).setInitialDelay(espera, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build(),
        )
        WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(
            "envio-diario", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<EnviarBackup>(1, TimeUnit.DAYS).setConstraints(rede).build(),
        )
    }

    /** Procura pedidos ao abrir o app e, com ele fechado, a cada 15 minutos, o mínimo que o Android aceita. */
    fun agendarPedidos(contexto: Context) {
        val fila = WorkManager.getInstance(contexto)
        if (!Ajustes.nuvem || !Ajustes.pedidos) { fila.cancelUniqueWork("pedidos"); fila.cancelUniqueWork("pedidos-regular"); return }
        val rede = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fila.enqueueUniqueWork("pedidos", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<BuscarPedidos>().setConstraints(rede).build())
        fila.enqueueUniquePeriodicWork(
            "pedidos-regular", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BuscarPedidos>(15, TimeUnit.MINUTES).setConstraints(rede).build(),
        )
    }

    fun desligar(contexto: Context) {
        Ajustes.mudarNuvem(false)
        Ajustes.mudarPedidos(false)
        Ajustes.anotarConta(null)
        agendarPedidos(contexto)
        WorkManager.getInstance(contexto).cancelUniqueWork("envio")
        WorkManager.getInstance(contexto).cancelUniqueWork("envio-diario")
    }
}

class BuscarPedidos(contexto: Context, dados: WorkerParameters) : Worker(contexto, dados) {
    override fun doWork(): Result {
        if (!Ajustes.nuvem || !Ajustes.pedidos) return Result.success()
        return try {
            val r = Tasks.await(Identity.getAuthorizationClient(applicationContext).authorize(Nuvem.pedido), 60, TimeUnit.SECONDS)
            // Sem acesso, quem avisa é o backup.
            val token = r.accessToken
            if (token == null) { Ajustes.anotarBusca(System.currentTimeMillis(), "O Google pediu para entrar de novo."); return Result.success() }
            val feitos = Nuvem.atender(token, Ajustes::jaAplicado) { pedido, texto -> aplicarPedido(applicationContext, pedido, texto) }
            if (feitos.isNotEmpty()) {
                avisarPedidos(applicationContext, feitos.joinToString(" "))
                Nuvem.agendarEnvio(applicationContext, agora = true)
            }
            Ajustes.anotarBusca(System.currentTimeMillis(), null)
            Result.success()
        } catch (e: Exception) {
            // Fica para a próxima busca: o pedido continua na pasta.
            Ajustes.anotarBusca(System.currentTimeMillis(), "Não consegui falar com o Google Drive.")
            Result.success()
        }
    }
}

class EnviarBackup(contexto: Context, dados: WorkerParameters) : Worker(contexto, dados) {
    override fun doWork(): Result {
        if (!Ajustes.nuvem) return Result.success()
        return try {
            val r = Tasks.await(Identity.getAuthorizationClient(applicationContext).authorize(Nuvem.pedido), 60, TimeUnit.SECONDS)
            val token = r.accessToken
            if (r.hasResolution() || token == null) return falhou("O Google pediu para entrar de novo.")
            Nuvem.enviar(token, Repositorio.habitos.value, Ajustes.instalacao, Build.MODEL, LocalDate.now())
            Ajustes.anotarEnvio(System.currentTimeMillis(), null)
            runCatching { Ajustes.anotarConta(Nuvem.conta(token)) }
            Result.success()
        } catch (e: ErroDaNuvem) {
            if (e.codigo >= 500 || e.codigo == 429) tentarDeNovo() else falhou("O Google Drive recusou o envio (código ${e.codigo}).")
        } catch (e: Exception) {
            tentarDeNovo()
        }
    }

    private fun tentarDeNovo() = if (runAttemptCount < 5) Result.retry() else falhou("Sem conexão com o Google Drive.")

    /** Backup que para em silêncio é o pior caso: avisa na tela e por notificação. */
    private fun falhou(motivo: String): Result {
        if (Ajustes.erroDaNuvem == null) avisarBackup(applicationContext, motivo)
        Ajustes.anotarEnvio(null, motivo)
        return Result.failure()
    }
}
