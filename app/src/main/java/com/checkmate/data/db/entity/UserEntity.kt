package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A local account on this phone (AUTH-1). Passwords are never stored: only a
 * PBKDF2 hash and its per-user salt (see PasswordHasher).
 */
@Entity(
    tableName = "users",
    indices = [
        Index(value = ["username"], unique = true),
        Index(value = ["email"], unique = true),
    ],
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "first_name") val firstName: String,
    @ColumnInfo(name = "last_name") val lastName: String,
    /** Case-insensitive unique: "Bianca.S" and "bianca.s" are the same username. */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val username: String,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val email: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(name = "password_salt") val passwordSalt: String,
    /** Revolut username without '@'. Optional: null when not set. */
    val revtag: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
) {
    val fullName: String get() = "$firstName $lastName".trim()
}
