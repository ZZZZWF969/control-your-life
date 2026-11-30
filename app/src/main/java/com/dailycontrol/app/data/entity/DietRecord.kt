package com.dailycontrol.app.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

// 饮食记录表：一餐正餐或一次零食/营养品摄入占一行
@Entity(tableName = "diet_record")
data class DietRecord(
	@PrimaryKey(autoGenerate = true) val id: Long = 0,
	val mealType: String,    // 餐别：breakfast / lunch / dinner / snack / supplement
	val foodText: String,    // 食材内容（营养品则为品名），自由文本
	val portionText: String, // 饭量的粗略估计：少/适中/多，非包装食品使用（包装食品与营养品为空串）
	val eatenAt: Long,       // 进食时间，epoch 毫秒
	val recordedAt: Long,    // 录入时间，epoch 毫秒
	val weightText: String? = null,  // 包装食品的净含量或营养品的重量/容量，如“30g”“250ml”
	val nutrientText: String? = null, // 营养品的营养素明细自由文本，如“维生素D3 800IU；钙 300mg”
	// 是否包装食品（正餐与零食通用）：包装按净含量记，非包装按饭量记；营养品不参与该标记。
	// 它也是将来 NRV 营养成分表（挂在饮食记录下的子表）的挂点，届时不必再改本表结构。
	// defaultValue 与 v6→v7 迁移的 ADD COLUMN ... DEFAULT 0 必须一致，否则 Room 校验会判定迁移不完整
	@ColumnInfo(defaultValue = "0") val isPackaged: Boolean = false
)
