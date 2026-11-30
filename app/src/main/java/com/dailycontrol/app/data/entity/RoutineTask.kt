package com.dailycontrol.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// 每日固定任务表（0.5.0）：一行 = 一件每天要做的事（背单词 / 吃营养保健品 / 拉伸…）
// 提醒时刻在子表 routine_slot——一个任务可有多个时刻，每个时刻每天单独打卡
@Entity(tableName = "routine_task")
data class RoutineTask(
	@PrimaryKey(autoGenerate = true) val id: Long = 0,
	val title: String,             // 任务名，如「背单词」；也用于拼状态与通知文案（今天还没{title} / 该{title}啦）
	val targetPackage: String?,    // 可跳转的应用包名；null = 不跳转
	val linkKind: String,          // 打卡时自动记录的类型：none / diet / exercise
	val linkDietJson: String?,     // 饮食记录模板 JSON（linkKind = diet 时非空）
	val linkExerciseJson: String?, // 运动记录模板 JSON（linkKind = exercise 时非空）
	val createdAt: Long            // 创建时间，epoch 毫秒
) {
	companion object {
		const val LINK_NONE = "none"
		const val LINK_DIET = "diet"
		const val LINK_EXERCISE = "exercise"
	}
}
