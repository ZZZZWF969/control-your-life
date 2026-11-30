package com.dailycontrol.app.data.entity

import org.json.JSONException
import org.json.JSONObject

// 「打卡时自动记录」的模板（0.5.0）：固定任务完成后自动插入的那条记录的内容。
// 持久化在 routine_task 的三列：linkKind（none / diet / exercise）+ linkDietJson / linkExerciseJson。
// 模板只存「记录什么」，不存时间——时间在打卡那一刻才定（饮食 = 点按时刻；运动 = 结束取点按时刻、开始往前推时长）
sealed class RoutineLink {

	// 不自动记录
	object None : RoutineLink()

	// 饮食：记录内容（餐别、名称、是否包装、净含量/饭量）+ 营养成分行
	data class Diet(val record: DietRecord, val items: List<NutrientItem>) : RoutineLink()

	// 运动：类型、强度、总量与时长（时长 = record.endAt − record.startAt，模板里 startAt 恒为 0）
	data class Exercise(val record: ExerciseRecord, val durationMinutes: Int) : RoutineLink()

	// 存库用的三列值
	data class Stored(val kind: String, val dietJson: String?, val exerciseJson: String?)

	companion object {

		// 模板 → 三列。空模板对应 (none, null, null)
		fun encode(link: RoutineLink): Stored {
			return when (link) {
				is None -> Stored(RoutineTask.LINK_NONE, null, null)
				is Diet -> Stored(
					RoutineTask.LINK_DIET,
					dietWithItemsToJson(link.record, link.items).toString(),
					null
				)
				is Exercise -> Stored(
					RoutineTask.LINK_EXERCISE,
					null,
					// 时长编码进记录的起止时间差，复用运动的 JSON 映射
					exerciseToJson(
						link.record.copy(startAt = 0L, endAt = link.durationMinutes * 60_000L)
					).toString()
				)
			}
		}

		// 三列 → 模板。内容缺失或损坏时降级为「不记录」：打卡不该因为一条坏模板而失败
		fun decode(linkKind: String, dietJson: String?, exerciseJson: String?): RoutineLink {
			return try {
				when (linkKind) {
					RoutineTask.LINK_DIET -> dietJson?.takeIf { it.isNotBlank() }?.let {
						val (record, items) = dietWithItemsFromJson(JSONObject(it))
						// 名称空白的饮食模板没有意义，按未设置处理
						if (record.foodText.isBlank()) None else Diet(record, items)
					} ?: None

					RoutineTask.LINK_EXERCISE -> exerciseJson?.takeIf { it.isNotBlank() }?.let {
						val record = exerciseFromJson(JSONObject(it))
						if (record.typeText.isBlank()) None else Exercise(record, durationOf(record))
					} ?: None

					else -> None
				}
			} catch (e: JSONException) {
				None
			}
		}

		private fun durationOf(record: ExerciseRecord): Int {
			return ((record.endAt - record.startAt) / 60_000L).toInt().coerceAtLeast(1)
		}
	}
}
