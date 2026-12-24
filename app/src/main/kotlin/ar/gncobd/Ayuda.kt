package ar.gncobd

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Ayuda dentro de la app, sin internet. Es la misma que está en GitHub (docs/ayuda): las dos
 * salen de las plantillas de i18n/ayuda con i18n/generar_ayuda.py. Se guarda en assets/ayuda
 * como Markdown sencillo (títulos, listas, negrita y enlaces), que se muestra acá.
 */
object Ayuda {
    /** Página de la ayuda en GitHub, para mandarla a alguien que todavía no instaló la app. */
    fun enlace(context: Context): String = "$REPOSITORIO/blob/main/docs/ayuda/${etiqueta(context)}.md"

    fun etiqueta(context: Context): String {
        val idioma = Idioma.locale(context).language
        val hay = try {
            context.assets.list("ayuda")?.toSet().orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
        return if ("$idioma.md" in hay) idioma else "en"
    }

    fun texto(context: Context): String = try {
        context.assets.open("ayuda/${etiqueta(context)}.md").bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        ""
    }

    sealed class Bloque {
        data class Titulo(val nivel: Int, val texto: String) : Bloque()
        data class Item(val marca: String, val texto: String) : Bloque()
        data class Parrafo(val texto: String) : Bloque()
        data object Separador : Bloque()
    }

    private val NUMERADO = Regex("^([0-9\\u06F0-\\u06F9\\u09E6-\\u09EF]+)\\. (.*)")

    /** Divide el Markdown de la ayuda en bloques. Solo entiende lo que usan las plantillas. */
    fun bloques(md: String): List<Bloque> {
        val res = mutableListOf<Bloque>()
        for (crudo in md.lines()) {
            val l = crudo.trim()
            val numerado = NUMERADO.matchEntire(l)
            when {
                l.isEmpty() || l.startsWith("<!--") -> Unit
                l == "---" -> res += Bloque.Separador
                l.startsWith("#") -> {
                    val nivel = l.takeWhile { it == '#' }.length
                    res += Bloque.Titulo(nivel, l.drop(nivel).trim())
                }
                l.startsWith("- ") -> res += Bloque.Item("•", l.drop(2))
                numerado != null -> res += Bloque.Item(numerado.groupValues[1] + ".", numerado.groupValues[2])
                else -> res += Bloque.Parrafo(l)
            }
        }
        return res
    }

    private val EN_LINEA = Regex("\\*\\*(.+?)\\*\\*|\\[(.+?)]\\((.+?)\\)")

    /** **negrita** y [texto](enlace). */
    fun enLinea(texto: String, colorEnlace: Color): AnnotatedString = buildAnnotatedString {
        var i = 0
        for (m in EN_LINEA.findAll(texto)) {
            append(texto.substring(i, m.range.first))
            val negrita = m.groups[1]
            if (negrita != null) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(negrita.value) }
            } else {
                val estilo = TextLinkStyles(SpanStyle(color = colorEnlace, fontWeight = FontWeight.SemiBold))
                withLink(LinkAnnotation.Url(m.groupValues[3], estilo)) { append(m.groupValues[2]) }
            }
            i = m.range.last + 1
        }
        append(texto.substring(i))
    }
}

/** La ayuda a pantalla completa, con un enlace a la misma página en internet para compartirla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PantallaAyuda(alCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val bloques = remember { Ayuda.bloques(Ayuda.texto(ctx)) }
    val enlace = remember { Ayuda.enlace(ctx) }
    val color = MaterialTheme.colorScheme.primary
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.ayuda)) },
                    actions = { TextButton(onClick = alCerrar) { Text(stringResource(R.string.cerrar)) } },
                )
            },
        ) { margen ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = margen.calculateTopPadding() + 8.dp,
                    bottom = margen.calculateBottomPadding() + 24.dp,
                ),
            ) {
                items(bloques) { b ->
                    when (b) {
                        is Ayuda.Bloque.Titulo -> Text(
                            Ayuda.enLinea(b.texto, color),
                            style = when (b.nivel) {
                                1 -> MaterialTheme.typography.headlineSmall
                                2 -> MaterialTheme.typography.titleLarge
                                else -> MaterialTheme.typography.titleMedium
                            },
                            modifier = Modifier.padding(top = if (b.nivel == 1) 0.dp else 16.dp, bottom = 6.dp),
                        )
                        is Ayuda.Bloque.Item -> Row(Modifier.padding(start = 4.dp, bottom = 6.dp)) {
                            Text(b.marca, modifier = Modifier.padding(end = 8.dp))
                            Text(Ayuda.enLinea(b.texto, color))
                        }
                        is Ayuda.Bloque.Parrafo -> Text(Ayuda.enLinea(b.texto, color), modifier = Modifier.padding(bottom = 8.dp))
                        Ayuda.Bloque.Separador -> HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    }
                }
                item {
                    HorizontalDivider(Modifier.padding(vertical = 16.dp))
                    Text(stringResource(R.string.ayuda_web), style = MaterialTheme.typography.bodySmall)
                    Text(Ayuda.enLinea("[$enlace]($enlace)", color), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
