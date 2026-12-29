package com.lifepilot.core.phone

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import com.lifepilot.domain.phone.PhoneApp
import com.lifepilot.domain.phone.PhoneControl
import com.lifepilot.domain.phone.SettingsPage
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** [PhoneControl] with Android's normal, public ways of doing each thing. */
@Singleton
class AndroidPhoneControl @Inject constructor(@param:ApplicationContext private val context: Context) : PhoneControl {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val cameras = context.getSystemService(CameraManager::class.java)

    override suspend fun apps(): List<PhoneApp> = withContext(Dispatchers.IO) {
        val packages = context.packageManager
        @Suppress("DEPRECATION") // The replacement needs Android 13.
        packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .map { PhoneApp(ComponentName(it.packageName, it.name).flattenToString(), it.loadLabel(packages).toString()) }
    }

    override fun openApp(app: PhoneApp): Boolean {
        val component = ComponentName.unflattenFromString(app.id) ?: return false
        return start(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }

    override fun setAlarm(time: LocalTime, days: Set<DayOfWeek>, label: String?): Boolean = start(
        Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, time.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, time.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .apply {
                if (label != null) putExtra(AlarmClock.EXTRA_MESSAGE, label)
                // Calendar counts Sunday = 1 … Saturday = 7; DayOfWeek counts Monday = 1 … Sunday = 7.
                if (days.isNotEmpty()) putExtra(AlarmClock.EXTRA_DAYS, ArrayList(days.sorted().map { it.value % 7 + 1 }))
            },
    )

    override fun startTimer(seconds: Int): Boolean = start(
        Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true),
    )

    override fun showClock(timers: Boolean): Boolean =
        timers && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && start(Intent(AlarmClock.ACTION_SHOW_TIMERS)) ||
            start(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    override fun setFlashlight(on: Boolean): Boolean = try {
        val id = cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id != null) cameras.setTorchMode(id, on)
        id != null
    } catch (e: CameraAccessException) { // the camera is in use
        refused(e)
    } catch (e: IllegalArgumentException) {
        refused(e)
    }

    override fun volume(): Int? {
        val max = audio.getStreamMaxVolume(STREAM)
        return if (max > 0) (audio.getStreamVolume(STREAM) * 100f / max).roundToInt() else null
    }

    override fun setVolume(percent: Int): Int? {
        if (audio.isVolumeFixed) return null
        return try {
            val max = audio.getStreamMaxVolume(STREAM)
            audio.setStreamVolume(STREAM, (percent.coerceIn(0, 100) * max / 100f).roundToInt(), AudioManager.FLAG_SHOW_UI)
            volume()
        } catch (e: SecurityException) {
            refused(e)
            null
        }
    }

    override fun openSettings(page: SettingsPage): Boolean {
        val intent = when (page) {
            SettingsPage.MAIN -> Intent(Settings.ACTION_SETTINGS)
            SettingsPage.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
            SettingsPage.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SettingsPage.MOBILE_DATA, SettingsPage.HOTSPOT -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            SettingsPage.AIRPLANE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            SettingsPage.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            SettingsPage.SOUND -> Intent(Settings.ACTION_SOUND_SETTINGS)
            SettingsPage.DISPLAY -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            SettingsPage.BATTERY -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            SettingsPage.STORAGE -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            SettingsPage.DATE_TIME -> Intent(Settings.ACTION_DATE_SETTINGS)
        }
        return start(intent)
    }

    override fun searchWeb(query: String): Boolean = start(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q", query).build()),
    )

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: RuntimeException) { // ActivityNotFoundException or SecurityException
        refused(e)
    }

    private fun refused(e: Exception): Boolean {
        Log.w("PhoneControl", "The phone refused", e)
        return false
    }

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PhoneModule {
    @Binds
    abstract fun bindPhoneControl(impl: AndroidPhoneControl): PhoneControl
}
