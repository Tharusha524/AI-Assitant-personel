package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Amounts are minor units (Long); dates are epoch days; moments are epoch ms (UTC); enums by name. */
@Entity(tableName = "money_categories", indices = [Index("type")])
data class MoneyCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    @ColumnInfo(name = "monthly_budget") val monthlyBudget: Long? = null,
    val position: Int = 0,
)

/** Deleting a category keeps its entries; they just lose the category. */
@Entity(
    tableName = "money_entries",
    foreignKeys = [ForeignKey(entity = MoneyCategoryEntity::class, parentColumns = ["id"], childColumns = ["category_id"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("category_id"), Index("date")],
)
data class MoneyEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val amount: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    val note: String = "",
    val date: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Long,
    val deadline: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Deleting a goal deletes its deposits. A negative amount is a withdrawal. */
@Entity(
    tableName = "savings_deposits",
    foreignKeys = [ForeignKey(entity = SavingsGoalEntity::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goal_id")],
)
data class SavingsDepositEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "goal_id") val goalId: Long,
    val amount: Long,
    val date: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** A goal with the sum of its deposits, read in one query. */
data class SavingsGoalWithTotal(
    val id: Long,
    val name: String,
    val target: Long,
    val deadline: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    val saved: Long,
)
