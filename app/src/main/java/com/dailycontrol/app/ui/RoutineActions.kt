package com.dailycontrol.app.ui

import android.content.Context
import androidx.room.withTransaction
import com.dailycontrol.app.data.db.DailyControlDatabase
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.notify.Notifier
import com.dailycontrol.app.schedule.RoutinePlanner

// 每日固定任务的操作编排（0.5.0）：今日页与设置页共用，把「落库 + 闹钟 + 通知」三步收在一处——
// 页面只调用这里，不各自拼事务与排程
object RoutineActions {

	// 打卡：写完成状态 → 把该时刻的提醒排到明天 → 撤下它的通知
	suspend fun markDone(context: Context, slot: RoutineSlot, doneAt: Long = System.currentTimeMillis()) {
		val updated = slot.copy(lastDoneAt = doneAt, lastLinkedRecordId = null)
		writeSlot(context, updated)
		RoutinePlanner.schedule(context, updated)
		Notifier.cancelRoutineNotification(context, updated.id)
	}

	// 取消打卡：清完成状态 → 按剩余时间重排提醒（今天的时刻已过则排到明天）→ 撤下通知
	suspend fun undoDone(context: Context, slot: RoutineSlot) {
		val updated = slot.copy(lastDoneAt = 0L, lastLinkedRecordId = null)
		writeSlot(context, updated)
		RoutinePlanner.schedule(context, updated)
		Notifier.cancelRoutineNotification(context, updated.id)
	}

	private suspend fun writeSlot(context: Context, slot: RoutineSlot) {
		val db = DailyControlDatabase.get(context)
		db.withTransaction {
			db.routineDao().updateSlot(slot)
		}
	}
}
