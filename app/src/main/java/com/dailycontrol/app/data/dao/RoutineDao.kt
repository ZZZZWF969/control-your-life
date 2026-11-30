package com.dailycontrol.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineSlotWithTask
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.data.entity.RoutineTaskWithSlots
import kotlinx.coroutines.flow.Flow

// 每日固定任务的数据访问接口：任务表与提醒时刻表一并声明在这
@Dao
interface RoutineDao {

	@Query("SELECT COUNT(*) FROM routine_task")
	suspend fun countTasks(): Int

	// 全部任务及其提醒时刻；返回 Flow 使界面在数据变化时自动刷新
	@Transaction
	@Query("SELECT * FROM routine_task ORDER BY id ASC")
	fun observeTasksWithSlots(): Flow<List<RoutineTaskWithSlots>>

	@Transaction
	@Query("SELECT * FROM routine_task ORDER BY id ASC")
	suspend fun getTasksWithSlots(): List<RoutineTaskWithSlots>

	// 闹钟到点后按 id 反查时刻及其任务（requestCode 减去基址就是时刻 id）
	@Transaction
	@Query("SELECT * FROM routine_slot WHERE id = :slotId LIMIT 1")
	suspend fun getSlotWithTask(slotId: Long): RoutineSlotWithTask?

	@Query("SELECT * FROM routine_task WHERE id = :taskId LIMIT 1")
	suspend fun getTask(taskId: Long): RoutineTask?

	@Query("SELECT * FROM routine_slot WHERE id = :slotId LIMIT 1")
	suspend fun getSlotById(slotId: Long): RoutineSlot?

	// 设置页编辑器载入某个任务及其时刻
	@Transaction
	@Query("SELECT * FROM routine_task WHERE id = :taskId LIMIT 1")
	suspend fun getTaskWithSlots(taskId: Long): RoutineTaskWithSlots?

	@Query("SELECT * FROM routine_slot WHERE taskId = :taskId ORDER BY remindMinute ASC, id ASC")
	suspend fun getSlotsOfTask(taskId: Long): List<RoutineSlot>

	@Insert
	suspend fun insertTask(task: RoutineTask): Long

	@Insert
	suspend fun insertSlot(slot: RoutineSlot): Long

	@Insert
	suspend fun insertSlots(slots: List<RoutineSlot>): List<Long>

	@Update
	suspend fun updateTask(task: RoutineTask)

	@Update
	suspend fun updateSlot(slot: RoutineSlot)

	// 删除任务时它的提醒时刻由外键级联删除
	@Delete
	suspend fun deleteTask(task: RoutineTask)

	@Query("DELETE FROM routine_slot WHERE id = :slotId")
	suspend fun deleteSlotById(slotId: Long)

	// ===== 备份支持：全表一次性读取与清空（清空必须先子表 routine_slot，见外键） =====

	@Query("SELECT * FROM routine_task")
	suspend fun getAllTasks(): List<RoutineTask>

	@Query("SELECT * FROM routine_slot")
	suspend fun getAllSlots(): List<RoutineSlot>

	@Insert
	suspend fun insertTasks(tasks: List<RoutineTask>)

	@Query("DELETE FROM routine_slot")
	suspend fun clearSlots()

	@Query("DELETE FROM routine_task")
	suspend fun clearTasks()
}
