package com.dailycontrol.app.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dailycontrol.app.util.TimeUtil
import java.time.LocalDate

// 每日固定任务的提醒时刻表（0.5.0）：一行 = 任务的一个提醒时刻，每个时刻每天单独打卡。
// 删除所属任务时级联删除，避免孤儿数据
// remindMode：once = 到点只提醒一次；loop = 从 remindMinute 起每 loopIntervalMinutes 提醒一次，
// 直到 loopEndMinute 或当天打卡为止（背单词即 loop 10:00 / 90 分钟 / 23:00）
@Entity(
	tableName = "routine_slot",
	foreignKeys = [ForeignKey(
		entity = RoutineTask::class,
		parentColumns = ["id"],
		childColumns = ["taskId"],
		onDelete = ForeignKey.CASCADE
	)],
	indices = [Index("taskId")]
)
data class RoutineSlot(
	@PrimaryKey(autoGenerate = true) val id: Long = 0,
	val taskId: Long,             // 所属任务 id
	val remindMode: String,       // once / loop
	val remindMinute: Int,        // 提醒时刻（当日分钟数，570 = 9:30）；loop 模式为循环起点
	val loopIntervalMinutes: Int, // 循环间隔分钟（once 模式为 0）
	val loopEndMinute: Int,       // 循环截止时刻（当日分钟数；once 模式为 0）
	val lastDoneAt: Long = 0,     // 最近一次打卡时刻，epoch 毫秒；0 = 从未
	val lastLinkedRecordId: Long? = null // 打卡时自动插入的饮食/运动记录 id；取消打卡时据此删除
) {
	companion object {
		const val MODE_ONCE = "once"
		const val MODE_LOOP = "loop"
	}

	val isLoop: Boolean
		get() = remindMode == MODE_LOOP

	// 在指定日期是否已打卡：按设备时区取当日边界。完成状态按日期判断，次日自动失效——
	// 不需要任何「零点重置」任务
	fun isDoneOn(date: LocalDate): Boolean {
		return lastDoneAt in TimeUtil.startOfDayMillis(date) until TimeUtil.startOfDayMillis(date.plusDays(1))
	}
}
