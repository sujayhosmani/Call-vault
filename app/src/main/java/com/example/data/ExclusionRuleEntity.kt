package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exclusion_rules")
data class ExclusionRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val phoneNumber: String,
    val normalizedNumber: String,
    val displayName: String = "",
    val mode: String = RuleMode.EXCLUDE.name,
    val createdAt: Long = System.currentTimeMillis()
) {
    val parsedMode: RuleMode
        get() = runCatching { RuleMode.valueOf(mode) }.getOrDefault(RuleMode.EXCLUDE)
}
