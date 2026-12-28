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

// La tarjeta de estado: conexiones, resultado de la última revisión, datos en vivo y códigos.

@Composable
internal fun TarjetaEstado(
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
                Text(stringResource(R.string.app_activa_corto), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
                Switch(
                    checked = ajustes.activa,
                    onCheckedChange = { v ->
                        Monitor.cambiarAjustes { it.copy(activa = v) }
                        ServicioMonitor.ajustesCambiados(ctx)
                        if (v) Monitor.comprobarAuto(ctx, "al prender la app")
                    },
                )
            }
            val adaptador by Monitor.adaptador.collectAsStateWithLifecycle()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val (colorAuto, textoAuto) = when {
                    ajustes.direccionAuto == null -> GRIS to R.string.con_sin_elegir
                    ajustes.autoConectado -> VERDE to R.string.con_conectado
                    ajustes.siguePorAdaptador -> AMARILLO to R.string.con_sigue_obd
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
            // En espera (sin el Bluetooth del auto conectado) el resultado es de la última revisión,
            // quizás de hace horas: no va como título, que parecería que está pasando ahora.
            val enEspera = (!ajustes.activa || ajustes.direccionAuto != null) && !ajustes.debeMonitorear && !estado.revisando
            val titulo = when {
                !ajustes.activa && !estado.revisando -> stringResource(R.string.app_apagada)
                enEspera -> stringResource(R.string.auto_esperando)
                else -> estado.mensaje
            }
            Text(titulo, fontWeight = FontWeight.SemiBold)
            if (!ajustes.activa) {
                Text(stringResource(R.string.app_apagada_ayuda), style = MaterialTheme.typography.bodySmall)
            } else if (!ajustes.borrarAutomatico) {
                Text(stringResource(R.string.solo_lectura_aviso), style = MaterialTheme.typography.bodySmall, color = AMBAR)
            }
            estado.ultimaRevision?.let {
                val fecha = FECHA.format(Date(it))
                Text(
                    stringResource(R.string.ultima_revision, if (enEspera) "$fecha · ${estado.mensaje}" else fecha),
                    style = MaterialTheme.typography.bodySmall,
                )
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
                val caliente = ajustes.avisoTemperatura && (v.temperatura ?: 0) >= ajustes.temperaturaMaxima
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
            }
            // El borrado a mano: con fallas que no son del GNC (no se borran solas), y en solo
            // lectura con cualquier falla (ahí tampoco se borran las del GNC).
            val hayCodigos = estado.confirmados.isNotEmpty() || estado.pendientes.isNotEmpty()
            if (hayDesconocidas || (hayCodigos && !ajustes.borrarAutomatico)) {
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

/** Un recuadro de conexión (auto o adaptador): punto de color, nombre y estado. Al tocarlo abre su tarjeta. */
@Composable
internal fun RowScope.RecuadroConexion(nombre: String, estado: String, color: Color, onClick: () -> Unit) {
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
internal fun RowScope.DatoVivo(emoji: String, texto: String?, descripcion: String, alerta: Boolean = false) {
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

/** Agrega el código a los del GNC y revisa enseguida, para borrarlo sin esperar al próximo ciclo. */
internal fun marcarDelGnc(context: Context, codigo: String) {
    Monitor.agregarConocido(codigo)
    if (Monitor.ajustes.value.direccionAdaptador != null && tienePermisos(context)) {
        ServicioMonitor.enviar(context, ServicioMonitor.ACCION_REVISAR_AHORA, "código $codigo marcado como del GNC")
    }
}

@Composable
internal fun FilaCodigo(codigo: String, conocido: Boolean) {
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
