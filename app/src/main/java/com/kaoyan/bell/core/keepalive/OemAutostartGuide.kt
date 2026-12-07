package com.kaoyan.bell.core.keepalive

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens each OEM's "autostart / background whitelist" settings page so the user can stop
 * the vendor ROM from killing the app.
 *
 * There is no cross-OEM API for this, so we try the known components in order and fall
 * back to plain instructions. Two things about this are easy to get wrong and were:
 *
 *  - **Do not pre-check with [android.content.pm.PackageManager.resolveActivity].** Since
 *    Android 11 that call is filtered by package visibility, and without a `<queries>`
 *    entry it returns null for every OEM package — which silently turned this whole
 *    feature into a no-op on *every* device, not just the ones with a wrong component
 *    name. `startActivity` is not subject to that filtering, so attempting the launch and
 *    catching the failure is the only reliable probe.
 *  - **Honor is not Huawei.** Since the 2020 spin-off, MagicOS ships
 *    `com.hihonor.systemmanager`, not `com.huawei.systemmanager`. The Activity class name
 *    is still the legacy Huawei one, which is why the package and class below disagree.
 */
@Singleton
class OemAutostartGuide @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * OEM page candidates for this device, most likely first. Never pre-filtered.
     *
     * @param manufacturer `Build.MANUFACTURER` lowercased — on iQOO phones this is still
     *   "vivo" (only `Build.BRAND` says "iqoo"), so the brand must be passed separately or
     *   every iQOO lands on the vivo branch.
     */
    private fun candidates(manufacturer: String, brand: String): List<Intent> {
        fun component(pkg: String, cls: String) =
            Intent().setComponent(ComponentName(pkg, cls))
        return when {
            manufacturer.contains("honor") -> listOf(
                // MagicOS: package is hihonor, class name is the legacy Huawei one.
                component(
                    "com.hihonor.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                ),
                component(
                    "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                ),
                // Devices that kept the older Honor package.
                component(
                    "com.honor.systemmanager",
                    "com.honor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                ),
            )
            manufacturer.contains("huawei") -> listOf(
                component(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                ),
                component(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity",
                ),
            )
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") -> listOf(
                component(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                ),
                component(
                    "com.miui.securitycenter",
                    "com.miui.securitycenter.component.MainActivity",
                ),
            )
            manufacturer.contains("oppo") || manufacturer.contains("realme") ||
                manufacturer.contains("oneplus") -> listOf(
                component(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                ),
                component(
                    "com.coloros.phonemanager",
                    "com.coloros.phonemanager.permission.startup.StartupAppListActivity",
                ),
            )
            // iQOO reports MANUFACTURER="vivo" and BRAND="iQOO". OriginOS ships both
            // packages, but the iQOO build routes through com.iqoo.secure first, so the
            // order is brand-dependent rather than a single vivo/iQOO branch.
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> {
                val vivoPage = component(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                )
                val iqooPage = component(
                    "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
                )
                // OriginOS publishes the autostart page under this implicit action even on
                // builds where the class name moved; verified on V2502A/Android 16, where it
                // resolves to com.vivo.permissionmanager/.activity.BgStartUpManagerActivity.
                val actionPage = Intent("com.iqoo.secure.BGSTARTUPMANAGER")
                (if (brand.contains("iqoo")) listOf(iqooPage, vivoPage) else listOf(vivoPage, iqooPage)) +
                    actionPage
            }
            else -> emptyList()
        }
    }

    /**
     * Opens the first OEM page that actually launches.
     *
     * @return true if a vendor page was opened; false means none of the candidates exist on
     *   this ROM and the caller should show [manualSteps] instead of leaving the user with a
     *   button that does nothing.
     */
    fun launchAutostartSettings(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        for (intent in candidates(manufacturer, brand)) {
            // Some ROMs only expose the page through an implicit action (no component).
            val label = intent.component ?: intent.action
            val started = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                // Expected for every candidate but the right one; logged at debug level so
                // a real report still leaves a trace without spamming on working devices.
                Log.d(TAG, "no autostart page at $label", it)
            }.isSuccess
            if (started) {
                Log.i(TAG, "opened autostart page: $label")
                return true
            }
        }
        Log.w(TAG, "no OEM autostart page found for manufacturer=$manufacturer")
        return false
    }

    /**
     * Opens the vendor "background power / freeze" page, separate from the autostart page.
     *
     * On OriginOS the two are distinct switches and both must be on: autostart governs
     * whether the app may start at all, the power page governs whether it keeps running
     * after the screen goes off. The app's old guidance only ever opened the first one,
     * so users could tick everything the app showed and still be frozen out.
     */
    fun launchBatterySettings(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val candidates = if (manufacturer.contains("vivo") || manufacturer.contains("iqoo")) {
            listOf(
                ComponentName(
                    "com.iqoo.powersaving",
                    "com.iqoo.powersaving.PowerSavingManagerActivity",
                ),
                ComponentName(
                    "com.iqoo.powersaving",
                    "com.iqoo.powersaving.activity.ExcessivePowerManagerActivity",
                ),
            )
        } else {
            emptyList()
        }
        for (component in candidates) {
            val started = runCatching {
                context.startActivity(
                    Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure {
                Log.d(TAG, "no battery page at $component", it)
            }.isSuccess
            if (started) {
                Log.i(TAG, "opened battery page: $component")
                return true
            }
        }
        Log.w(TAG, "no OEM battery page found for manufacturer=$manufacturer")
        return false
    }

    /** Step-by-step navigation for [manufacturer], shown when no page could be opened. */
    fun manualSteps(): String {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("honor") || manufacturer.contains("huawei") ->
                "设置 → 应用 → 应用启动管理 → 找到「耳语小忍」→ 关闭「自动管理」，" +
                    "然后打开「允许自启动」「允许关联启动」「允许后台活动」。"
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") ->
                "设置 → 应用设置 → 应用管理 → 找到「耳语小忍」→ 自启动 → 允许。" +
                    "再在「省电与电池」里把本应用设为「无限制」。"
            manufacturer.contains("oppo") || manufacturer.contains("realme") ||
                manufacturer.contains("oneplus") ->
                "设置 → 电池 → 应用耗电管理 → 找到「耳语小忍」→ 允许「后台运行」和「自启动」。"
            // vivo/OriginOS freezes a backgrounded app ~5 min after the screen goes off and
            // zeroes its media volume unless ALL of these are set. The app used to list only
            // the first two, which is why "保活都开了" still failed in the field.
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") ->
                "① 设置 → 电池 → 后台耗电管理 → 「耳语小忍」→ 允许后台高耗电；\n" +
                    "② i 管家 → 应用管理 → 权限管理 → 自启动 → 允许；\n" +
                    "③ 设置 → 电池 → 智能后台冻结 → 把「耳语小忍」设为「不受冻结影响」；\n" +
                    "④ 设置 → 声音与振动 → 应用音量管理 → 「耳语小忍」→ 允许与其他应用同时播放" +
                    "（否则锁屏后铃声音量会被系统归零）。"
            else ->
                "设置 → 应用 → 找到「耳语小忍」→ 电池 → 选择「不受限制」或「无限制」，" +
                    "并在同页允许「自启动」和「后台活动」。"
        }
    }

    private companion object {
        const val TAG = "KaoyanBell.OemGuide"
    }
}
