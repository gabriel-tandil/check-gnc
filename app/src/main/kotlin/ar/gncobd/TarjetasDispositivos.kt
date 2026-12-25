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

// Las tarjetas para elegir el adaptador OBD y el Bluetooth del auto.

@Composable
internal fun TarjetaAdaptador(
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
                        Monitor.cambiarAjustes { it.copy(direccionAdaptador = direccion, nombreAdaptador = nombre.trim()) }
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
internal fun TarjetaAuto(ajustes: Ajustes, dispositivos: List<Pair<String, String>>, abiertaEstado: MutableState<Boolean>) {
    val ctx = LocalContext.current
    var abierta by abiertaEstado
    val estadoAuto = when {
        ajustes.direccionAuto == null -> null
        ajustes.autoConectado -> stringResource(R.string.auto_revisando)
        ajustes.siguePorAdaptador -> stringResource(R.string.sigue_por_adaptador)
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
                            it.copy(direccionAuto = op?.second, nombreAuto = op?.first?.trim(), autoConectado = yaConectado)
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
        if (ajustes.direccionAuto != null && !ajustes.autoConectado && !ajustes.siguePorAdaptador) {
            Text(
                stringResource(R.string.auto_no_detectado),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
