package com.gabrielneto.cadence

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Art déco: noite azul, latão e papel. Estilo inspirado no site ailair.akitaonrails.com. */
class Cores(
    val escuro: Boolean, val fundo: Color, val cartao: Color, val linha: Color, val texto: Color, val apoio: Color,
    val raio: Color, val vazio: Color, val arcoDentro: Color, val arcoFora: Color,
) {
    val latao = Color(0xFFD3AB4E)
    val sobreLatao = Color(0xFF001624)
    /** Latão legível como texto. */
    val acao = if (escuro) Color(0xFFE0B85C) else Color(0xFF735601)
    /** Contorno de campos e botões: contraste acima de 3 com o fundo. */
    val borda = if (escuro) Color(0xFF5F7F93) else Color(0xFF8C7B5C)
    val erro = if (escuro) Color(0xFFFEABA0) else Color(0xFF903129)
    val sobreHabito = if (escuro) Color(0xFF001624) else Color.White

    fun habito(indice: Int): Color {
        val (e, c) = CORES_DE_HABITO[Math.floorMod(indice, CORES_DE_HABITO.size)]
        return Color(if (escuro) e else c)
    }
    /** Fundo da carta de um hábito pendente. A letra em cima é [sobreHabito]. */
    fun carta(indice: Int): Color = if (escuro) lerp(fundo, habito(indice), .95f) else habito(indice)
}

/** Para cada cor, o tom do tema escuro e o do claro. */
val CORES_DE_HABITO = listOf(
    0xFF19A875 to 0xFF006644, 0xFF48A1DB to 0xFF005B88, 0xFFE78A45 to 0xFFA3560F, 0xFFD486A6 to 0xFF892F59,
    0xFF47C7C8 to 0xFF006263, 0xFFE2574C to 0xFF903129, 0xFFA47BD0 to 0xFF663E8E, 0xFFD3AB4E to 0xFF8A6A0A,
)
val NOMES_DE_COR = listOf("Jade", "Azul", "Cobre", "Malva", "Pátina", "Vermelho", "Ametista", "Latão")

private val claras = Cores(
    false, Color(0xFFF6ECD7), Color(0xFFFDF6E9), Color(0xFFCDBB9E), Color(0xFF002539), Color(0xFF3B5669),
    Color(0xFFEFE1C0), Color(0xFFE6D9BD), Color.White, Color(0xFFC7EDED),
)
private fun escuras(fundo: Color, cartao: Color, raio: Color) = Cores(
    true, fundo, cartao, Color(0xFF2D4C60), Color(0xFFF3E6CE), Color(0xFFCABCA1),
    raio, Color(0xFF1A4052), Color(0xFFFFF8E8), Color(0xFFE2C27A), // arco aceso: a logo é preta e prata, e precisa de luz atrás
)
private val noite = escuras(Color(0xFF001624), Color(0xFF022133), Color(0xFF0F2530))
private val preto = escuras(Color.Black, Color(0xFF07121A), Color(0xFF0D171C))

fun coresDe(tema: TemaApp, sistemaEscuro: Boolean) = when (tema) {
    TemaApp.SISTEMA -> if (sistemaEscuro) noite else claras
    TemaApp.CLARO -> claras
    TemaApp.ESCURO -> noite
    TemaApp.PRETO -> preto
}

/** Para o que é desenhado fora da tela do app: widgets e imagem compartilhada. */
fun coresDe(contexto: Context) = coresDe(
    Ajustes.tema,
    contexto.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
)

object Cor {
    var atual by mutableStateOf(claras)
    val fundo get() = atual.fundo
    val cartao get() = atual.cartao
    val linha get() = atual.linha
    val texto get() = atual.texto
    val apoio get() = atual.apoio
    val latao get() = atual.latao
    val acao get() = atual.acao
    val borda get() = atual.borda
}

// Um arquivo por peso. O Android da Xiaomi ignora o peso pedido a uma fonte variável e usa o mais fino.
private val limelight = FontFamily(Font(R.font.limelight))
private val newsreader = FontFamily(Font(R.font.newsreader_650, FontWeight(650)))
private val josefin = FontFamily(Font(R.font.josefin_600, FontWeight(600)), Font(R.font.josefin_700, FontWeight(700)))
private val serif = FontFamily(Font(R.font.serif_400, FontWeight(400)))
private val grotesca = FontFamily(
    Font(R.font.bricolage_500, FontWeight(500)), Font(R.font.bricolage_650, FontWeight(650)), Font(R.font.bricolage_800, FontWeight(800)),
)

object Letra {
    val titulo get() = TextStyle(fontFamily = limelight, fontSize = 36.sp, lineHeight = 38.sp, color = Cor.texto)
    val numero get() = titulo.copy(fontSize = 30.sp, lineHeight = 34.sp)
    val nome get() = TextStyle(
        fontFamily = newsreader, fontWeight = FontWeight(650), fontSize = 21.sp, lineHeight = 25.sp,
        letterSpacing = (-0.012).em, color = Cor.texto,
    )
    val corpo get() = TextStyle(fontFamily = serif, fontSize = 16.sp, lineHeight = 23.sp, color = Cor.texto)
    val apoio get() = corpo.copy(fontSize = 15.sp, lineHeight = 21.sp, color = Cor.apoio)
    val placa get() = TextStyle(
        fontFamily = josefin, fontWeight = FontWeight(600), fontSize = 16.sp, lineHeight = 20.sp,
        letterSpacing = 0.02.em, color = Cor.texto,
    )
    /** Texto dentro de botão e de caixa preenchida: o mais grosso, para ler de relance. */
    val botao get() = placa.copy(fontWeight = FontWeight(700), fontSize = 17.sp)
    val rotulo get() = placa.copy(fontSize = 15.sp, color = Cor.apoio)

    // O visual novo, usado na tela inicial e nos widgets. As outras telas ainda usam os de cima.
    private fun nova(peso: Int, tamanho: Float, linha: Float, aperto: Float = 0f) = TextStyle(
        fontFamily = grotesca, fontWeight = FontWeight(peso), fontSize = tamanho.sp, lineHeight = linha.sp, letterSpacing = aperto.em, color = Cor.texto,
    )
    val manchete get() = nova(800, 44f, 44f, -.035f)
    val carta get() = nova(650, 25f, 29f, -.012f)
    val conta get() = nova(800, 32f, 35f, -.03f)
    val aba get() = nova(650, 16f, 20f)
    val miudo get() = nova(500, 15f, 20f).copy(color = Cor.apoio)
}

@Composable
fun Tema(cores: Cores, conteudo: @Composable () -> Unit) {
    Cor.atual = cores
    val base = if (cores.escuro) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = cores.latao, onPrimary = cores.sobreLatao,
            primaryContainer = cores.latao, onPrimaryContainer = cores.sobreLatao,
            tertiaryContainer = cores.latao, onTertiaryContainer = cores.sobreLatao,
            background = cores.fundo, onBackground = cores.texto, surface = cores.fundo, onSurface = cores.texto,
            onSurfaceVariant = cores.apoio, surfaceVariant = cores.cartao,
            surfaceContainerHigh = cores.fundo, surfaceContainerHighest = cores.vazio,
            outline = cores.borda, outlineVariant = cores.linha, error = cores.erro,
        ),
        typography = Typography(
            bodyLarge = Letra.corpo, bodyMedium = Letra.corpo, bodySmall = Letra.apoio,
            labelLarge = Letra.placa.copy(color = Color.Unspecified), headlineSmall = Letra.nome,
        ),
        content = conteudo,
    )
}
