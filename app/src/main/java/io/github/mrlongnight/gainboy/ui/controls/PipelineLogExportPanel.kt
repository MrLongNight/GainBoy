package io.github.mrlongnight.gainboy.ui.controls

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import io.github.mrlongnight.gainboy.data.PipelineLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun PipelineLogExportPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Text("Aktuelle und vorherige Pipeline-Logs chronologisch teilen oder ausschließlich den Logtext kopieren.")
    TextButton(onClick = {
        scope.launch {
            try {
                PipelineLog.record(context, "pipeline=log_export_requested")
                val file = PipelineLog.exportFile(context)
                val uri = FileProvider.getUriForFile(
                    context,
                    context.packageName + ".fileprovider",
                    file
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Pipeline-Log teilen"))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                showLogError(context, "log_export", failure, "Logfile-Export fehlgeschlagen")
            }
        }
    }) {
        Text("LOGFILE EXPORTIEREN")
    }
    TextButton(onClick = {
        scope.launch {
            try {
                PipelineLog.record(context, "pipeline=clipboard_copy_requested")
                val logText = PipelineLog.readLogText(context)
                if (logText.isBlank()) {
                    Toast.makeText(context, "Noch keine Logeinträge vorhanden", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("GainBoy Pipeline Log", logText))
                PipelineLog.record(context, "pipeline=clipboard_copy_completed characters=${logText.length}")
                Toast.makeText(context, "Nur Log-Inhalt kopiert", Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                showLogError(context, "clipboard_copy", failure, "Log-Inhalt konnte nicht kopiert werden")
            }
        }
    }) {
        Text("NUR LOG-INHALT KOPIEREN")
    }
}

private fun showLogError(context: Context, operation: String, failure: Exception, fallback: String) {
    PipelineLog.record(
        context,
        "pipeline=${operation}_failure " + PipelineLog.formatFailure(failure)
    )
    Toast.makeText(
        context,
        failure.cause?.message ?: failure.message ?: fallback,
        Toast.LENGTH_LONG
    ).show()
}
