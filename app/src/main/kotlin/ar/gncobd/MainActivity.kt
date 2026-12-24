@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ar.gncobd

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

private fun permisosNecesarios(): Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun tienePermisos(context: Context) = permisosNecesarios().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

private val FECHA = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
private val AMBAR = Color(0xFFF2A900)
private val ROJO = Color(0xFFD32F2F)
private val VERDE = Color(0xFF2E7D32)
private val AMARILLO = Color(0xFFF9A825)
private val GRIS = Color(0xFF9E9E9E)

@Composable
private fun Pantalla() {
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

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.titulo_barra)) })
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
                Text(stringResource(R.string.borrar_todo_texto))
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

@Composable
private fun Tarjeta(titulo: String, contenido: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            contenido()
        }
    }
}

@Composable
private fun TarjetaEstado(
    estado: Estado,
    ajustes: Ajustes,
    permisosOk: Boolean,
    onBorrarTodo: () -> Unit,
    onAbrirAdaptador: () -> Unit,
    onAbrirAuto: () -> Unit,
) {
    val ctx = LocalContext.current
    val hayDesconocidas = estado.desconocidas.isNotEmpty()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (hayDesconocidas) {
            CardDefaults.cardColors(containerColor = ROJO.copy(alpha = 0.15f))
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.estado), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (estado.revisando) CircularProgressIndicator(Modifier.padding(4.dp))
            }
            val adaptador by Monitor.adaptador.collectAsStateWithLifecycle()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val (colorAuto, textoAuto) = when {
                    ajustes.direccionAuto == null -> GRIS to R.string.con_sin_elegir
                    ajustes.autoConectado -> VERDE to R.string.con_conectado
                    else -> GRIS to R.string.con_no_conectado
                }
                RecuadroConexion(stringResource(R.string.con_auto), stringResource(textoAuto), colorAuto, onAbrirAuto)
                val (colorObd, textoObd) = when {
                    ajustes.direccionAdaptador == null -> GRIS to R.string.con_sin_elegir
                    else -> when (adaptador) {
                        EstadoAdaptador.CONECTADO -> VERDE to R.string.con_conectado
                        EstadoAdaptador.CONECTANDO -> AMARILLO to R.string.con_conectando
                        EstadoAdaptador.NO_RESPONDE -> ROJO to R.string.con_no_responde
                        EstadoAdaptador.SIN_CONEXION -> GRIS to R.string.con_no_conectado
                    }
                }
                RecuadroConexion(stringResource(R.string.con_adaptador), stringResource(textoObd), colorObd, onAbrirAdaptador)
            }
            Text(estado.mensaje, fontWeight = FontWeight.SemiBold)
            estado.ultimaRevision?.let {
                Text(stringResource(R.string.ultima_revision, FECHA.format(Date(it))), style = MaterialTheme.typography.bodySmall)
            }
            val vivo by Monitor.vivo.collectAsStateWithLifecycle()
            // Para apagar los valores cuando dejan de llegar lecturas nuevas.
            val ahora by produceState(System.currentTimeMillis()) {
                while (true) {
                    delay(5_000)
                    value = System.currentTimeMillis()
                }
            }
            vivo?.let { v ->
                val caliente = (v.temperatura ?: 0) >= ajustes.temperaturaMaxima
                val viejo = ahora - v.momento > 15_000
                // Una fila de tres recuadros iguales, para que los valores no se corran al cambiar.
                Row(
                    Modifier.fillMaxWidth().alpha(if (viejo) 0.4f else 1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DatoVivo(
                        "🚗",
                        v.velocidad?.let { Unidades.textoVelocidad(ctx, it, ajustes) },
                        v.velocidad?.let { stringResource(R.string.vivo_velocidad, Unidades.textoVelocidad(ctx, it, ajustes)) }
                            ?: stringResource(R.string.vivo_sin_velocidad),
                    )
                    DatoVivo(
                        "⚙️",
                        v.rpm?.let { stringResource(R.string.vivo_rpm, it) },
                        v.rpm?.let { stringResource(R.string.vivo_rpm, it) } ?: stringResource(R.string.vivo_sin_rpm),
                    )
                    DatoVivo(
                        "🌡️",
                        v.temperatura?.let { Unidades.textoTemperatura(ctx, it, ajustes) },
                        v.temperatura?.let { stringResource(R.string.vivo_motor, Unidades.textoTemperatura(ctx, it, ajustes)) } ?: "",
                        alerta = caliente,
                    )
                }
            }

            if (estado.confirmados.isNotEmpty()) {
                Text(stringResource(R.string.codigos_activos), style = MaterialTheme.typography.labelLarge)
                for (c in estado.confirmados) {
                    FilaCodigo(c, conocido = c in ajustes.conocidos)
                }
            }
            val soloPendientes = estado.pendientes.filter { it !in estado.confirmados }
            if (soloPendientes.isNotEmpty()) {
                Text(stringResource(R.string.codigos_pendientes), style = MaterialTheme.typography.labelLarge)
                for (c in soloPendientes) {
                    FilaCodigo(c, conocido = c in ajustes.conocidos)
                }
            }
            if (hayDesconocidas) {
                Text(
                    stringResource(R.string.ayuda_es_del_gnc),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = onBorrarTodo, enabled = permisosOk && !estado.revisando) {
                    Text(stringResource(R.string.borrar_todo_igual))
                }
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.monitoreo_siempre))
                    Text(
                        if (ajustes.direccionAuto != null) {
                            stringResource(R.string.monitoreo_con_auto, ajustes.intervaloMin)
                        } else {
                            stringResource(R.string.monitoreo_sin_auto, ajustes.intervaloMin)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = ajustes.monitoreoActivo && ajustes.direccionAuto == null,
                    enabled = permisosOk && ajustes.direccionAdaptador != null && ajustes.direccionAuto == null,
                    onCheckedChange = { activo ->
                        if (activo) {
                            Monitor.cambiarAjustes { it.copy(monitoreoActivo = true) }
                            ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_INICIAR)
                        } else {
                            Monitor.cambiarAjustes { it.copy(monitoreoActivo = false) }
                            // Si el auto está conectado, sigue revisando por la conexión con el equipo de audio del auto.
                            ServicioMonitor.ajustesCambiados(ctx)
                        }
                    },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in listOf(2, 5, 10, 15)) {
                    FilterChip(
                        selected = ajustes.intervaloMin == m,
                        onClick = { Monitor.cambiarAjustes { it.copy(intervaloMin = m) } },
                        label = { Text(stringResource(R.string.minutos_chip, m)) },
                    )
                }
            }
            Button(
                onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_REVISAR_AHORA) },
                enabled = permisosOk && ajustes.direccionAdaptador != null && !estado.revisando,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.revisar_ahora)) }
        }
    }
}

/** Agrega el código a los del GNC y revisa enseguida, para borrarlo sin esperar al próximo ciclo. */
private fun marcarDelGnc(context: Context, codigo: String) {
    Monitor.agregarConocido(codigo)
    if (Monitor.ajustes.value.direccionAdaptador != null && tienePermisos(context)) {
        ServicioMonitor.enviar(context, ServicioMonitor.ACCION_REVISAR_AHORA, "código $codigo marcado como del GNC")
    }
}

@Composable
private fun FilaCodigo(codigo: String, conocido: Boolean) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                codigo + if (conocido) "  · " + stringResource(R.string.gnc) else "",
                fontWeight = FontWeight.Bold,
                color = if (conocido) AMBAR else ROJO,
            )
            Descripciones.de(ctx, codigo)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (!conocido) TextButton(onClick = { marcarDelGnc(ctx, codigo) }) { Text(stringResource(R.string.es_del_gnc)) }
    }
}

/**
 * Tarjeta que se abre y se cierra tocando el encabezado. Cerrada muestra solo el título y
 * [resumen] (por ejemplo, el dispositivo elegido).
 */
@Composable
private fun TarjetaPlegable(
    titulo: String,
    resumen: String,
    abierta: Boolean,
    onAlternar: () -> Unit,
    contenido: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onAlternar),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(titulo, style = MaterialTheme.typography.titleMedium)
                    if (!abierta) Text(resumen, style = MaterialTheme.typography.bodyMedium)
                }
                Text(if (abierta) "▲" else "▼", style = MaterialTheme.typography.titleMedium)
            }
            if (abierta) contenido()
        }
    }
}

@Composable
private fun TarjetaAdaptador(
    ajustes: Ajustes,
    permisosOk: Boolean,
    dispositivos: List<Pair<String, String>>,
    abiertaEstado: MutableState<Boolean>,
    onActualizar: () -> Unit,
) {
    // Cerrada si ya hay un adaptador elegido; se puede abrir para cambiarlo.
    var abierta by abiertaEstado
    TarjetaPlegable(
        titulo = stringResource(R.string.adaptador_titulo),
        resumen = ajustes.nombreAdaptador ?: ajustes.direccionAdaptador ?: stringResource(R.string.sin_elegir),
        abierta = abierta,
        onAlternar = { abierta = !abierta },
    ) {
        Text(
            stringResource(R.string.adaptador_ayuda),
            style = MaterialTheme.typography.bodySmall,
        )
        if (dispositivos.isEmpty()) {
            Text(stringResource(R.string.sin_emparejados), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for ((nombre, direccion) in dispositivos) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                RadioButton(
                    selected = ajustes.direccionAdaptador == direccion,
                    onClick = {
                        Monitor.cambiarAjustes { it.copy(direccionAdaptador = direccion, nombreAdaptador = nombre) }
                        abierta = false
                    },
                )
                Column {
                    Text(nombre)
                    Text(direccion, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        TextButton(onClick = onActualizar, enabled = permisosOk) {
            Text(stringResource(R.string.actualizar_lista))
        }
    }
}

@Composable
private fun TarjetaAuto(ajustes: Ajustes, dispositivos: List<Pair<String, String>>, abiertaEstado: MutableState<Boolean>) {
    val ctx = LocalContext.current
    var abierta by abiertaEstado
    val estadoAuto = when {
        ajustes.direccionAuto == null -> null
        ajustes.autoConectado -> stringResource(R.string.auto_revisando)
        else -> stringResource(R.string.auto_esperando)
    }
    TarjetaPlegable(
        titulo = stringResource(R.string.auto_titulo),
        resumen = if (ajustes.direccionAuto == null) {
            stringResource(R.string.auto_ninguno)
        } else {
            (ajustes.nombreAuto ?: ajustes.direccionAuto) + " · " + estadoAuto
        },
        abierta = abierta,
        onAlternar = { abierta = !abierta },
    ) {
        Text(
            stringResource(R.string.auto_ayuda, ajustes.intervaloMin),
            style = MaterialTheme.typography.bodySmall,
        )
        if (estadoAuto != null) Text(estadoAuto, fontWeight = FontWeight.SemiBold)
        val opciones = listOf<Pair<String, String>?>(null) +
            dispositivos.filter { it.second != ajustes.direccionAdaptador }
        for (op in opciones) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                RadioButton(
                    selected = ajustes.direccionAuto == op?.second,
                    onClick = {
                        val yaConectado = op != null && TransporteBluetooth.estaConectado(ctx, op.second)
                        Monitor.cambiarAjustes {
                            it.copy(direccionAuto = op?.second, nombreAuto = op?.first, autoConectado = yaConectado)
                        }
                        if (yaConectado) {
                            ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_AUTO_CONECTADO)
                        } else {
                            ServicioMonitor.ajustesCambiados(ctx)
                        }
                        if (op != null) abierta = false
                    },
                )
                if (op == null) {
                    Text(stringResource(R.string.ninguno))
                } else {
                    Column {
                        Text(op.first)
                        Text(op.second, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (ajustes.direccionAuto != null && !ajustes.autoConectado) {
            Text(
                stringResource(R.string.auto_no_detectado),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Avisos durante el viaje: recordatorio de luces y temperatura del motor. */
@Composable
private fun TarjetaViaje(ajustes: Ajustes) {
    val ctx = LocalContext.current
    var abierta by rememberSaveable { mutableStateOf(false) }
    val resumen = listOf(
        if (ajustes.avisoLuces) stringResource(R.string.viaje_luces_si, Unidades.textoVelocidad(ctx, ajustes.velocidadAviso, ajustes)) else stringResource(R.string.viaje_luces_no),
        if (ajustes.avisoTemperatura) stringResource(R.string.viaje_motor_si, Unidades.textoTemperatura(ctx, ajustes.temperaturaMaxima, ajustes)) else stringResource(R.string.viaje_motor_no),
    ).joinToString(" · ")
    TarjetaPlegable(stringResource(R.string.viaje_titulo), resumen, abierta, { abierta = !abierta }) {
        Text(
            stringResource(R.string.viaje_ayuda),
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.luces_titulo))
                Text(
                    stringResource(R.string.luces_ayuda, stringResource(R.string.voz_luces)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = ajustes.avisoLuces,
                onCheckedChange = { v ->
                    Monitor.cambiarAjustes { it.copy(avisoLuces = v) }
                    ServicioMonitor.ajustesCambiados(ctx)
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampoNumero(
                stringResource(R.string.campo_desde_kmh, Unidades.nombreVelocidad(ctx, ajustes)),
                Unidades.velocidad(ajustes.velocidadAviso, ajustes),
                Unidades.rangoVelocidad(10..250, ajustes),
                Modifier.weight(1f),
            ) { v ->
                Monitor.cambiarAjustes { it.copy(velocidadAviso = Unidades.aKmh(v, it)) }
            }
            CampoNumero(stringResource(R.string.campo_durante_min), ajustes.minutosAviso, 0..60, Modifier.weight(1f)) { v ->
                Monitor.cambiarAjustes { it.copy(minutosAviso = v) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Voz.decir(ctx, Frases.luces(ctx)) }) { Text(stringResource(R.string.probar_voz)) }
            EditarVoz(ajustes.vozLuces, Frases.lucesOriginal(ctx), null) { v -> Monitor.cambiarAjustes { it.copy(vozLuces = v) } }
        }

        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.motor_titulo))
                Text(
                    stringResource(R.string.motor_ayuda),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = ajustes.avisoTemperatura,
                onCheckedChange = { v ->
                    Monitor.cambiarAjustes { it.copy(avisoTemperatura = v) }
                    ServicioMonitor.ajustesCambiados(ctx)
                },
            )
        }
        CampoNumero(
            stringResource(R.string.campo_desde_c, Unidades.nombreTemperatura(ctx, ajustes)),
            Unidades.temperatura(ajustes.temperaturaMaxima, ajustes),
            Unidades.rangoTemperatura(80..130, ajustes),
            Modifier.fillMaxWidth(),
        ) { v ->
            Monitor.cambiarAjustes { it.copy(temperaturaMaxima = Unidades.aCelsius(v, it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Voz.decir(ctx, Frases.motor(ctx, ajustes.temperaturaMaxima)) }) {
                Text(stringResource(R.string.probar_voz))
            }
            EditarVoz(ajustes.vozMotor, Frases.motorOriginal(ctx), stringResource(R.string.voz_ayuda_motor)) { v ->
                Monitor.cambiarAjustes { it.copy(vozMotor = v) }
            }
        }
    }
}

/**
 * Botón para cambiar el texto de un aviso hablado. Guarda null si queda vacío, igual al
 * original o si se vuelve al original.
 */
@Composable
private fun EditarVoz(actual: String?, original: String, ayuda: String?, guardar: (String?) -> Unit) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { abierto = true }) { Text(stringResource(R.string.editar_texto)) }
    if (!abierto) return
    var texto by rememberSaveable { mutableStateOf(actual ?: original) }
    AlertDialog(
        onDismissRequest = { abierto = false },
        title = { Text(stringResource(R.string.voz_editar_titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ayuda != null) Text(ayuda, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = texto, onValueChange = { texto = it }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { texto = original }) { Text(stringResource(R.string.restablecer)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                guardar(texto.trim().takeIf { it.isNotEmpty() && it != original })
                abierto = false
            }) { Text(stringResource(R.string.guardar)) }
        },
        dismissButton = {
            TextButton(onClick = { abierto = false }) { Text(stringResource(R.string.cancelar)) }
        },
    )
}

/** Un recuadro de conexión (auto o adaptador): punto de color, nombre y estado. Al tocarlo abre su tarjeta. */
@Composable
private fun RowScope.RecuadroConexion(nombre: String, estado: String, color: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(nombre, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(estado, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Un recuadro de los datos en vivo: el emoji, el número en negrita y la unidad más chica
 * ("—" sin dato). [texto] es el valor con su unidad ("2100 rpm"): se separa en el primer
 * espacio. Para los lectores de pantalla se lee [descripcion] ("motor 89 °C").
 */
@Composable
private fun RowScope.DatoVivo(emoji: String, texto: String?, descripcion: String, alerta: Boolean = false) {
    val numero = texto?.substringBefore(' ') ?: "—"
    val unidad = texto?.substringAfter(' ', "").orEmpty()
    val fondo = if (alerta) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val color = if (alerta) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = descripcion },
        shape = RoundedCornerShape(8.dp),
        color = fondo,
        contentColor = color,
    ) {
        // El número alineado a la derecha, con cifras de ancho fijo: al sumar una cifra crece
        // hacia la izquierda. La unidad va debajo, chica, para que entre en todos los idiomas.
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    numero,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                )
                Text(unidad.ifEmpty { " " }, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** Campo para un número entero; guarda solo los valores dentro de [rango]. */
@Composable
private fun CampoNumero(etiqueta: String, valor: Int, rango: IntRange, modifier: Modifier, guardar: (Int) -> Unit) {
    var texto by rememberSaveable(etiqueta) { mutableStateOf(valor.toString()) }
    OutlinedTextField(
        value = texto,
        onValueChange = { t ->
            texto = t.filter(Char::isDigit).take(3)
            texto.toIntOrNull()?.takeIf { it in rango }?.let(guardar)
        },
        label = { Text(etiqueta) },
        singleLine = true,
        isError = texto.toIntOrNull()?.let { it !in rango } ?: true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun TarjetaSegundoPlano(ajustes: Ajustes, permisosOk: Boolean) {
    val ctx = LocalContext.current
    val energia = remember { ctx.getSystemService(PowerManager::class.java) }
    var sinOptimizar by remember { mutableStateOf(energia.isIgnoringBatteryOptimizations(ctx.packageName)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        sinOptimizar = energia.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    var abierta by rememberSaveable { mutableStateOf(false) }
    val resumen = listOfNotNull(
        if (ajustes.mantenerActiva) stringResource(R.string.activa_siempre) else stringResource(R.string.no_queda_activa),
        if (!sinOptimizar) stringResource(R.string.android_puede_cerrarla) else null,
        if (ajustes.alarmaDesconocidas) stringResource(R.string.aviso_hablado_si) else stringResource(R.string.aviso_hablado_no),
    ).joinToString(" · ")
    TarjetaPlegable(stringResource(R.string.segundo_titulo), resumen, abierta, { abierta = !abierta }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mantener_activa))
                Text(
                    stringResource(R.string.mantener_ayuda),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = ajustes.mantenerActiva,
                enabled = permisosOk,
                onCheckedChange = { activa ->
                    Monitor.cambiarAjustes { it.copy(mantenerActiva = activa) }
                    ServicioMonitor.ajustesCambiados(ctx)
                },
            )
        }

        if (sinOptimizar) {
            Text(stringResource(R.string.sin_optimizar_ok), style = MaterialTheme.typography.bodySmall)
        } else {
            Text(
                stringResource(R.string.optimizar_aviso),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { pedirSinOptimizacion(ctx) }) { Text(stringResource(R.string.quitar_ahorro)) }
        }
        Text(
            stringResource(R.string.fabricantes_ayuda),
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.aviso_fallas_titulo))
                Text(
                    stringResource(R.string.aviso_fallas_ayuda),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = ajustes.alarmaDesconocidas,
                onCheckedChange = { activa -> Monitor.cambiarAjustes { it.copy(alarmaDesconocidas = activa) } },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Voz.decir(ctx, Frases.fallas(ctx, listOf("P0300"))) }) {
                Text(stringResource(R.string.probar_voz))
            }
            EditarVoz(ajustes.vozFallas, Frases.fallasOriginal(ctx), stringResource(R.string.voz_ayuda_fallas)) { v ->
                Monitor.cambiarAjustes { it.copy(vozFallas = v) }
            }
        }
    }
}

@SuppressLint("BatteryLife") // App de uso personal: el servicio tiene que seguir vivo para detectar el auto.
private fun pedirSinOptimizacion(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName)),
        )
    } catch (_: Exception) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

@Composable
private fun TarjetaConocidos(ajustes: Ajustes) {
    val ctx = LocalContext.current
    var nuevo by remember { mutableStateOf("") }
    val valido = Dtc.normalizar(nuevo)
    var abierta by rememberSaveable { mutableStateOf(false) }
    val ninguno = stringResource(R.string.ninguno_todavia)
    val resumen = ajustes.conocidos.sorted().joinToString().ifEmpty { ninguno }
    TarjetaPlegable(stringResource(R.string.conocidos_titulo), resumen, abierta, { abierta = !abierta }) {
        if (ajustes.conocidos.isEmpty()) {
            Text(
                stringResource(R.string.conocidos_vacio),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        for (c in ajustes.conocidos.sorted()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c, fontWeight = FontWeight.Bold)
                    Descripciones.de(ctx, c)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                TextButton(onClick = { Monitor.quitarConocido(c) }) { Text(stringResource(R.string.quitar)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = nuevo,
                onValueChange = { nuevo = it.uppercase().take(5) },
                label = { Text(stringResource(R.string.codigo_ejemplo)) },
                singleLine = true,
                isError = nuevo.isNotEmpty() && valido == null && nuevo.length == 5,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                valido?.let { marcarDelGnc(ctx, it) }
                nuevo = ""
            }, enabled = valido != null) { Text(stringResource(R.string.agregar)) }
        }
    }
}

/** Acerca de: versión, repositorio y licencia. */
@Composable
private fun TarjetaAcerca() {
    val ctx = LocalContext.current
    var abierta by rememberSaveable { mutableStateOf(false) }
    val version = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }
    }
    TarjetaPlegable(stringResource(R.string.acerca_titulo), stringResource(R.string.acerca_version, version), abierta, { abierta = !abierta }) {
        Text("${stringResource(R.string.app_name)} · ${stringResource(R.string.acerca_version, version)}", fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.acerca_codigo), style = MaterialTheme.typography.bodySmall)
        Text(
            REPOSITORIO,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORIO)))
                } catch (_: Exception) {
                    // Sin navegador instalado: no hay nada que hacer.
                }
            },
        )
        Text(stringResource(R.string.acerca_licencia), style = MaterialTheme.typography.bodySmall)
    }
}

private const val REPOSITORIO = "https://github.com/gabriel-tandil/check-gnc"

/** Idioma y unidades, juntos en una tarjeta. */
@Composable
private fun TarjetaConfiguracion(ajustes: Ajustes) {
    val ctx = LocalContext.current
    val elegido = remember { Idioma.elegido(ctx) }
    var abierta by rememberSaveable { mutableStateOf(false) }
    val automatico = stringResource(R.string.idioma_auto)
    val idioma = elegido?.let { Idioma.DISPONIBLES[it] } ?: automatico
    val resumen = listOf(idioma, Unidades.nombreVelocidad(ctx, ajustes), Unidades.nombreTemperatura(ctx, ajustes)).joinToString(" · ")
    TarjetaPlegable(stringResource(R.string.config_titulo), resumen, abierta, { abierta = !abierta }) {
        Text(stringResource(R.string.idioma_titulo), style = MaterialTheme.typography.titleSmall)
        val opciones = listOf<Pair<String?, String>>(null to automatico) + Idioma.DISPONIBLES.toList()
        for ((etiqueta, nombre) in opciones) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { cambiarIdioma(ctx, etiqueta) },
            ) {
                RadioButton(selected = elegido == etiqueta, onClick = { cambiarIdioma(ctx, etiqueta) })
                Text(nombre)
            }
        }
        HorizontalDivider()
        Text(stringResource(R.string.unidad_velocidad), style = MaterialTheme.typography.titleSmall)
        OpcionesUnidad(
            ajustes.unidadVelocidad,
            listOf(Unidades.KMH to stringResource(R.string.u_kmh), Unidades.MPH to stringResource(R.string.u_mph)),
        ) { u -> Monitor.cambiarAjustes { it.copy(unidadVelocidad = u) } }
        Text(stringResource(R.string.unidad_temperatura), style = MaterialTheme.typography.titleSmall)
        OpcionesUnidad(
            ajustes.unidadTemperatura,
            listOf(Unidades.C to stringResource(R.string.u_c), Unidades.F to stringResource(R.string.u_f)),
        ) { u -> Monitor.cambiarAjustes { it.copy(unidadTemperatura = u) } }
    }
}

@Composable
private fun OpcionesUnidad(elegida: String?, opciones: List<Pair<String, String>>, elegir: (String?) -> Unit) {
    val todas = listOf<Pair<String?, String>>(null to stringResource(R.string.unidad_auto)) + opciones
    for ((u, nombre) in todas) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { elegir(u) },
        ) {
            RadioButton(selected = elegida == u, onClick = { elegir(u) })
            Text(nombre)
        }
    }
}

private fun cambiarIdioma(context: Context, etiqueta: String?) {
    if (Idioma.elegido(context) == etiqueta) return
    Idioma.elegir(context, etiqueta)
    Monitor.tecnico("Idioma: ${etiqueta ?: "el del celular"}")
    Notificaciones.crearCanales(context)
    Voz.cerrar(context) // Se vuelve a preparar con el idioma nuevo.
    Monitor.idiomaCambiado()
    (context as? Activity)?.recreate()
}

@Composable
private fun FilaEvento(e: Evento) {
    val color = when (e.tipo) {
        TipoEvento.FALLA_NUEVA, TipoEvento.ERROR, TipoEvento.TEMPERATURA -> ROJO
        TipoEvento.LUCES -> AMBAR
        TipoEvento.BORRADO, TipoEvento.BORRADO_MANUAL -> AMBAR
        TipoEvento.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(Modifier.fillMaxWidth()) {
        Row {
            Text(stringResource(e.tipo.titulo), color = color, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(FECHA.format(Date(e.momento)), style = MaterialTheme.typography.bodySmall)
        }
        if (e.codigos.isNotEmpty()) Text(e.codigos.joinToString(), fontWeight = FontWeight.Bold)
        Text(e.texto, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}
