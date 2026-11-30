package com.dailycontrol.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dailycontrol.app.data.dao.AiReportDao
import com.dailycontrol.app.data.dao.DietRecordDao
import com.dailycontrol.app.data.dao.ExerciseRecordDao
import com.dailycontrol.app.data.dao.NutrientItemDao
import com.dailycontrol.app.data.dao.RoutineDao
import com.dailycontrol.app.data.dao.TodoTaskDao
import com.dailycontrol.app.data.entity.AiReport
import com.dailycontrol.app.data.entity.DietRecord
import com.dailycontrol.app.data.entity.ExerciseRecord
import com.dailycontrol.app.data.entity.NutrientItem
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.data.entity.TodoTask

// Room 数据库：饮食记录（含营养素明细子表）、运动记录、待办任务、AI 报告、每日固定任务（含提醒时刻子表），
// 后续阶段在此追加新表并递增 version
@Database(
	entities = [
		DietRecord::class,
		ExerciseRecord::class,
		NutrientItem::class,
		TodoTask::class,
		AiReport::class,
		RoutineTask::class,
		RoutineSlot::class
	],
	version = 8,
	exportSchema = true
)
abstract class DailyControlDatabase : RoomDatabase() {

	abstract fun dietRecordDao(): DietRecordDao

	abstract fun exerciseRecordDao(): ExerciseRecordDao

	abstract fun nutrientItemDao(): NutrientItemDao

	abstract fun todoTaskDao(): TodoTaskDao

	abstract fun aiReportDao(): AiReportDao

	abstract fun routineDao(): RoutineDao

	companion object {
		// 1→2：饮食记录新增「重量/容量」与「营养素明细」两列（零食与营养品需要）
		private val MIGRATION_1_2 = object : Migration(1, 2) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL("ALTER TABLE diet_record ADD COLUMN weightText TEXT")
				db.execSQL("ALTER TABLE diet_record ADD COLUMN nutrientText TEXT")
			}
		}

		// 2→3：新增营养素明细子表（结构与 Room 期望的建表语句严格一致，含外键级联与索引）
		private val MIGRATION_2_3 = object : Migration(2, 3) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL(
					"CREATE TABLE IF NOT EXISTS `nutrient_item` (" +
						"`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
						"`dietRecordId` INTEGER NOT NULL, " +
						"`name` TEXT NOT NULL, " +
						"`amountText` TEXT NOT NULL, " +
						"FOREIGN KEY(`dietRecordId`) REFERENCES `diet_record`(`id`) " +
						"ON UPDATE NO ACTION ON DELETE CASCADE )"
				)
				db.execSQL("CREATE INDEX IF NOT EXISTS `index_nutrient_item_dietRecordId` ON `nutrient_item` (`dietRecordId`)")
			}
		}

		// 3→4：新增待办任务表（晚间规划与当日加记）
		private val MIGRATION_3_4 = object : Migration(3, 4) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL(
					"CREATE TABLE IF NOT EXISTS `todo_task` (" +
						"`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
						"`taskDateEpochDay` INTEGER NOT NULL, " +
						"`title` TEXT NOT NULL, " +
						"`startAtMillis` INTEGER, " +
						"`remindAheadMinutes` INTEGER NOT NULL, " +
						"`done` INTEGER NOT NULL, " +
						"`createdAt` INTEGER NOT NULL)"
				)
			}
		}

		// 4→5：新增 AI 报告表（第四阶段），归属日唯一索引与实体声明严格一致
		private val MIGRATION_4_5 = object : Migration(4, 5) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL(
					"CREATE TABLE IF NOT EXISTS `ai_report` (" +
						"`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
						"`reportDateEpochDay` INTEGER NOT NULL, " +
						"`kind` TEXT NOT NULL, " +
						"`generatedAt` INTEGER NOT NULL, " +
						"`summary` TEXT NOT NULL, " +
						"`dietAnalysis` TEXT NOT NULL, " +
						"`exerciseAnalysis` TEXT NOT NULL, " +
						"`suggestionsJson` TEXT NOT NULL, " +
						"`questionsJson` TEXT NOT NULL, " +
						"`parseOk` INTEGER NOT NULL, " +
						"`rawResponse` TEXT NOT NULL, " +
						"`sentPayload` TEXT NOT NULL)"
				)
				db.execSQL(
					"CREATE UNIQUE INDEX IF NOT EXISTS `index_ai_report_reportDateEpochDay` " +
						"ON `ai_report` (`reportDateEpochDay`)"
				)
			}
		}

		// 5→6：AI 报告表加追问答案列（0.4.1 追问机制）；默认空数组与实体 @ColumnInfo 一致
		private val MIGRATION_5_6 = object : Migration(5, 6) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL("ALTER TABLE ai_report ADD COLUMN answersJson TEXT NOT NULL DEFAULT '[]'")
			}
		}

		// 6→7：饮食记录新增「是否包装」标记（0.5.0：正餐也能按净含量记包装食品）。
		// NOT NULL 的新列必须带默认值，与实体 @ColumnInfo(defaultValue = "0") 严格一致；
		// 回填：旧版只有零食/营养品能填重量，其中填了重量或容量的零食记为包装（有据可依），其余保持非包装
		private val MIGRATION_6_7 = object : Migration(6, 7) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL("ALTER TABLE diet_record ADD COLUMN isPackaged INTEGER NOT NULL DEFAULT 0")
				db.execSQL(
					"UPDATE diet_record SET isPackaged = 1 " +
						"WHERE mealType = 'snack' AND weightText IS NOT NULL AND TRIM(weightText) <> ''"
				)
			}
		}

		// 7→8：新增每日固定任务两表（0.5.0）。建表 SQL 与 Room 导出的 8.json 逐字一致
		//（含外键级联与索引），否则运行时校验失败
		private val MIGRATION_7_8 = object : Migration(7, 8) {
			override fun migrate(db: SupportSQLiteDatabase) {
				db.execSQL(
					"CREATE TABLE IF NOT EXISTS `routine_task` (" +
						"`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
						"`title` TEXT NOT NULL, " +
						"`targetPackage` TEXT, " +
						"`linkKind` TEXT NOT NULL, " +
						"`linkDietJson` TEXT, " +
						"`linkExerciseJson` TEXT, " +
						"`createdAt` INTEGER NOT NULL)"
				)
				db.execSQL(
					"CREATE TABLE IF NOT EXISTS `routine_slot` (" +
						"`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
						"`taskId` INTEGER NOT NULL, " +
						"`remindMode` TEXT NOT NULL, " +
						"`remindMinute` INTEGER NOT NULL, " +
						"`loopIntervalMinutes` INTEGER NOT NULL, " +
						"`loopEndMinute` INTEGER NOT NULL, " +
						"`lastDoneAt` INTEGER NOT NULL, " +
						"`lastLinkedRecordId` INTEGER, " +
						"FOREIGN KEY(`taskId`) REFERENCES `routine_task`(`id`) " +
						"ON UPDATE NO ACTION ON DELETE CASCADE )"
				)
				db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_slot_taskId` ON `routine_slot` (`taskId`)")
			}
		}

		// 单例入口：全应用共享同一个数据库连接，避免重复打开的开销与竞争
		@Volatile
		private var instance: DailyControlDatabase? = null

		fun get(context: Context): DailyControlDatabase {
			return instance ?: synchronized(this) {
				instance ?: Room.databaseBuilder(
					context.applicationContext,
					DailyControlDatabase::class.java,
					"daily_control.db"
				).addMigrations(
					MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
					MIGRATION_7_8
				).build().also { instance = it }
			}
		}
	}
}
