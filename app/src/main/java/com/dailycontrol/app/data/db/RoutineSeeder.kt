package com.dailycontrol.app.data.db

import android.content.Context
import androidx.room.withTransaction
import com.dailycontrol.app.R
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.data.settings.SettingsRepository
import com.dailycontrol.app.util.TimeUtil
import kotlinx.coroutines.flow.first
import java.time.LocalDate

// 每日固定任务的一次性迁入（0.5.0）：把旧版写死的「背单词」搬进 routine_task / routine_slot。
// 它跨了两种存储（DataStore 的旧设置键 → Room 的任务表），所以放在数据库迁移这一层。
// 幂等：由设置标志 routine_seeded 保证全程只执行一次；全新安装也走这里（预置一条默认背单词，
// 与旧版「背单词卡常驻」的行为一致）。因此只有「标志未置位 且 任务表为空」时才写入——
// 你把任务删光之后，它不会被重新塞回来
object RoutineSeeder {

	suspend fun seedIfNeeded(context: Context) {
		val repo = SettingsRepository.get(context)
		if (repo.routineSeeded.first()) {
			return
		}
		val db = DailyControlDatabase.get(context)
		// 标志未置位但表里已有数据（例如全新安装首次启动前就恢复了新格式备份）：只补标志，不重复写入
		if (db.routineDao().countTasks() == 0) {
			val today = LocalDate.now()
			seedDefaultVocab(
				context, db,
				vocabPackage = repo.vocabPackage.first(),
				doneToday = repo.vocabDoneDate.first() == today.toString(),
				today = today
			)
		}
		repo.setRoutineSeeded(true)
	}

	// 默认背单词任务：沿用旧版写死的规则——10:00 起每 90 分钟一次，23:00 为止；
	// 跳转应用与「今天已背」的状态原样带过来（已背则把完成时间记在今天零点）
	private suspend fun seedDefaultVocab(
		context: Context,
		db: DailyControlDatabase,
		vocabPackage: String,
		doneToday: Boolean,
		today: LocalDate
	) {
		db.withTransaction {
			val taskId = db.routineDao().insertTask(
				RoutineTask(
					title = context.getString(R.string.routine_default_vocab_title),
					targetPackage = vocabPackage.trim().ifBlank { null },
					linkKind = RoutineTask.LINK_NONE,
					linkDietJson = null,
					linkExerciseJson = null,
					createdAt = System.currentTimeMillis()
				)
			)
			db.routineDao().insertSlot(
				RoutineSlot(
					taskId = taskId,
					remindMode = RoutineSlot.MODE_LOOP,
					remindMinute = 10 * 60,
					loopIntervalMinutes = 90,
					loopEndMinute = 23 * 60,
					lastDoneAt = if (doneToday) TimeUtil.startOfDayMillis(today) else 0L
				)
			)
		}
	}
}
