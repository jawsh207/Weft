package app.weft.keyboard.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.PermissionChecker

/**
 * Translucent permission prompt launched from the keyboard when the mic key is
 * tapped without microphone permission, keeping the user over their current app
 * instead of navigating away to SettingsActivity.
 */
class MicPermissionActivity : ComponentActivity() {

    private val requestMicPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                val pmGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (pmGranted || !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                    openAppDetails()
                }
            }
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PermissionChecker.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PermissionChecker.PERMISSION_GRANTED
        ) {
            finish()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            // PackageManager granted RECORD_AUDIO, so AppOps / system privacy controls are blocking it.
            openAppDetails()
            finish()
            return
        }
        requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun openAppDetails() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    companion object {
        /** Opens the translucent microphone permission flow from the IME service. */
        fun launch(context: Context) {
            val intent = Intent(context, MicPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
