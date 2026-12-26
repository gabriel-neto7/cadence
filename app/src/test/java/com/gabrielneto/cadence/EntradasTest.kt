package com.gabrielneto.cadence

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** As partes do app que outro aplicativo do celular consegue chamar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EntradasTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val alarmes get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @Test fun `outro app nao abre a lista de habitos pela escolha de widget`() {
        listOf(999, AppWidgetManager.INVALID_APPWIDGET_ID).forEach { id ->
            val tela = Robolectric.buildActivity(
                EscolherHabitoActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            ).create()
            assertTrue("widget $id", tela.get().isFinishing)
        }
    }

    @Test fun `so aviso do android refaz os lembretes`() {
        Ajustes.mudarRevisao(60)
        agendarRevisao(app)
        assertEquals(1, alarmes.size)
        // Sem alarme nenhum: se o aviso falso fosse aceito, ele voltaria.
        app.getSystemService(AlarmManager::class.java).cancelAll()
        ReagendarReceiver().onReceive(app, Intent("qualquer.coisa"))
        ReagendarReceiver().onReceive(app, Intent())
        assertEquals(0, alarmes.size)
        ReagendarReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(1, alarmes.size)
        Ajustes.mudarRevisao(null)
    }
}
