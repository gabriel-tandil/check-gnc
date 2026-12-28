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

// Las tarjetas de segundo plano, códigos del GNC, configuración y acerca de.

@Composable
internal fun TarjetaSegundoPlano(ajustes: Ajustes, permisosOk: Boolean) {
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
internal fun pedirSinOptimizacion(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName)),
        )
    } catch (_: Exception) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

@Composable
internal fun TarjetaConocidos(ajustes: Ajustes) {
    val ctx = LocalContext.current
    var nuevo by remember { mutableStateOf("") }
    val valido = Dtc.normalizar(nuevo)
    var abierta by rememberSaveable { mutableStateOf(false) }
    val ninguno = stringResource(R.string.ninguno_todavia)
    val codigos = ajustes.conocidos.sorted().joinToString().ifEmpty { ninguno }
    val resumen = if (ajustes.borrarAutomatico) codigos else stringResource(R.string.solo_lectura_aviso) + " · " + codigos
    TarjetaPlegable(stringResource(R.string.conocidos_titulo), resumen, abierta, { abierta = !abierta }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.borrar_auto_titulo))
                Text(stringResource(R.string.borrar_auto_ayuda), style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = ajustes.borrarAutomatico,
                onCheckedChange = { v -> Monitor.cambiarAjustes { it.copy(borrarAutomatico = v) } },
            )
        }
        HorizontalDivider()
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
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.borrar_inicio_titulo))
                Text(stringResource(R.string.borrar_inicio_ayuda), style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = ajustes.borrarAlInicio,
                onCheckedChange = { activo -> Monitor.cambiarAjustes { it.copy(borrarAlInicio = activo) } },
            )
        }
        if (ajustes.borrarConMotorParado) {
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.motor_parado_titulo))
                    Text(stringResource(R.string.motor_parado_ayuda), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { Monitor.olvidarMotorParado(ctx) }) { Text(stringResource(R.string.olvidar)) }
            }
        }
    }
}

/** Idioma y unidades, juntos en una tarjeta. */
@Composable
internal fun TarjetaConfiguracion(ajustes: Ajustes) {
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
internal fun OpcionesUnidad(elegida: String?, opciones: List<Pair<String, String>>, elegir: (String?) -> Unit) {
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

internal fun cambiarIdioma(context: Context, etiqueta: String?) {
    if (Idioma.elegido(context) == etiqueta) return
    Idioma.elegir(context, etiqueta)
    Monitor.tecnico("Idioma: ${etiqueta ?: "el del celular"}")
    Notificaciones.crearCanales(context)
    Voz.cerrar(context) // Se vuelve a preparar con el idioma nuevo.
    Monitor.idiomaCambiado()
    (context as? Activity)?.recreate()
}

/** Acerca de: versión, repositorio y licencia. */
@Composable
internal fun TarjetaAcerca() {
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

internal const val REPOSITORIO = "https://github.com/gabriel-tandil/check-gnc"
