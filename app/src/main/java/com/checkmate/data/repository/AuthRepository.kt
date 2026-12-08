package com.checkmate.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.db.dao.SettingsDao
import com.checkmate.data.db.dao.UserDao
import com.checkmate.data.db.entity.UserEntity
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.session.Session
import com.checkmate.data.session.requireUserId
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.domain.auth.AccountField
import com.checkmate.domain.auth.AccountForm
import com.checkmate.domain.auth.AccountValidator
import com.checkmate.domain.auth.PasswordHasher
import com.checkmate.util.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import com.checkmate.text.UiText
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AccountResult {
    data object Success : AccountResult
    data class Invalid(val errors: Map<AccountField, UiText>) : AccountResult
}

sealed interface PasswordChangeResult {
    data object Success : PasswordChangeResult
    data object WrongCurrentPassword : PasswordChangeResult
    data class InvalidNewPassword(val message: UiText) : PasswordChangeResult
}

/**
 * Local accounts (Epic A): register, sign in/out, edit profile, change password, delete.
 * Accounts live only in this phone's Room database.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val db: CheckMateDatabase,
    private val users: UserDao,
    private val settings: SettingsDao,
    private val session: Session,
    private val clock: Clock,
) {
    /** The signed-in user, or null when signed out (or the account was deleted). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUser: Flow<UserEntity?> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(null) else users.observeById(id)
    }

    suspend fun register(form: AccountForm): AccountResult {
        val errors = AccountValidator.validateRegistration(form).toMutableMap()
        val username = AccountValidator.normalizeUsername(form.username)
        val email = AccountValidator.normalizeEmail(form.email)
        if (AccountField.USERNAME !in errors && users.usernameTaken(username)) {
            errors[AccountField.USERNAME] = AccountValidator.USERNAME_TAKEN
        }
        if (AccountField.EMAIL !in errors && users.emailTaken(email)) {
            errors[AccountField.EMAIL] = AccountValidator.EMAIL_TAKEN
        }
        if (errors.isNotEmpty()) return AccountResult.Invalid(errors)

        val hashed = withContext(Dispatchers.Default) { PasswordHasher.hash(form.password) }
        val newId = try {
            db.withTransaction {
                val isFirstAccount = users.count() == 0
                val id = users.insert(
                    UserEntity(
                        firstName = AccountValidator.normalizeName(form.firstName),
                        lastName = AccountValidator.normalizeName(form.lastName),
                        username = username,
                        email = email,
                        passwordHash = hashed.hash,
                        passwordSalt = hashed.salt,
                        revtag = normalizeRevtag(form.revtag),
                        createdAt = clock.now(),
                    ),
                )
                // Checks, friends and settings made before accounts existed belong to the first account.
                var hasSettings = false
                if (isFirstAccount) {
                    users.claimReceipts(id)
                    users.claimContacts(id)
                    hasSettings = users.claimSettings(id) > 0
                }
                if (!hasSettings) settings.insert(UserSettingsEntity(userId = id))
                id
            }
        } catch (e: SQLiteConstraintException) {
            // Someone took the username/email between the check and the insert.
            return AccountResult.Invalid(uniquenessErrors(username, email))
        }
        session.signIn(newId)
        return AccountResult.Success
    }

    /** @return true when signed in. One generic failure: never says which part was wrong. */
    suspend fun signIn(identifier: String, password: String): Boolean {
        val user = users.findByLogin(identifier.trim())
        val ok = withContext(Dispatchers.Default) {
            if (user == null) {
                // Same work as a real check, so timing doesn't reveal whether the account exists.
                PasswordHasher.verify(password, DUMMY.hash, DUMMY.salt)
                false
            } else {
                PasswordHasher.verify(password, user.passwordHash, user.passwordSalt)
            }
        }
        if (ok && user != null) session.signIn(user.id)
        return ok
    }

    suspend fun signOut() = session.signOut()

    /** Edit profile: names, username, email, Revtag (password is changed separately). */
    suspend fun updateProfile(form: AccountForm): AccountResult {
        val userId = session.requireUserId()
        val current = users.getById(userId) ?: return AccountResult.Invalid(emptyMap())
        val errors = AccountValidator.validateProfile(form).toMutableMap()
        val username = AccountValidator.normalizeUsername(form.username)
        val email = AccountValidator.normalizeEmail(form.email)
        if (AccountField.USERNAME !in errors && users.usernameTaken(username, exceptId = userId)) {
            errors[AccountField.USERNAME] = AccountValidator.USERNAME_TAKEN
        }
        if (AccountField.EMAIL !in errors && users.emailTaken(email, exceptId = userId)) {
            errors[AccountField.EMAIL] = AccountValidator.EMAIL_TAKEN
        }
        if (errors.isNotEmpty()) return AccountResult.Invalid(errors)
        return try {
            users.update(
                current.copy(
                    firstName = AccountValidator.normalizeName(form.firstName),
                    lastName = AccountValidator.normalizeName(form.lastName),
                    username = username,
                    email = email,
                    revtag = normalizeRevtag(form.revtag),
                ),
            )
            AccountResult.Success
        } catch (e: SQLiteConstraintException) {
            AccountResult.Invalid(uniquenessErrors(username, email, exceptId = userId))
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): PasswordChangeResult {
        val user = users.getById(session.requireUserId()) ?: return PasswordChangeResult.WrongCurrentPassword
        val currentOk = withContext(Dispatchers.Default) {
            PasswordHasher.verify(currentPassword, user.passwordHash, user.passwordSalt)
        }
        if (!currentOk) return PasswordChangeResult.WrongCurrentPassword
        AccountValidator.passwordError(newPassword)?.let { return PasswordChangeResult.InvalidNewPassword(it) }
        val hashed = withContext(Dispatchers.Default) { PasswordHasher.hash(newPassword) }
        users.update(user.copy(passwordHash = hashed.hash, passwordSalt = hashed.salt))
        return PasswordChangeResult.Success
    }

    /**
     * Deletes the signed-in account (AUTH-5). Cascades remove its checks, friends and
     * settings; bill photos are deleted from storage. @return false for a wrong password.
     */
    suspend fun deleteAccount(password: String): Boolean {
        val userId = session.requireUserId()
        val user = users.getById(userId) ?: return false
        val ok = withContext(Dispatchers.Default) { PasswordHasher.verify(password, user.passwordHash, user.passwordSalt) }
        if (!ok) return false
        val photos = users.imagePaths(userId)
        users.delete(userId)
        withContext(Dispatchers.IO) { photos.forEach { File(it).delete() } }
        session.signOut()
        return true
    }

    private suspend fun uniquenessErrors(username: String, email: String, exceptId: Long = 0) = buildMap<AccountField, UiText> {
        if (users.usernameTaken(username, exceptId)) put(AccountField.USERNAME, AccountValidator.USERNAME_TAKEN)
        if (users.emailTaken(email, exceptId)) put(AccountField.EMAIL, AccountValidator.EMAIL_TAKEN)
    }

    private fun normalizeRevtag(input: String): String? =
        RevolutLinkBuilder.normalizeRevtag(input).ifEmpty { null }

    private companion object {
        /** Hashed once, used to spend the same time when the account doesn't exist. */
        val DUMMY by lazy { PasswordHasher.hash("not-a-real-password-1") }
    }
}
