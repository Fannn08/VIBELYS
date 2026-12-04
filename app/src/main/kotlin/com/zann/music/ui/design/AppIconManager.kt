package com.zann.music.ui.design

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

data class IconStyle(val key: String, val label: String, val background: Int, val tint: Int?)

/** Mengganti ikon aplikasi di launcher lewat activity-alias di AndroidManifest. */
object AppIconManager {
    private const val NAMESPACE = "com.zann.music"

    val styles = listOf(
    IconStyle("bawaan", "Bawaan", 0xFF100F0B.toInt(), null),
    IconStyle("malam", "Malam", 0xFF0B0B12.toInt(), 0xFFFF9A5C.toInt()),
    IconStyle("kaca", "Kaca", 0xFF8B5CF6.toInt(), 0xFFFFFFFF.toInt()),
    IconStyle("emas", "Emas", 0xFF17120A.toInt(), 0xFFE3B341.toInt()),
    IconStyle("hutan", "Hutan", 0xFFE3E8DA.toInt(), 0xFF3F6B2F.toInt()),
    IconStyle("samudra", "Samudra", 0xFF0F3B5C.toInt(), 0xFF5CC8F5.toInt()),
    IconStyle("senja", "Senja", 0xFFF4476B.toInt(), 0xFFFFFFFF.toInt()),
    IconStyle("piringan", "Piringan", 0xFF151515.toInt(), 0xFFE0B13E.toInt()),
    IconStyle("neon", "Neon", 0xFF0A0A18.toInt(), 0xFFFF3EA5.toInt()),
    IconStyle("gema", "Gema", 0xFF1D3FBF.toInt(), 0xFFFFFFFF.toInt()),
    IconStyle("bintang", "Bintang", 0xFF1B1B4A.toInt(), 0xFFF2E3C0.toInt()),
    IconStyle("aurora", "Aurora", 0xFF3FE0C5.toInt(), 0xFFFFFFFF.toInt()),
    IconStyle("sakura", "Sakura", 0xFFFFE0EA.toInt(), 0xFFD6366F.toInt()),
    IconStyle("mono", "Mono", 0xFFFFFFFF.toInt(), 0xFF000000.toInt()),
    IconStyle("kopi", "Kopi", 0xFF3A2A1E.toInt(), 0xFFEBDCC5.toInt()),
    IconStyle("ruby", "Ruby", 0xFF8A1038.toInt(), 0xFFFFFFFF.toInt()),
    )

    private fun component(context: Context, key: String) =
        ComponentName(context.packageName, "$NAMESPACE.Icon" + key.replaceFirstChar { it.uppercase() })

    fun apply(context: Context, key: String) {
        val target = styles.firstOrNull { it.key == key }?.key ?: "bawaan"
        val pm = context.packageManager
        runCatching {
            // Aktifkan yang baru dulu agar aplikasi tidak pernah tanpa ikon peluncur.
            if (pm.getComponentEnabledSetting(component(context, target)) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(component(context, target), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            }
            styles.filter { it.key != target }.forEach {
                val c = component(context, it.key)
                if (pm.getComponentEnabledSetting(c) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(c, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}
