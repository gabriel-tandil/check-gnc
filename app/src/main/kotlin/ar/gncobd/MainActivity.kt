@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ar.gncobd

import android.widget.Toast
import android.Manifest
import android.app.Activity
import android.annotation.SuppressLint
import android.net.Uri
import android.os.PowerManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.launch
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.produceState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.gncobd.core.Dtc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    // El idioma elegido en la app (si no se eligió, el del celular).
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Idioma.envolver(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Monitor.iniciar(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Pantalla()
            }
        }
    }
}

internal fun permisosNecesarios(): Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

internal fun tienePermisos(context: Context) = permisosNecesarios().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

internal val FECHA = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

internal val AMBAR = Color(0xFFF2A900)

internal val ROJO = Color(0xFFD32F2F)

internal val VERDE = Color(0xFF2E7D32)

internal val AMARILLO = Color(0xFFF9A825)

internal val GRIS = Color(0xFF9E9E9E)

@Composable
internal fun Pantalla() {
    val ctx = LocalContext.current
    val estado by Monitor.estado.collectAsStateWithLifecycle()
    val ajustes by Monitor.ajustes.collectAsStateWithLifecycle()
    val historial by Monitor.historial.collectAsStateWithLifecycle()

    var permisosOk by remember { mutableStateOf(tienePermisos(ctx)) }
    val pedirPermisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permisosOk = tienePermisos(ctx)
    }
    LaunchedEffect(Unit) {
        if (!permisosOk) pedirPermisos.launch(permisosNecesarios())
        // Si el monitoreo estaba activo (por ejemplo, el sistema cerró la app) lo retoma.
        else if (ajustes.servicioNecesario) ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_INICIAR)
    }

    var dispositivos by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(permisosOk) {
        if (permisosOk) {
            dispositivos = TransporteBluetooth.emparejados(ctx)
            Monitor.comprobarAuto(ctx, "al abrir la app")
        }
    }

    var confirmarBorrado by remember { mutableStateOf(false) }
    var confirmarVaciar by remember { mutableStateOf(false) }

    // Las tarjetas del adaptador y del auto se abren también desde los recuadros del estado.
    val abiertaAdaptador = rememberSaveable { mutableStateOf(ajustes.direccionAdaptador == null) }
    val abiertaAuto = rememberSaveable { mutableStateOf(ajustes.direccionAuto == null) }
    val lista = rememberLazyListState()
    val alcance = rememberCoroutineScope()
    // Posición en la lista: después del estado y, si falta, de la tarjeta de permisos.
    val posAdaptador = if (permisosOk) 1 else 2
    fun abrir(tarjeta: MutableState<Boolean>, posicion: Int) {
        tarjeta.value = true
        alcance.launch { lista.animateScrollToItem(posicion) }
    }

    var verAyuda by rememberSaveable { mutableStateOf(false) }
    if (verAyuda) {
        PantallaAyuda { verAyuda = false }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.titulo_barra), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    BotonAnotar()
                    TextButton(onClick = { verAyuda = true }) { Text(stringResource(R.string.ayuda)) }
                },
            )
        },
    ) { margen ->
        LazyColumn(
            state = lista,
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = margen.calculateTopPadding() + 8.dp,
                bottom = margen.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Siempre visibles: Estado arriba e Historial abajo; las demás tarjetas se pliegan.
            item {
                TarjetaEstado(
                    estado, ajustes, permisosOk,
                    onBorrarTodo = { confirmarBorrado = true },
                    onAbrirAdaptador = { abrir(abiertaAdaptador, posAdaptador) },
                    onAbrirAuto = { abrir(abiertaAuto, posAdaptador + 1) },
                )
            }

            if (!permisosOk) {
                item {
                    Tarjeta(stringResource(R.string.permisos_titulo)) {
                        Text(stringResource(R.string.permisos_texto))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { pedirPermisos.launch(permisosNecesarios()) }) { Text(stringResource(R.string.permisos_dar)) }
                            OutlinedButton(onClick = {
                                ctx.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.fromParts("package", ctx.packageName, null)),
                                )
                            }) { Text(stringResource(R.string.permisos_ajustes)) }
                        }
                    }
                }
            }

            item { TarjetaAdaptador(ajustes, permisosOk, dispositivos, abiertaAdaptador) { dispositivos = TransporteBluetooth.emparejados(ctx) } }

            item { TarjetaAuto(ajustes, dispositivos, abiertaAuto) }

            item { TarjetaViaje(ajustes) }

            item { TarjetaSegundoPlano(ajustes, permisosOk) }

            item { TarjetaConocidos(ajustes) }

            item { TarjetaConfiguracion(ajustes) }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.historial), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { Compartir.historial(ctx) }) { Text(stringResource(R.string.compartir)) }
                    if (historial.isNotEmpty()) TextButton(onClick = { confirmarVaciar = true }) { Text(stringResource(R.string.vaciar)) }
                }
            }
            if (historial.isEmpty()) {
                item { Text(stringResource(R.string.historial_vacio), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(historial) { FilaEvento(it) }

            item { TarjetaAcerca() }
        }
    }

    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text(stringResource(R.string.borrar_todo_titulo)) },
            text = {
                // Sin fallas desconocidas (solo lectura, con fallas del GNC) el texto no habla de "la desconocida".
                Text(stringResource(if (estado.desconocidas.isNotEmpty()) R.string.borrar_todo_texto else R.string.borrar_todo_texto_gnc))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrado = false
                    ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_BORRAR_TODO)
                }) { Text(stringResource(R.string.borrar_todo_confirmar)) }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text(stringResource(R.string.cancelar)) } },
        )
    }
    if (confirmarVaciar) {
        AlertDialog(
            onDismissRequest = { confirmarVaciar = false },
            title = { Text(stringResource(R.string.vaciar_titulo)) },
            text = { Text(stringResource(R.string.vaciar_texto)) },
            confirmButton = {
                TextButton(onClick = { confirmarVaciar = false; Monitor.vaciarHistorial() }) { Text(stringResource(R.string.vaciar)) }
            },
            dismissButton = { TextButton(onClick = { confirmarVaciar = false }) { Text(stringResource(R.string.cancelar)) } },
        )
    }
}

/** Notas con la hora para el historial: lo que la app no puede saber sola (cambio de combustible, agua agregada). */
@Composable
private fun BotonAnotar() {
    var abierto by rememberSaveable { mutableStateOf(false) }
    var texto by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val tituloNota = stringResource(R.string.evento_nota)
    fun guardar(nota: String) {
        Monitor.anotar(nota)
        abierto = false
        Toast.makeText(context, "$tituloNota: $nota", Toast.LENGTH_SHORT).show()
    }
    TextButton(onClick = { texto = ""; abierto = true }) { Text(stringResource(R.string.anotar)) }
    if (!abierto) return
    AlertDialog(
        onDismissRequest = { abierto = false },
        title = { Text(stringResource(R.string.anotar)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (id in listOf(R.string.nota_nafta, R.string.nota_gas, R.string.nota_fuerza)) {
                        val sugerida = stringResource(id)
                        SuggestionChip(onClick = { guardar(sugerida) }, label = { Text(sugerida) })
                    }
                }
                OutlinedTextField(value = texto, onValueChange = { texto = it }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = texto.isNotBlank(),
                onClick = { guardar(texto.trim()) },
            ) { Text(stringResource(R.string.guardar)) }
        },
        dismissButton = { TextButton(onClick = { abierto = false }) { Text(stringResource(R.string.cancelar)) } },
    )
}
