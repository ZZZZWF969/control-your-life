package com.dailycontrol.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import java.text.Collator
import java.util.Locale

// 「手机上可启动的应用」清单（0.5.0 每日固定任务选跳转目标用）：无状态查询工具，谁需要谁调用
object InstalledApps {

	// 一个可启动的应用：显示名 + 包名 + 图标
	data class AppEntry(val label: String, val packageName: String, val icon: Drawable)

	// 列出全部带桌面入口的应用（按应用名排序，中文按拼音序），排除应用自身。
	// 依赖 Manifest 的 <queries> MAIN/LAUNCHER 声明，否则什么都查不到（env-pitfalls #12）
	fun listLaunchable(context: Context): List<AppEntry> {
		val pm = context.packageManager
		val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
		// 新接口用 ResolveInfoFlags 传标志位（int 重载已废弃）
		val resolved = pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
		val collator = Collator.getInstance(Locale.CHINA)
		return resolved
			.mapNotNull { it.activityInfo }
			.filter { it.packageName != context.packageName }
			.map { info -> AppEntry(info.loadLabel(pm).toString(), info.packageName, info.loadIcon(pm)) }
			// 同一应用可能有多个桌面入口，按包名去重
			.distinctBy { it.packageName }
			.sortedWith(compareBy(collator) { it.label })
	}

	// 某个包名的应用显示名；未安装或读不到时返回 null
	fun labelOf(context: Context, packageName: String): String? {
		return runCatching {
			context.packageManager.getApplicationLabel(
				context.packageManager.getApplicationInfo(packageName, 0)
			).toString()
		}.getOrNull()
	}
}
