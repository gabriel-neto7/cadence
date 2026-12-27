package com.gabrielneto.cadence

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class TemaApp(val nome: String) { SISTEMA("Sistema"), CLARO("Claro"), ESCURO("Escuro"), PRETO("Preto") }
enum class Visao(val nome: String) { GRADE("Grade"), DUPLA("Colunas"), DIAS("7 dias"), MES("Mês") }

/** Preferências deste celular. Não entram no backup. */
object Ajustes {
    private lateinit var prefs: SharedPreferences
    var tema by mutableStateOf(TemaApp.SISTEMA); private set
    var visao by mutableStateOf(Visao.GRADE); private set
    /** Minutos do aviso para revisar o dia, ou null se desligado. */
    var revisao by mutableStateOf<Int?>(null); private set
    var versaoVista: Int
        get() = prefs.getInt("versao", 0)
        set(v) = prefs.edit { putInt("versao", v) }

    /** O que acontece ao marcar, além da animação. */
    var som by mutableStateOf(true); private set
    var vibracao by mutableStateOf(true); private set

    /** Backup no Drive ligado. */
    var nuvem by mutableStateOf(false); private set
    /** Aceitar pedidos deixados pelo Claude na pasta do app. Desligado até a pessoa ligar. */
    var pedidos by mutableStateOf(false); private set
    /** Conta Google do backup, só para mostrar na tela. */
    var conta by mutableStateOf<String?>(null); private set
    var ultimoEnvio by mutableStateOf<Long?>(null); private set
    var erroDaNuvem by mutableStateOf<String?>(null); private set
    /** Identifica este celular nas cópias do Drive. */
    val instalacao: String
        get() = prefs.getString("instalacao", null)
            ?: java.util.UUID.randomUUID().toString().take(8).also { prefs.edit { putString("instalacao", it) } }

    fun iniciar(contexto: Context) {
        prefs = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        tema = TemaApp.entries.find { it.name == prefs.getString("tema", null) } ?: TemaApp.SISTEMA
        visao = Visao.entries.find { it.name == prefs.getString("visao", null) } ?: Visao.GRADE
        revisao = prefs.getInt("revisao", -1).takeIf { it >= 0 }
        som = prefs.getBoolean("som", true)
        vibracao = prefs.getBoolean("vibracao", true)
        nuvem = prefs.getBoolean("nuvem", false)
        pedidos = prefs.getBoolean("pedidos", false)
        ultimaBusca = prefs.getLong("busca", 0).takeIf { it > 0 }
        erroDaBusca = prefs.getString("erroBusca", null)
        conta = prefs.getString("conta", null)
        ultimoEnvio = prefs.getLong("envio", 0).takeIf { it > 0 }
        erroDaNuvem = prefs.getString("erro", null)
    }

    fun mudarTema(t: TemaApp) { tema = t; prefs.edit { putString("tema", t.name) } }
    fun mudarVisao(v: Visao) { visao = v; prefs.edit { putString("visao", v.name) } }
    fun mudarSom(ligado: Boolean) { som = ligado; prefs.edit { putBoolean("som", ligado) } }
    fun mudarVibracao(ligada: Boolean) { vibracao = ligada; prefs.edit { putBoolean("vibracao", ligada) } }
    fun mudarRevisao(m: Int?) { revisao = m; prefs.edit { putInt("revisao", m ?: -1) } }

    fun mudarPedidos(ligado: Boolean) { pedidos = ligado; prefs.edit { putBoolean("pedidos", ligado) } }
    /** Quando o app procurou pedidos pela última vez, e o erro, se não conseguiu. */
    var ultimaBusca by mutableStateOf<Long?>(null); private set
    var erroDaBusca by mutableStateOf<String?>(null); private set
    fun anotarBusca(quando: Long, erro: String?) {
        ultimaBusca = quando; erroDaBusca = erro
        prefs.edit { putLong("busca", quando); putString("erroBusca", erro) }
    }
    fun anotarConta(c: String?) { conta = c; prefs.edit { putString("conta", c) } }

    /** Os últimos pedidos aplicados: se a rede cair antes de apagar o arquivo, ele não é aplicado de novo. */
    fun jaAplicado(pedido: String) = pedido in prefs.getString("aplicados", "")!!.split('|')
    fun anotarAplicado(pedido: String) =
        prefs.edit(commit = true) { putString("aplicados", (prefs.getString("aplicados", "")!!.split('|') + pedido).takeLast(50).joinToString("|")) }

    fun mudarNuvem(ligada: Boolean) { nuvem = ligada; erroDaNuvem = null; prefs.edit { putBoolean("nuvem", ligada); remove("erro") } }
    fun anotarEnvio(quando: Long?, erro: String?) {
        if (quando != null) ultimoEnvio = quando
        erroDaNuvem = erro
        prefs.edit { if (quando != null) putLong("envio", quando); putString("erro", erro) }
    }

    fun habitoDoWidget(widget: Int) = prefs.getInt("widget-$widget", -1)
    fun ligarWidget(widget: Int, habito: Int) = prefs.edit { putInt("widget-$widget", habito) }
    fun soltarWidget(widget: Int) = prefs.edit { remove("widget-$widget") }
}
