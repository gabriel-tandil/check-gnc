@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ar.gncobd

import android.Manifest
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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.gncobd.core.Candidato
import ar.gncobd.core.Dtc
import ar.gncobd.core.ClaveDiag
import ar.gncobd.core.ModulosFord
import ar.gncobd.core.ReglaLuces
import ar.gncobd.core.TextoVoz
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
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
    LaunchedEffect(permisosOk) { if (permisosOk) dispositivos = TransporteBluetooth.emparejados(ctx) }

    var confirmarBorrado by remember { mutableStateOf(false) }
    var confirmarVaciar by remember { mutableStateOf(false) }

    var verExploracion by rememberSaveable { mutableStateOf(false) }
    if (verExploracion) {
        PantallaExploracion(estado, ajustes, permisosOk) { verExploracion = false }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Check Engine GNC") },
                actions = { TextButton(onClick = { verExploracion = true }) { Text("Luces") } },
            )
        },
    ) { margen ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = margen.calculateTopPadding() + 8.dp,
                bottom = margen.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Siempre visibles: Estado arriba e Historial abajo; las demás tarjetas se pliegan.
            item { TarjetaEstado(estado, ajustes, permisosOk, onBorrarTodo = { confirmarBorrado = true }) }

            if (!permisosOk) {
                item {
                    Tarjeta("Faltan permisos") {
                        Text("La app necesita permiso de Bluetooth (\"dispositivos cercanos\") para hablar con el adaptador, y de notificaciones para avisarte.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { pedirPermisos.launch(permisosNecesarios()) }) { Text("Dar permisos") }
                            OutlinedButton(onClick = {
                                ctx.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.fromParts("package", ctx.packageName, null)),
                                )
                            }) { Text("Ajustes") }
                        }
                    }
                }
            }

            item { TarjetaAdaptador(ajustes, permisosOk, dispositivos) { dispositivos = TransporteBluetooth.emparejados(ctx) } }

            item { TarjetaAuto(ajustes, dispositivos) }

            item { TarjetaSegundoPlano(ajustes, permisosOk) }

            item { TarjetaConocidos(ajustes) }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Historial", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { Compartir.historial(ctx) }) { Text("Compartir") }
                    if (historial.isNotEmpty()) TextButton(onClick = { confirmarVaciar = true }) { Text("Vaciar") }
                }
            }
            if (historial.isEmpty()) {
                item { Text("Sin eventos todavía.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(historial) { FilaEvento(it) }
        }
    }

    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text("¿Borrar todos los códigos?") },
            text = {
                Text("Se borran todos juntos, incluida la falla desconocida, y se apaga el Check Engine. Si la falla es real, va a volver a aparecer. Hacelo solo si ya sabés qué es.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrado = false
                    ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_BORRAR_TODO)
                }) { Text("Borrar todo") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text("Cancelar") } },
        )
    }
    if (confirmarVaciar) {
        AlertDialog(
            onDismissRequest = { confirmarVaciar = false },
            title = { Text("¿Vaciar el historial?") },
            text = { Text("También se borra el registro técnico. Si querés guardarlo, compartilo antes.") },
            confirmButton = {
                TextButton(onClick = { confirmarVaciar = false; Monitor.vaciarHistorial() }) { Text("Vaciar") }
            },
            dismissButton = { TextButton(onClick = { confirmarVaciar = false }) { Text("Cancelar") } },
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
private fun TarjetaEstado(estado: Estado, ajustes: Ajustes, permisosOk: Boolean, onBorrarTodo: () -> Unit) {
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
                Text("Estado", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (estado.revisando) CircularProgressIndicator(Modifier.padding(4.dp))
            }
            Text(estado.mensaje, fontWeight = FontWeight.SemiBold)
            estado.ultimaRevision?.let {
                Text("Última revisión: ${FECHA.format(Date(it))}", style = MaterialTheme.typography.bodySmall)
            }
            val vivo by Monitor.vivo.collectAsStateWithLifecycle()
            vivo?.let { v ->
                Text(
                    "En vivo: ${v.velocidad?.let { "$it km/h" } ?: "velocidad sin dato"} · luces ${Monitor.textoLuces(v.lucesPrendidas)}",
                    fontWeight = FontWeight.SemiBold,
                    color = if (v.lucesPrendidas == false && (v.velocidad ?: 0) >= ajustes.velocidadAviso) ROJO else Color.Unspecified,
                )
            }

            if (estado.confirmados.isNotEmpty()) {
                Text("Códigos activos (prenden el Check Engine):", style = MaterialTheme.typography.labelLarge)
                for (c in estado.confirmados) {
                    FilaCodigo(c, conocido = c in ajustes.conocidos)
                }
            }
            val soloPendientes = estado.pendientes.filter { it !in estado.confirmados }
            if (soloPendientes.isNotEmpty()) {
                Text("Pendientes (detectados, todavía no prenden la luz):", style = MaterialTheme.typography.labelLarge)
                for (c in soloPendientes) {
                    FilaCodigo(c, conocido = c in ajustes.conocidos)
                }
            }
            if (hayDesconocidas) {
                Text(
                    "Si un código es el que genera el GNC, tocá \"Es del GNC\" y a partir de ahí se va a borrar solo.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = onBorrarTodo, enabled = permisosOk && !estado.revisando) {
                    Text("Borrar todo igual…")
                }
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Monitoreo siempre activo")
                    Text(
                        if (ajustes.direccionAuto != null) {
                            "Con el Bluetooth del auto elegido, revisa cada ${ajustes.intervaloMin} min solo mientras " +
                                "el celular está conectado al auto. Para usar esto, sacá el Bluetooth del auto."
                        } else {
                            "Revisa cada ${ajustes.intervaloMin} min en segundo plano, aunque no estés en el auto"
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
                            // Si el auto está conectado, sigue revisando por la conexión con el SYNC.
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
                        label = { Text("$m min") },
                    )
                }
            }
            Button(
                onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_REVISAR_AHORA) },
                enabled = permisosOk && ajustes.direccionAdaptador != null && !estado.revisando,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Revisar ahora") }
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
                codigo + if (conocido) "  · GNC" else "",
                fontWeight = FontWeight.Bold,
                color = if (conocido) AMBAR else ROJO,
            )
            Dtc.descripcion(codigo)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (!conocido) TextButton(onClick = { marcarDelGnc(ctx, codigo) }) { Text("Es del GNC") }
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
    onActualizar: () -> Unit,
) {
    // Cerrada si ya hay un adaptador elegido; se puede abrir para cambiarlo.
    var abierta by rememberSaveable { mutableStateOf(ajustes.direccionAdaptador == null) }
    TarjetaPlegable(
        titulo = "Adaptador OBD",
        resumen = ajustes.nombreAdaptador ?: ajustes.direccionAdaptador ?: "Sin elegir",
        abierta = abierta,
        onAlternar = { abierta = !abierta },
    ) {
        Text(
            "Emparejalo primero desde los ajustes de Bluetooth del celular (PIN habitual: 1234 o 0000). Suele llamarse OBDII, OBD2 o V-LINK.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (dispositivos.isEmpty()) {
            Text("No hay dispositivos emparejados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for ((nombre, direccion) in dispositivos) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                RadioButton(
                    selected = ajustes.direccionAdaptador == direccion,
                    onClick = {
                        Monitor.cambiarAjustes { it.copy(direccionAdaptador = direccion, nombreAdaptador = nombre, diagSinFiltro = false) }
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
            Text("Actualizar lista")
        }
    }
}

@Composable
private fun TarjetaAuto(ajustes: Ajustes, dispositivos: List<Pair<String, String>>) {
    val ctx = LocalContext.current
    var abierta by rememberSaveable { mutableStateOf(ajustes.direccionAuto == null) }
    val estadoAuto = when {
        ajustes.direccionAuto == null -> null
        ajustes.autoConectado -> "Conectado al auto: revisando"
        else -> "Esperando que el celular se conecte al auto"
    }
    TarjetaPlegable(
        titulo = "Arrancar con el auto (SYNC)",
        resumen = if (ajustes.direccionAuto == null) {
            "Ninguno: no arranca sola al subir al auto"
        } else {
            (ajustes.nombreAuto ?: ajustes.direccionAuto) + " · " + estadoAuto
        },
        abierta = abierta,
        onAlternar = { abierta = !abierta },
    ) {
        Text(
            "Elegí el Bluetooth del auto. Cuando el celular se conecte, empieza a revisar cada ${ajustes.intervaloMin} min, y al desconectarse se detiene.",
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
                    Text("Ninguno")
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
                "Si el celular ya estaba conectado y no lo detectó, empieza la próxima vez que se conecte.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Pantalla para buscar en la red del auto el dato de las luces bajas. */
@Composable
private fun PantallaExploracion(estado: Estado, ajustes: Ajustes, permisosOk: Boolean, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val ex by Monitor.exploracion.collectAsStateWithLifecycle()
    var confirmarBorrar by remember { mutableStateOf(false) }
    val puedeGrabar = permisosOk && ajustes.direccionAdaptador != null && !estado.revisando

    // Pantalla común (no una ventana superpuesta), así respeta las barras del sistema.
    BackHandler(onBack = onCerrar)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Luces") },
                navigationIcon = { TextButton(onClick = onCerrar) { Text("← Volver") } },
            )
        },
    ) { margen ->
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = margen.calculateTopPadding() + 8.dp,
                    bottom = margen.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Sirve para encontrar en la red del auto el mensaje que dice si las luces están prendidas, " +
                            "y con eso avisarte con la voz si vas rápido con las luces apagadas.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                item { SeccionAvisoLuces(ajustes) }
                item { HorizontalDivider() }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Grabar en cada revisión")
                            Text(
                                "Guarda lo que circula por la red junto con la velocidad. Suma unos 30 segundos a cada revisión.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = ajustes.exploracionActiva,
                            onCheckedChange = { v -> Monitor.cambiarAjustes { it.copy(exploracionActiva = v) } },
                        )
                    }
                }
                item { HorizontalDivider() }
                item { SeccionModulos(estado, ajustes, puedeGrabar) }
                item { HorizontalDivider() }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Grabación guiada", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Con el contacto puesto y el auto detenido (puede estar en marcha), grabá cada caso al menos dos veces, " +
                                "alternando (apagadas, prendidas, apagadas, prendidas):\n" +
                                "• Perilla en apagado y perilla en luces bajas.\n" +
                                "• Perilla en automático con las luces prendidas y con las luces apagadas. De día, para que se prendan, " +
                                "tapá el sensor de luz (arriba del tablero, junto al parabrisas) y esperá a que se prendan antes de grabar.\n" +
                                "Cada grabación tarda unos 30 a 40 segundos (más si hay datos de módulos para leer): " +
                                "no cambies las luces mientras graba.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            "Grabaciones: perilla apagado ${ex.apagadas} · perilla bajas ${ex.bajas} · " +
                                "automático apagadas ${ex.autoApagadas} · automático prendidas ${ex.autoEncendidas}",
                        )
                        if (estado.revisando) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.padding(end = 8.dp))
                                Text(estado.mensaje)
                            }
                        } else if (estado.mensaje.startsWith("Grabación") || estado.mensaje.startsWith("Búsqueda")) {
                            Text(estado.mensaje, fontWeight = FontWeight.SemiBold)
                        }
                        for ((etiqueta, texto) in listOf(
                            Grabacion.APAGADAS to "Grabar: perilla en apagado",
                            Grabacion.BAJAS to "Grabar: perilla en bajas",
                            Grabacion.AUTO_ENCENDIDAS to "Grabar: automático, luces prendidas",
                            Grabacion.AUTO_APAGADAS to "Grabar: automático, luces apagadas",
                        )) {
                            Button(
                                onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_GRABAR_LUCES, etiqueta) },
                                enabled = puedeGrabar,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(texto) }
                        }
                    }
                }
                item { HorizontalDivider() }
                item {
                    Text("Mensajes que cambian con las luces", style = MaterialTheme.typography.titleMedium)
                }
                if (ex.sinLuz == 0 || ex.conLuz == 0) {
                    item {
                        Text(
                            "Hace falta al menos una grabación con luces apagadas y una con luces prendidas (mejor dos de cada caso).",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else if (ex.candidatos.isEmpty()) {
                    item {
                        Text(
                            if (ex.soloPerilla.isNotEmpty()) {
                                "Ningún mensaje sigue a las luces en automático: lo que cambia con la perilla (abajo) parece ser la " +
                                    "posición de la perilla, no si las luces están prendidas."
                            } else {
                                "Ningún mensaje cambia con las luces. Puede que ese dato no pase por la red a la que llega el adaptador."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    if (ex.candidatos.none { ex.usable(it) }) {
                        item {
                            Text(
                                if (ex.candidatos.none { it.confiable }) {
                                    "Todavía no se pueden usar: hacen falta al menos dos grabaciones de cada caso (luces " +
                                        "apagadas y prendidas), para descartar lo que coincide por casualidad."
                                } else {
                                    "Todavía no se pueden usar: grabá alternando (apagadas, prendidas, apagadas, prendidas). " +
                                        "Si no, algo que sube solo con el tiempo, como el odómetro, parece seguir a las luces."
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    items(ex.candidatos.take(20)) { c -> FilaCandidato(c, elegible = ex.usable(c), ajustes = ajustes) }
                }
                if (ex.soloPerilla.isNotEmpty()) {
                    item {
                        Text(
                            "Cambian con la perilla pero no con el automático (no sirven para el aviso):",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    items(ex.soloPerilla.take(10)) { c -> FilaCandidato(c) }
                }
                item {
                    Text(
                        "Para que lo revise yo, usá \"Compartir\" en el historial: se mandan también las grabaciones.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { confirmarBorrar = true }) { Text("Borrar grabaciones") }
                        Button(onClick = onCerrar) { Text("Volver") }
                    }
                }
            }
        }
    }

    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Borrar todas las grabaciones?") },
            text = { Text("Se borran las guiadas y las automáticas.") },
            confirmButton = {
                TextButton(onClick = { confirmarBorrar = false; Monitor.borrarGrabaciones() }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun FilaCandidato(c: Candidato, elegible: Boolean = false, ajustes: Ajustes? = null) {
    val ctx = LocalContext.current
    val regla = ReglaLuces.de(c)
    val enUso = ajustes?.reglaLuces == regla.guardar()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val origen = ClaveDiag.separar(c.id)?.let { (modulo, did) ->
                "${ModulosFord.nombre(modulo)}, dato %04X".format(did)
            } ?: "ID ${c.id}"
            Text(
                "$origen · byte ${c.byte} · bits %02X".format(c.mascara) + if (enUso) "  ✓ en uso" else "",
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Luces prendidas = %02X · %d grabaciones apagadas, %d prendidas"
                    .format(c.valorEncendidas, c.grabacionesApagadas, c.grabacionesEncendidas),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (elegible && !enUso) {
            TextButton(onClick = {
                Monitor.cambiarAjustes { it.copy(reglaLuces = regla.guardar()) }
                Monitor.tecnico("Aviso de luces: se usa $regla")
                ServicioMonitor.ajustesCambiados(ctx)
            }) { Text("Usar para el aviso") }
        }
    }
}

/** Consultas de diagnóstico a los módulos del auto, para buscar ahí el dato de las luces. */
@Composable
private fun SeccionModulos(estado: Estado, ajustes: Ajustes, puedeConsultar: Boolean) {
    val ctx = LocalContext.current
    val buscando = estado.revisando && estado.mensaje.startsWith("Buscando datos")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Probar el adaptador", style = MaterialTheme.typography.titleMedium)
        Text(
            "Averigua qué chip tiene el adaptador y si puede escuchar la red de carrocería (la de las luces), " +
                "que en Ford va por otras patas del conector. Los ELM327 comunes no llegan; los de chip STN " +
                "(OBDLink, vLinker) sí. Solo le pregunta cosas al adaptador, al auto no le cambia nada. " +
                "Hacelo con el contacto puesto.",
            style = MaterialTheme.typography.bodySmall,
        )
        ajustes.pruebaAdaptador?.let { Text(it) }
        OutlinedButton(
            onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_PROBAR_ADAPTADOR) },
            enabled = puedeConsultar,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Probar el adaptador") }

        Text("Preguntar a los módulos", style = MaterialTheme.typography.titleMedium)
        Text(
            "Además de escuchar la red, la app puede hacerle consultas de diagnóstico (solo lectura) a los módulos " +
                "del auto. El de carrocería maneja las luces, y el tablero y SYNC reciben ese dato: en los que contesten se " +
                "buscan los datos que tienen y después " +
                "se leen en cada grabación guiada. Hacelo con el contacto puesto y el auto quieto.",
            style = MaterialTheme.typography.bodySmall,
        )
        val modulos = ajustes.modulosDiag
        if (modulos != null) {
            Text(
                if (modulos.isEmpty()) {
                    "Ningún módulo contestó."
                } else {
                    "Contestan: " + modulos.joinToString { ModulosFord.nombre(it) }
                },
            )
        }
        OutlinedButton(
            onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_BUSCAR_MODULOS) },
            enabled = puedeConsultar,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (modulos == null) "Buscar módulos" else "Buscar módulos de nuevo") }

        for (codigo in modulos.orEmpty().filter { it in ModulosFord.PARA_LUCES }) {
            val nombre = ModulosFord.nombre(codigo)
            val datos = ajustes.datosDiag.count { it.startsWith("$codigo/") }
            val buscado = codigo in ajustes.modulosBuscados
            Text(
                "$nombre: " + when {
                    buscado -> "$datos datos encontrados"
                    datos > 0 -> "$datos datos encontrados (búsqueda sin terminar)"
                    else -> "todavía no se buscaron datos"
                },
            )
            Button(
                onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_BUSCAR_DATOS, codigo) },
                enabled = puedeConsultar,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Buscar datos en $nombre (unos 15 minutos)") }
        }
        if (buscando) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.padding(end = 8.dp))
                Text(estado.mensaje, Modifier.weight(1f))
            }
            OutlinedButton(
                onClick = { ServicioMonitor.enviar(ctx, ServicioMonitor.ACCION_CANCELAR_BUSQUEDA) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Cortar la búsqueda (se guarda lo encontrado)") }
        } else if (!estado.revisando && (
                estado.mensaje.startsWith("Contestan") || estado.mensaje.startsWith("Ningún módulo") ||
                    estado.mensaje.startsWith("El adaptador no contesta") || estado.mensaje.startsWith("No se encontró")
                )
        ) {
            Text(estado.mensaje, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Configuración del aviso hablado de luces apagadas. */
@Composable
private fun SeccionAvisoLuces(ajustes: Ajustes) {
    val ctx = LocalContext.current
    var velocidad by rememberSaveable { mutableStateOf(ajustes.velocidadAviso.toString()) }
    var segundos by rememberSaveable { mutableStateOf(ajustes.segundosAviso.toString()) }
    val regla = ReglaLuces.leer(ajustes.reglaLuces)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Aviso de luces apagadas", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Avisar con la voz")
                Text(
                    "Dice \"${Monitor.TEXTO_AVISO_LUCES}\" si vas rápido con las luces apagadas, y lo repite cada minuto. " +
                        "Suena aunque el celular esté en silencio.",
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
            OutlinedTextField(
                value = velocidad,
                onValueChange = { t ->
                    velocidad = t.filter(Char::isDigit).take(3)
                    velocidad.toIntOrNull()?.takeIf { it in 10..250 }?.let { v ->
                        Monitor.cambiarAjustes { it.copy(velocidadAviso = v) }
                    }
                },
                label = { Text("Desde (km/h)") },
                singleLine = true,
                isError = velocidad.toIntOrNull()?.let { it !in 10..250 } ?: true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = segundos,
                onValueChange = { t ->
                    segundos = t.filter(Char::isDigit).take(3)
                    segundos.toIntOrNull()?.takeIf { it in 0..600 }?.let { v ->
                        Monitor.cambiarAjustes { it.copy(segundosAviso = v) }
                    }
                },
                label = { Text("Durante (segundos)") },
                singleLine = true,
                isError = segundos.toIntOrNull()?.let { it !in 0..600 } ?: true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        if (regla != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Dato de las luces: $regla", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    Monitor.cambiarAjustes { it.copy(reglaLuces = null) }
                    ServicioMonitor.ajustesCambiados(ctx)
                }) { Text("Quitar") }
            }
            Text(
                "Vigila mientras el celular está conectado al auto (o con el monitoreo siempre activo).",
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Text(
                "Todavía no hay dato de las luces: elegí abajo el mensaje con \"Usar para el aviso\". Hasta entonces no avisa.",
                style = MaterialTheme.typography.bodySmall,
                color = ROJO,
            )
        }
        OutlinedButton(onClick = { Voz.decir(ctx, Monitor.TEXTO_AVISO_LUCES) }) { Text("Probar la voz") }
    }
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
        if (ajustes.mantenerActiva) "Activa siempre" else "No queda activa",
        if (!sinOptimizar) "⚠ Android puede cerrarla" else null,
        if (ajustes.alarmaDesconocidas) "aviso hablado activado" else "sin aviso hablado",
    ).joinToString(" · ")
    TarjetaPlegable("Segundo plano y avisos", resumen, abierta, { abierta = !abierta }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mantener activa siempre")
                Text(
                    "Arranca al prender el celular y queda esperando la conexión con el auto. Solo revisa cuando corresponde.",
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
            Text("✓ Android no la cierra por ahorro de batería.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text(
                "Android puede cerrarla para ahorrar batería. Permitile funcionar sin restricciones:",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { pedirSinOptimizacion(ctx) }) { Text("Quitar el ahorro de batería") }
        }
        Text(
            "En Xiaomi, Huawei u Oppo además hay que activar \"Inicio automático\" para la app en los ajustes del celular.",
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Aviso hablado para fallas que no son del GNC")
                Text(
                    "Dice con la voz el código y qué es la falla, aunque el celular esté en silencio o en No molestar. " +
                        "Los borrados del GNC usan una notificación normal.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = ajustes.alarmaDesconocidas,
                onCheckedChange = { activa -> Monitor.cambiarAjustes { it.copy(alarmaDesconocidas = activa) } },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Voz.decir(ctx, TextoVoz.fallasDesconocidas(listOf("P0300"))) }) {
                Text("Probar la voz")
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
    val resumen = ajustes.conocidos.sorted().joinToString().ifEmpty { "Ninguno todavía" }
    TarjetaPlegable("Códigos del GNC (se borran solos)", resumen, abierta, { abierta = !abierta }) {
        if (ajustes.conocidos.isEmpty()) {
            Text(
                "Ninguno todavía. Cuando aparezca el código del GNC, marcalo con \"Es del GNC\" o escribilo acá.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        for (c in ajustes.conocidos.sorted()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c, fontWeight = FontWeight.Bold)
                    Dtc.descripcion(c)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                TextButton(onClick = { Monitor.quitarConocido(c) }) { Text("Quitar") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = nuevo,
                onValueChange = { nuevo = it.uppercase().take(5) },
                label = { Text("Código, ej. P0171") },
                singleLine = true,
                isError = nuevo.isNotEmpty() && valido == null && nuevo.length == 5,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                valido?.let { marcarDelGnc(ctx, it) }
                nuevo = ""
            }, enabled = valido != null) { Text("Agregar") }
        }
    }
}

@Composable
private fun FilaEvento(e: Evento) {
    val color = when (e.tipo) {
        TipoEvento.FALLA_NUEVA, TipoEvento.ERROR, TipoEvento.LUCES -> ROJO
        TipoEvento.BORRADO, TipoEvento.BORRADO_MANUAL -> AMBAR
        TipoEvento.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(Modifier.fillMaxWidth()) {
        Row {
            Text(e.tipo.titulo, color = color, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(FECHA.format(Date(e.momento)), style = MaterialTheme.typography.bodySmall)
        }
        if (e.codigos.isNotEmpty()) Text(e.codigos.joinToString(), fontWeight = FontWeight.Bold)
        Text(e.texto, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}
