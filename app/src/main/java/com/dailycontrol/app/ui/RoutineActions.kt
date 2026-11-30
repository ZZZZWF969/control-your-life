package com.dailycontrol.app.ui

import android.content.Context
import androidx.room.withTransaction
import com.dailycontrol.app.data.db.DailyControlDatabase
import com.dailycontrol.app.data.entity.RoutineLink
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.notify.Notifier
import com.dailycontrol.app.schedule.ReminderReason
import com.dailycontrol.app.schedule.ReminderScheduler
import com.dailycontrol.app.schedule.RoutinePlanner

// 每日固定任务的操作编排（0.5.0）：今日页与设置页共用，把「落库 + 闹钟 + 通知」三步收在一处——
// 页面只调用这里，不各自拼事务与排程
object RoutineActions {

	// 打卡：任务配了自动记录时，先按模板落那条记录，再写完成状态（同一事务）→ 把该时刻的提醒排到明天 →
	// 撤下它的通知。返回实际生效的自动记录类型，供界面提示「已顺手记一笔」
	suspend fun markDone(
		context: Context,
		task: RoutineTask,
		slot: RoutineSlot,
		doneAt: Long = System.currentTimeMillis()
	): RoutineLink {
		val db = DailyControlDatabase.get(context)
		val link = RoutineLink.decode(task.linkKind, task.linkDietJson, task.linkExerciseJson)
		db.withTransaction {
			// 自动记录与完成状态同事务：要么都成，要么都不动
			val linkedId = insertLinkedRecord(db, link, doneAt)
			db.routineDao().updateSlot(slot.copy(lastDoneAt = doneAt, lastLinkedRecordId = linkedId))
		}
		RoutinePlanner.schedule(context, slot.copy(lastDoneAt = doneAt))
		Notifier.cancelRoutineNotification(context, slot.id)
		return link
	}

	// 取消打卡：删掉这个时刻自动插入的那条记录、清完成状态（同一事务）→ 按剩余时间重排提醒 → 撤下通知。
	// 只删「它自己插入的」那一条（按 lastLinkedRecordId 定位），手动另记的同名记录不受影响
	suspend fun undoDone(context: Context, task: RoutineTask, slot: RoutineSlot) {
		val db = DailyControlDatabase.get(context)
		val cleared = slot.copy(lastDoneAt = 0L, lastLinkedRecordId = null)
		db.withTransaction {
			slot.lastLinkedRecordId?.let { linkedId ->
				when (RoutineLink.decode(task.linkKind, task.linkDietJson, task.linkExerciseJson)) {
					is RoutineLink.Diet -> db.dietRecordDao().deleteById(linkedId)
					is RoutineLink.Exercise -> db.exerciseRecordDao().deleteById(linkedId)
					is RoutineLink.None -> Unit
				}
			}
			db.routineDao().updateSlot(cleared)
		}
		RoutinePlanner.schedule(context, cleared)
		Notifier.cancelRoutineNotification(context, slot.id)
	}

	// 按模板插入一条记录并返回其 id；模板为「不记录」时返回 null。
	// 时间规则：饮食的进食时间 = 打卡时刻；运动的结束 = 打卡时刻、开始往前推时长
	private suspend fun insertLinkedRecord(db: DailyControlDatabase, link: RoutineLink, doneAt: Long): Long? {
		return when (link) {
			is RoutineLink.None -> null
			is RoutineLink.Diet -> RecordSaver.saveDietRecordWithItems(
				db,
				link.record.copy(id = 0L, eatenAt = doneAt, recordedAt = doneAt),
				link.items
			)
			is RoutineLink.Exercise -> RecordSaver.saveExerciseRecord(
				db,
				link.record.copy(
					id = 0L,
					startAt = doneAt - link.durationMinutes * 60_000L,
					endAt = doneAt,
					recordedAt = doneAt
				)
			)
		}
	}

	// 保存任务（新建或编辑，taskId = 0 即新建）：任务与提醒时刻同一事务落库，随后全量重排闹钟。
	// 时刻草稿带 id 的原位更新（保留当天的打卡状态），不带 id 的新建，不在草稿里的旧时刻删除。
	// 返回保存后的任务 id
	suspend fun saveTask(
		context: Context,
		taskId: Long,
		title: String,
		targetPackage: String?,
		slots: List<RoutineSlot>,
		link: RoutineLink
	): Long {
		val db = DailyControlDatabase.get(context)
		val storedLink = RoutineLink.encode(link)
		// 被移出草稿的旧时刻：事务里删除，事务后撤掉它们的闹钟与通知
		val keptIds = slots.map { it.id }.toSet()
		val removedIds = if (taskId == 0L) {
			emptyList()
		} else {
			db.routineDao().getSlotsOfTask(taskId).map { it.id }.filter { it !in keptIds }
		}

		val savedId = db.withTransaction {
			// 注意别写成「if (...) {...} else {...}.also { }」——那会把 .also 只绑到 else 分支上
			val currentId = if (taskId == 0L) {
				db.routineDao().insertTask(
					RoutineTask(
						title = title.trim(),
						targetPackage = targetPackage,
						linkKind = storedLink.kind,
						linkDietJson = storedLink.dietJson,
						linkExerciseJson = storedLink.exerciseJson,
						createdAt = System.currentTimeMillis()
					)
				)
			} else {
				// 名称、跳转应用、自动记录三项以本次编辑为准，其余列保持库里现值
				db.routineDao().getTask(taskId)?.let { existing ->
					db.routineDao().updateTask(
						existing.copy(
							title = title.trim(),
							targetPackage = targetPackage,
							linkKind = storedLink.kind,
							linkDietJson = storedLink.dietJson,
							linkExerciseJson = storedLink.exerciseJson
						)
					)
					// 自动记录的类型变了：已打卡时刻登记的「自动插入的记录」属于旧类型，取消打卡时不能再按新类型
					// 去删它——否则可能误删一条恰好同号的另一种记录。改为解除登记，那条旧记录留给用户自行处理
					if (existing.linkKind != storedLink.kind) {
						db.routineDao().getSlotsOfTask(taskId)
							.filter { it.lastLinkedRecordId != null }
							.forEach { slot ->
								db.routineDao().updateSlot(slot.copy(lastLinkedRecordId = null))
							}
					}
				}
				taskId
			}
			slots.forEach { draft ->
				if (draft.id == 0L) {
					db.routineDao().insertSlot(
						draft.copy(taskId = currentId, lastDoneAt = 0L, lastLinkedRecordId = null)
					)
				} else {
					// 以库里现值为底再改规则字段：打卡状态不会被编辑器打开时的旧快照覆盖
					db.routineDao().getSlotById(draft.id)?.let { stored ->
						db.routineDao().updateSlot(
							stored.copy(
								remindMode = draft.remindMode,
								remindMinute = draft.remindMinute,
								loopIntervalMinutes = draft.loopIntervalMinutes,
								loopEndMinute = draft.loopEndMinute
							)
						)
					}
				}
			}
			removedIds.forEach { db.routineDao().deleteSlotById(it) }
			currentId
		}

		removedIds.forEach { removedId ->
			ReminderScheduler.cancel(context, ReminderReason.routineSlotCode(removedId))
			Notifier.cancelRoutineNotification(context, removedId)
		}
		RoutinePlanner.rescheduleAll(context)
		return savedId
	}

	// 删除任务：先删任务（提醒时刻由外键级联删除），再逐个撤掉它们残留的闹钟与通知。
	// 打卡时自动记入的饮食/运动记录属于用户数据，不动
	suspend fun deleteTask(context: Context, task: RoutineTask, slots: List<RoutineSlot>) {
		val db = DailyControlDatabase.get(context)
		db.withTransaction {
			db.routineDao().deleteTask(task)
		}
		slots.forEach { slot ->
			ReminderScheduler.cancel(context, ReminderReason.routineSlotCode(slot.id))
			Notifier.cancelRoutineNotification(context, slot.id)
		}
	}
}
