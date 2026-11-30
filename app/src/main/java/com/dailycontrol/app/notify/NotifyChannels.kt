package com.dailycontrol.app.notify

// 通知渠道 ID 的集中定义：发送方与注册方共用一处，避免手写字符串不一致
object NotifyChannels {
	const val GENERAL_ID = "channel_general"
	const val MEAL_ID = "channel_meal"
	// 每日固定任务提醒渠道。ID 沿用旧背单词渠道的 "channel_word"——渠道 ID 不变，用户在系统设置里
	// 为它开过的悬浮/锁屏开关才会保留；显示名自 0.5.0 起改为「每日任务」（启动时用同一 ID 重新注册即可改名。
	// 注意能改的只有名称/描述/重要性，声音与震动行为创建后不可改——那条规则见下方 WAKE_ID）
	const val ROUTINE_ID = "channel_word"
	const val PLAN_ID = "channel_plan"
	const val TODO_ID = "channel_todo"

	// 起床渠道 v2：纯强震动、无声音（用户偏好，2026-10-17）。
	// 换 ID 的原因：渠道的声音/震动行为创建后不可修改，旧渠道（带闹钟音量铃声）只能弃用
	const val WAKE_ID = "channel_wake_v2"

	// AI 报告渠道：DEFAULT 级无声（凌晨 4:00 生成，不该响铃叫醒用户）
	const val AI_ID = "channel_ai"
}
