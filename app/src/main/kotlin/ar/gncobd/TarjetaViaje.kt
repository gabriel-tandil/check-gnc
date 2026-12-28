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

// La tarjeta de avisos en el viaje (luces y motor caliente) y la edición de los textos hablados.

/** Avisos durante el viaje: recordatorio de luces y temperatura del motor. */
@Composable
internal fun TarjetaViaje(ajustes: Ajustes) {
    val ctx = LocalContext.current
    var abierta by rememberSaveable { mutableStateOf(false) }
    val resumen = listOfNotNull(
        if (ajustes.avisoCinturon) stringResource(R.string.viaje_cinturon) else null,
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
                Text(stringResource(R.string.cinturon_titulo))
                Text(
                    stringResource(R.string.cinturon_ayuda, stringResource(R.string.voz_cinturon)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = ajustes.avisoCinturon,
                onCheckedChange = { v ->
                    Monitor.cambiarAjustes { it.copy(avisoCinturon = v) }
                    ServicioMonitor.ajustesCambiados(ctx)
                },
            )
        }
        CampoNumero(
            stringResource(R.string.campo_desde_kmh, Unidades.nombreVelocidad(ctx, ajustes)),
            Unidades.velocidad(ajustes.velocidadCinturon, ajustes),
            Unidades.rangoVelocidad(1..60, ajustes),
            Modifier.fillMaxWidth(),
        ) { v ->
            Monitor.cambiarAjustes { it.copy(velocidadCinturon = Unidades.aKmh(v, it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Voz.decir(ctx, Frases.cinturon(ctx)) }) { Text(stringResource(R.string.probar_voz)) }
            EditarVoz(ajustes.vozCinturon, Frases.cinturonOriginal(ctx), null) { v -> Monitor.cambiarAjustes { it.copy(vozCinturon = v) } }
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
internal fun EditarVoz(actual: String?, original: String, ayuda: String?, guardar: (String?) -> Unit) {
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
