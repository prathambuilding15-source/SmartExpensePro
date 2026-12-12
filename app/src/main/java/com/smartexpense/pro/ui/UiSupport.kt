package com.smartexpense.pro.ui

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smartexpense.pro.R
import com.smartexpense.pro.data.repo.DraftInvalidException
import com.smartexpense.pro.data.repo.InUseException
import com.smartexpense.pro.data.repo.NotLoggedInException
import com.smartexpense.pro.data.repo.PermissionDeniedException
import com.smartexpense.pro.data.repo.ValidationException
import com.smartexpense.pro.data.security.AttachmentTooLargeException
import com.smartexpense.pro.data.security.InvalidBackupException
import com.smartexpense.pro.data.security.WrongPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Raw(val text: String) : UiText

    fun resolve(context: Context): String = when (this) {
        is Res -> if (args.isEmpty()) context.getString(id) else context.getString(id, *args.toTypedArray())
        is Raw -> text
    }
}

data class UiMessage(val text: UiText, val isError: Boolean)

/** App-wide snackbar channel used by every ViewModel. */
@Singleton
class Messenger @Inject constructor() {
    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 16)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    fun info(@StringRes id: Int, vararg args: Any) { _messages.tryEmit(UiMessage(UiText.Res(id, args.toList()), false)) }
    fun error(t: Throwable) { _messages.tryEmit(UiMessage(ErrorMapper.map(t), true)) }
    fun error(@StringRes id: Int) { _messages.tryEmit(UiMessage(UiText.Res(id), true)) }
}

object ErrorMapper {
    fun map(t: Throwable): UiText = when (t) {
        is PermissionDeniedException -> UiText.Res(R.string.err_permission)
        is NotLoggedInException -> UiText.Res(R.string.err_session)
        is ValidationException -> if (t.resId != 0) UiText.Res(t.resId) else UiText.Raw(t.message ?: "")
        is DraftInvalidException -> UiText.Res(R.string.err_fix_fields)
        is WrongPasswordException -> UiText.Res(R.string.err_wrong_password)
        is InvalidBackupException -> UiText.Res(R.string.err_invalid_backup)
        is AttachmentTooLargeException -> UiText.Res(R.string.err_attachment_large)
        is InUseException -> UiText.Res(R.string.err_in_use)
        is SQLiteException -> UiText.Res(R.string.err_database)
        is IOException -> UiText.Res(R.string.err_storage)
        is SecurityException -> UiText.Res(R.string.err_permission)
        else -> UiText.Res(R.string.err_generic)
    }
}

abstract class BaseViewModel(protected val messenger: Messenger) : ViewModel() {
    /** Launches work that reports failures to the user instead of crashing. */
    protected fun launchSafe(onError: (Throwable) -> Unit = {}, block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w("SmartExpense", "Operation failed: ${t.javaClass.simpleName}")
            onError(t)
            if (t !is DraftInvalidException) messenger.error(t)
        }
    }
}
