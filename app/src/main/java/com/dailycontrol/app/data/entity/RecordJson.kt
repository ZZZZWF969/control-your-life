package com.dailycontrol.app.data.entity

import org.json.JSONArray
import org.json.JSONObject

// 实体 ↔ JSON 的字段映射（独立顶层函数，实体类保持干净）。
// 0.5.0 从 BackupManager 原样搬到这里：备份文件与「固定任务打卡时自动记录」的模板共用同一份字段清单，
// 将来给记录加字段时只改这一处。放在数据层是因为两者都要用它，而备份层在数据层之上

// 饮食记录（含营养素明细行）→ JSON 对象：{"record": {...}, "items": [...]}。
// 备份文件里两项分开放（dietRecords / nutrientItems），这个整包形式供记录模板使用
internal fun dietWithItemsToJson(record: DietRecord, items: List<NutrientItem>): JSONObject {
	return JSONObject()
		.put("record", dietToJson(record))
		.put("items", JSONArray(items.map { nutrientToJson(it) }))
}

internal fun dietWithItemsFromJson(obj: JSONObject): Pair<DietRecord, List<NutrientItem>> {
	val record = dietFromJson(obj.getJSONObject("record"))
	val items = obj.optJSONArray("items")?.let { array ->
		List(array.length()) { index -> nutrientFromJson(array.getJSONObject(index)) }
	} ?: emptyList()
	return record to items
}

internal fun dietToJson(record: DietRecord): JSONObject {
	return JSONObject()
		.put("id", record.id)
		.put("mealType", record.mealType)
		.put("foodText", record.foodText)
		.put("portionText", record.portionText)
		.put("eatenAt", record.eatenAt)
		.put("recordedAt", record.recordedAt)
		.put("weightText", record.weightText ?: JSONObject.NULL)
		.put("nutrientText", record.nutrientText ?: JSONObject.NULL)
		.put("isPackaged", record.isPackaged)
}

internal fun dietFromJson(obj: JSONObject): DietRecord {
	val mealType = obj.optString("mealType", "snack")
	val weightText = if (obj.isNull("weightText")) null else obj.optString("weightText")
	return DietRecord(
		id = obj.optLong("id", 0L),
		mealType = mealType,
		foodText = obj.optString("foodText", ""),
		portionText = obj.optString("portionText", ""),
		eatenAt = obj.optLong("eatenAt", 0L),
		recordedAt = obj.optLong("recordedAt", 0L),
		weightText = weightText,
		nutrientText = if (obj.isNull("nutrientText")) null else obj.optString("nutrientText"),
		// 0.5.0 之前的备份没有该字段：按 v6→v7 迁移的同一条规则推断——填了重量或容量的零食记为包装
		isPackaged = if (obj.has("isPackaged")) {
			obj.optBoolean("isPackaged", false)
		} else {
			mealType == MealType.SNACK.storageName && !weightText.isNullOrBlank()
		}
	)
}

internal fun nutrientToJson(item: NutrientItem): JSONObject {
	return JSONObject()
		.put("id", item.id)
		.put("dietRecordId", item.dietRecordId)
		.put("name", item.name)
		.put("amountText", item.amountText)
}

internal fun nutrientFromJson(obj: JSONObject): NutrientItem {
	return NutrientItem(
		id = obj.optLong("id", 0L),
		dietRecordId = obj.optLong("dietRecordId", 0L),
		name = obj.optString("name", ""),
		amountText = obj.optString("amountText", "")
	)
}

internal fun exerciseToJson(record: ExerciseRecord): JSONObject {
	return JSONObject()
		.put("id", record.id)
		.put("typeText", record.typeText)
		.put("intensityText", record.intensityText)
		.put("totalText", record.totalText)
		.put("startAt", record.startAt)
		.put("endAt", record.endAt)
		.put("recordedAt", record.recordedAt)
}

internal fun exerciseFromJson(obj: JSONObject): ExerciseRecord {
	return ExerciseRecord(
		id = obj.optLong("id", 0L),
		typeText = obj.optString("typeText", ""),
		intensityText = obj.optString("intensityText", ""),
		totalText = obj.optString("totalText", ""),
		startAt = obj.optLong("startAt", 0L),
		endAt = obj.optLong("endAt", 0L),
		recordedAt = obj.optLong("recordedAt", 0L)
	)
}

internal fun todoToJson(task: TodoTask): JSONObject {
	return JSONObject()
		.put("id", task.id)
		.put("taskDateEpochDay", task.taskDateEpochDay)
		.put("title", task.title)
		.put("startAtMillis", task.startAtMillis ?: JSONObject.NULL)
		.put("remindAheadMinutes", task.remindAheadMinutes)
		.put("done", task.done)
		.put("createdAt", task.createdAt)
}

internal fun todoFromJson(obj: JSONObject): TodoTask {
	return TodoTask(
		id = obj.optLong("id", 0L),
		taskDateEpochDay = obj.optLong("taskDateEpochDay", 0L),
		title = obj.optString("title", ""),
		startAtMillis = if (obj.isNull("startAtMillis")) null else obj.optLong("startAtMillis", 0L),
		remindAheadMinutes = obj.optInt("remindAheadMinutes", 15),
		done = obj.optBoolean("done", false),
		createdAt = obj.optLong("createdAt", 0L)
	)
}
