package com.gabrielneto.cadence

import android.app.Application
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repositorio.iniciar(this)
        Ajustes.iniciar(this)
        Repositorio.aoMudar = { atualizarWidgets(this); Nuvem.agendarEnvio(this) }
        criarCanal(this)
        // Ao abrir pela primeira vez depois de atualizar, refaz os alarmes.
        // Só nessa hora: refazer sempre poderia pular um lembrete que está atrasado.
        val versao = packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
        if (Ajustes.versaoVista != versao) {
            agendarTudo(this)
            Ajustes.versaoVista = versao
        }
    }
}

/** Guarda tudo num único arquivo JSON, na área privada do app. */
object Repositorio {
    private lateinit var arquivo: File
    private val estado = MutableStateFlow<List<Habito>>(emptyList())
    val habitos: StateFlow<List<Habito>> = estado
    var aoMudar: () -> Unit = {}

    fun iniciar(contexto: Context) {
        arquivo = File(contexto.filesDir, "cadence.json")
        if (!arquivo.exists()) return
        try {
            estado.value = lerJson(arquivo.readText())
        } catch (e: Exception) {
            // Não joga fora: guarda uma cópia antes que algo novo seja gravado por cima.
            arquivo.copyTo(File(contexto.filesDir, "cadence-ilegivel-${System.currentTimeMillis()}.json"))
        }
    }

    @Synchronized
    fun mudar(transformar: (List<Habito>) -> List<Habito>) {
        val novo = transformar(estado.value)
        // Grava ao lado e só depois troca: se a bateria acabar no meio, o arquivo antigo continua inteiro.
        val temporario = File(arquivo.path + ".tmp")
        temporario.outputStream().use {
            it.write(novo.paraJson().encodeToByteArray())
            it.fd.sync()
        }
        Files.move(temporario.toPath(), arquivo.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        estado.value = novo
        aoMudar()
    }
}
