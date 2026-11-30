package com.dailycontrol.app.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dailycontrol.app.backup.BackupManager
import com.dailycontrol.app.data.db.RoutineSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// 开机重排接收器：手机重启后系统闹钟会被清空，这里负责恢复全部每日提醒
// 注：依赖「自启动」权限（HyperOS 需用户手动授予，真机批会引导）
class BootReceiver : BroadcastReceiver() {

	override fun onReceive(context: Context, intent: Intent) {
		if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
			return
		}
		val pendingResult = goAsync()
		CoroutineScope(Dispatchers.IO).launch {
			try {
				// 开机恢复全部每日提醒、未来待办提醒与起床唤醒计划。
				// 固定任务先过一次迁入检查：覆盖安装新版本后还没打开过应用就重启的话，迁入在这里补做
				RoutineSeeder.seedIfNeeded(context)
				DailyPlanner.rescheduleMeals(context)
				DailyPlanner.reschedulePlan(context)
				DailyPlanner.rescheduleTodoTasks(context)
				RoutinePlanner.rescheduleAll(context)
				WakePlanner.rescheduleFromStore(context)
				BackupManager.ensureScheduledOnStartup(context)
			} finally {
				pendingResult.finish()
			}
		}
	}
}
