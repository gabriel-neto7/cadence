package com.gabrielneto.cadence

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.ZonedDateTime

private const val CANAL = "lembretes"
const val ACAO_LEMBRAR = "com.gabrielneto.cadence.LEMBRAR"
const val ACAO_FEITO = "com.gabrielneto.cadence.FEITO"
const val ACAO_TOCAR = "com.gabrielneto.cadence.TOCAR"
const val ACAO_REVISAR = "com.gabrielneto.cadence.REVISAR"
private const val AVISO_REVISAO = -1
private const val AVISO_BACKUP = -2
private const val AVISO_PEDIDOS = -3

private fun Context.alarmes() = getSystemService(AlarmManager::class.java)
private fun Context.avisos() = getSystemService(NotificationManager::class.java)
private const val FIXO = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

fun criarCanal(contexto: Context) = contexto.avisos().createNotificationChannel(
    NotificationChannel(CANAL, "Lembretes", NotificationManager.IMPORTANCE_HIGH)
)

private fun disparo(contexto: Context, id: Int, n: Int) = PendingIntent.getBroadcast(
    contexto, id * 10 + n,
    Intent(contexto, LembreteReceiver::class.java).setAction(ACAO_LEMBRAR).putExtra("id", id).putExtra("n", n), FIXO,
)

// Não usa alarme exato, que pediria outra permissão. Pode atrasar com o celular parado.
private fun Context.marcar(lembrete: Lembrete, alvo: PendingIntent) = alarmes().setAndAllowWhileIdle(
    AlarmManager.RTC_WAKEUP, proximoDisparo(ZonedDateTime.now(), lembrete).toInstant().toEpochMilli(), alvo,
)

fun cancelar(contexto: Context, id: Int) {
    for (n in 0 until MAX_LEMBRETES) contexto.alarmes().cancel(disparo(contexto, id, n))
    apagarAviso(contexto, id)
}

fun agendar(contexto: Context, habito: Habito) {
    for (n in 0 until MAX_LEMBRETES) contexto.alarmes().cancel(disparo(contexto, habito.id, n))
    if (!habito.arquivado) habito.lembretes.forEachIndexed { n, l -> contexto.marcar(l, disparo(contexto, habito.id, n)) }
}

fun agendarRevisao(contexto: Context) {
    val alvo = PendingIntent.getBroadcast(
        contexto, 0, Intent(contexto, LembreteReceiver::class.java).setAction(ACAO_REVISAR), FIXO,
    )
    contexto.alarmes().cancel(alvo)
    Ajustes.revisao?.let { contexto.marcar(Lembrete(it), alvo) }
}

fun agendarTudo(contexto: Context) {
    Repositorio.habitos.value.forEach { agendar(contexto, it) }
    agendarRevisao(contexto)
}

fun apagarAviso(contexto: Context, id: Int) = contexto.avisos().cancel(id)

fun abrirApp(contexto: Context): PendingIntent =
    PendingIntent.getActivity(contexto, 0, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

private fun aviso(contexto: Context, titulo: String, texto: String) = NotificationCompat.Builder(contexto, CANAL)
    .setSmallIcon(R.drawable.ic_feito).setColor(0xFF5B4BB0.toInt())
    .setContentTitle(titulo).setContentText(texto)
    .setContentIntent(abrirApp(contexto)).setAutoCancel(true)

private fun avisar(contexto: Context, h: Habito, dia: LocalDate) {
    val texto = if (h.registro == Registro.SIM_NAO) h.descricao else h.diaTexto(dia, dia)
    val b = aviso(contexto, "${h.emoji} ${h.nome}", texto)
    if (h.tipo == Tipo.CRIAR) {
        // O dia vai junto: tocar depois da meia-noite marca o dia do aviso.
        val toque = Intent(contexto, LembreteReceiver::class.java).setAction(ACAO_FEITO)
            .putExtra("id", h.id).putExtra("dia", dia.toString())
        val rotulo = if (h.registro == Registro.SIM_NAO) "Feito" else "Somar ${h.comUnidade(h.passo)}"
        b.addAction(0, rotulo, PendingIntent.getBroadcast(contexto, h.id, toque, FIXO))
    }
    // Sem a permissão de notificação, o Android só ignora esta chamada.
    contexto.avisos().notify(h.id, b.build())
}

fun avisarBackup(contexto: Context, motivo: String) = contexto.avisos()
    .notify(AVISO_BACKUP, aviso(contexto, "O backup parou", "$motivo Abra os Ajustes do Cadence.").build())

fun avisarPedidos(contexto: Context, texto: String) = contexto.avisos()
    .notify(AVISO_PEDIDOS, "Demanda solicitada ao Claude atendida e já registrada: $texto".let {
        aviso(contexto, "Cadence atualizado", it).setStyle(NotificationCompat.BigTextStyle().bigText(it)).build()
    })

class LembreteReceiver : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val hoje = LocalDate.now()
        if (intent.action == ACAO_REVISAR) {
            val faltam = Repositorio.habitos.value.ativos().filter { it.pendente(hoje) }
            val texto = if (faltam.isEmpty()) "Tudo feito hoje." else "Falta: " + faltam.joinToString(", ") { it.nome }
            contexto.avisos().notify(AVISO_REVISAO, aviso(contexto, "Como foi o dia?", texto).build())
            agendarRevisao(contexto)
            return
        }
        val id = intent.getIntExtra("id", -1)
        val habito = Repositorio.habitos.value.find { it.id == id } ?: return
        when (intent.action) {
            ACAO_LEMBRAR -> {
                val n = intent.getIntExtra("n", -1)
                val lembrete = habito.lembretes.getOrNull(n) ?: return
                if (habito.arquivado) return
                if (habito.tipo == Tipo.LARGAR || habito.pendente(hoje)) avisar(contexto, habito, hoje)
                contexto.marcar(lembrete, disparo(contexto, id, n))
            }
            ACAO_FEITO -> {
                val dia = LocalDate.parse(intent.getStringExtra("dia") ?: return)
                // No sim ou não só marca: um aviso velho não pode desmarcar o que já foi feito.
                if (habito.registro != Registro.SIM_NAO || !habito.feitoEm(dia, hoje))
                    Repositorio.mudar { l -> l.trocar(id) { it.tocar(dia) } }
                val agora = Repositorio.habitos.value.first { it.id == id }
                if (agora.feitoEm(dia, hoje)) apagarAviso(contexto, id) else avisar(contexto, agora, dia)
            }
            ACAO_TOCAR -> {
                Repositorio.mudar { l -> l.trocar(id) { it.tocar(hoje) } }
                if (Repositorio.habitos.value.first { it.id == id }.feitoEm(hoje, hoje)) apagarAviso(contexto, id)
            }
        }
    }
}

private val ACOES_DO_ANDROID = setOf(
    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
)

class ReagendarReceiver : BroadcastReceiver() {
    // Só o Android consegue mandar estes avisos. Sem conferir, outro app faria os lembretes serem refeitos sem parar.
    override fun onReceive(contexto: Context, intent: Intent) { if (intent.action in ACOES_DO_ANDROID) agendarTudo(contexto) }
}
