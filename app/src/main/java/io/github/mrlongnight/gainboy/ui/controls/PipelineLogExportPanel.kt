package io.github.mrlongnight.gainboy.ui.controls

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
    Text("Aktuelle und vorherige Pipeline-Logs als Textdatei teilen.")
    TextButton(onClick = {
        scope.launch {
            try {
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
                Toast.makeText(
                    context,
                    failure.cause?.message ?: failure.message ?: "Logfile-Export fehlgeschlagen",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }) {
        Text("LOGFILE EXPORTIEREN")
    }
}
