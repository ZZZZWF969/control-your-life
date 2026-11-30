package com.dailycontrol.app.schedule

import android.content.Context
import com.dailycontrol.app.data.db.DailyControlDatabase
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.notify.Notifier
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

// 每日固定任务排程器（0.5.0，取代背单词专用的 VocabPlanner）：每个提醒时刻一条独立闹钟链。
// 「排下一个触发点」规则（幂等可重入，自愈与编辑保存后都调它）：
//   当天已打卡 → 排到明天的首个触发点（当天不再打扰）
//   未打卡     → once：今天的时刻（已过则明天）
//                loop：从今天起点按间隔推进到晚于现在的第一个锚点；越过截止时刻则排明天起点
// 到点 → 未打卡才发通知 → 续排下一个。完成状态按日期判断，次日自动失效，不需要零点重置任务
object RoutinePlanner {

	// 某时刻规则在 from 之后的下一个触发点（未打卡状态下的自然推进）
	fun nextTriggerAfter(slot: RoutineSlot, from: ZonedDateTime): ZonedDateTime {
		val start = from.toLocalDate().atStartOfDay(from.zone).plusMinutes(slot.remindMinute.toLong())
		return when (slot.remindMode) {
			RoutineSlot.MODE_LOOP -> nextLoopAnchorAfter(slot, start, from)
			else -> if (start.isAfter(from)) start else start.plusDays(1)
		}
	}

	// 循环模式的下一锚点：逻辑就是一个 while——从今天起点不断 +间隔 直到晚于 from，
	// 中途越过截止时刻就跳到明天起点
	private fun nextLoopAnchorAfter(slot: RoutineSlot, start: ZonedDateTime, from: ZonedDateTime): ZonedDateTime {
		// 截止时刻来自用户输入与备份文件，夹到合法范围内——坏数据不应让排程抛异常
		val end = LocalTime.ofSecondOfDay(slot.loopEndMinute.coerceIn(0, 1439) * 60L)
		var anchor = start
		while (!anchor.isAfter(from)) {
			anchor = anchor.plusMinutes(slot.loopIntervalMinutes.toLong())
			if (anchor.toLocalTime().isAfter(end)) {
				return start.plusDays(1)
			}
		}
		return anchor
	}

	// 为一个提醒时刻排下一个闹钟
	fun schedule(context: Context, slot: RoutineSlot, now: ZonedDateTime = ZonedDateTime.now()) {
		val today = now.toLocalDate()
		val next = if (slot.isDoneOn(today)) {
			// 已打卡：直接排明天的首个触发点
			today.plusDays(1).atStartOfDay(now.zone).plusMinutes(slot.remindMinute.toLong())
		} else {
			nextTriggerAfter(slot, now)
		}
		ReminderScheduler.schedule(
			context,
			ReminderReason.routineSlotCode(slot.id),
			next.toInstant().toEpochMilli()
		)
	}

	// 全量重排：应用启动 / 开机 / 恢复备份后的自愈入口（逐时刻覆盖式重排，怎么重跑都安全）
	suspend fun rescheduleAll(context: Context) {
		val now = ZonedDateTime.now()
		DailyControlDatabase.get(context).routineDao().getAllSlots().forEach { slot ->
			schedule(context, slot, now)
		}
	}

	// 闹钟到点：未打卡才发通知，随后续排下一个；时刻已被删除则撤掉残留闹钟
	suspend fun onFired(context: Context, slotId: Long) {
		val found = DailyControlDatabase.get(context).routineDao().getSlotWithTask(slotId)
		if (found == null) {
			ReminderScheduler.cancel(context, ReminderReason.routineSlotCode(slotId))
			return
		}
		if (!found.slot.isDoneOn(LocalDate.now())) {
			Notifier.sendRoutineNotification(context, found)
		}
		schedule(context, found.slot)
	}
}
