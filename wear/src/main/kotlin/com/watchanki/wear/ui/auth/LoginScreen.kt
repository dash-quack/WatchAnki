package com.watchanki.wear.ui.auth

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.watchanki.wear.data.companion.AuthTransferBus
import com.watchanki.wear.data.standalone.StandaloneAnkiRepository
import com.watchanki.wear.ui.components.WatchAnkiIcons
import com.watchanki.wear.ui.theme.WatchAnkiColors
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    standaloneRepository: StandaloneAnkiRepository,
    onLoginSuccess: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val horizontalPadding = remember(
        configuration.isScreenRound,
        configuration.screenWidthDp,
        configuration.screenHeightDp,
    ) {
        if (configuration.isScreenRound) {
            (minOf(configuration.screenWidthDp, configuration.screenHeightDp) * 0.11f).dp
        } else {
            12.dp
        }
    }
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var useCustomServer by remember { mutableStateOf(false) }
    var customServerUrl by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submitLogin(user: String, pass: String, endpoint: String?) {
        if (user.isBlank() || pass.isBlank()) {
            errorMessage = "Enter email and password"
            return
        }
        isBusy = true
        errorMessage = null
        scope.launch {
            standaloneRepository.login(user, pass, endpoint)
                .onSuccess {
                    AuthTransferBus.consume()
                    standaloneRepository.triggerSyncInBackground()
                    isBusy = false
                    onLoginSuccess()
                }
                .onFailure { err ->
                    isBusy = false
                    errorMessage = err.message ?: "Sign-in failed"
                }
        }
    }

    // Automatically accept credentials pushed from the Android phone companion app.
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        AuthTransferBus.incoming.collect { payload ->
            username = payload.username
            password = payload.password
            if (!payload.customSyncUrl.isNullOrBlank()) {
                useCustomServer = true
                customServerUrl = payload.customSyncUrl.orEmpty()
            }
            submitLogin(payload.username, payload.password, payload.customSyncUrl)
        }
    }

    ScreenScaffold(scrollState = scrollState) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(WatchAnkiColors.SurfaceCanvas)
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = scrollState),
                    focusRequester = focusRequester,
                )
                .focusRequester(focusRequester)
                .focusable()
                .verticalScroll(scrollState)
                .padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 28.dp,
                    bottom = 36.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ListHeader {
                Text(
                    text = "AnkiWeb Sign-In",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = WatchAnkiColors.TextPrimary,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(WatchAnkiColors.AccentPrimary.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = WatchAnkiIcons.PhoneAndroid,
                    contentDescription = null,
                    tint = WatchAnkiColors.AccentPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Waiting for Phone Companion…\nOr type below.",
                    fontSize = 9.5.sp,
                    color = WatchAnkiColors.TextFurigana,
                    textAlign = TextAlign.Center,
                )
            }

            WatchInputField(
                value = username,
                placeholder = "Email",
                onValueChange = { username = it },
                keyboardType = KeyboardType.Email,
            )

            WatchInputField(
                value = password,
                placeholder = "Password",
                onValueChange = { password = it },
                isPassword = true,
                keyboardType = KeyboardType.Password,
            )

            SwitchButton(
                checked = useCustomServer,
                onCheckedChange = { useCustomServer = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Custom Sync Server", fontSize = 11.sp) },
            )

            if (useCustomServer) {
                WatchInputField(
                    value = customServerUrl,
                    placeholder = "https://sync.example.com/",
                    onValueChange = { customServerUrl = it },
                    keyboardType = KeyboardType.Uri,
                )
            }

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    fontSize = 10.sp,
                    color = WatchAnkiColors.SemanticAgain,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Button(
                onClick = {
                    submitLogin(
                        username,
                        password,
                        if (useCustomServer) customServerUrl else null,
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WatchAnkiColors.AccentPrimary,
                    contentColor = WatchAnkiColors.SurfaceCanvas,
                ),
                label = {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    } else {
                        Text(
                            text = "Sign In & Sync",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
            )
        }
    }
}

private class EditTextSyncState {
    var isSyncingFromCompose: Boolean = false
    var editText: EditText? = null
}

@Composable
private fun WatchInputField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val syncState = remember { EditTextSyncState() }
    val interactionSource = remember { MutableInteractionSource() }

    val textColorArgb = remember { WatchAnkiColors.TextPrimary.toArgb() }
    val hintColorArgb = remember { WatchAnkiColors.TextFurigana.copy(alpha = 0.55f).toArgb() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WatchAnkiColors.SurfaceCard)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                val editText = syncState.editText ?: return@clickable
                editText.requestFocus()
                editText.setSelection(editText.text?.length ?: 0)
                val imm = editText.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
            }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = placeholder,
            fontSize = 9.sp,
            color = WatchAnkiColors.TextFurigana,
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context ->
                EditText(context).apply {
                    background = null
                    setTextColor(textColorArgb)
                    setHintTextColor(hintColorArgb)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    isSingleLine = true
                    maxLines = 1
                    setHorizontallyScrolling(true)
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 4, 0, 4)
                    hint = placeholder
                    imeOptions = EditorInfo.IME_ACTION_DONE
                    inputType = when {
                        isPassword -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                        keyboardType == KeyboardType.Email ->
                            InputType.TYPE_CLASS_TEXT or
                                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or
                                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                        keyboardType == KeyboardType.Uri ->
                            InputType.TYPE_CLASS_TEXT or
                                InputType.TYPE_TEXT_VARIATION_URI or
                                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                        else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    }
                    if (isPassword) {
                        transformationMethod = PasswordTransformationMethod.getInstance()
                    }
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            if (!syncState.isSyncingFromCompose) {
                                latestOnValueChange(s?.toString().orEmpty())
                            }
                        }
                    })
                    setOnEditorActionListener { view, actionId, _ ->
                        if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                            view.clearFocus()
                            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            imm?.hideSoftInputFromWindow(view.windowToken, 0)
                            true
                        } else {
                            false
                        }
                    }
                    syncState.editText = this
                }
            },
            update = { editText ->
                syncState.editText = editText
                if (editText.hint?.toString() != placeholder) {
                    editText.hint = placeholder
                }
                if (editText.text?.toString() != value) {
                    syncState.isSyncingFromCompose = true
                    try {
                        editText.setText(value)
                        editText.setSelection(value.length)
                    } finally {
                        syncState.isSyncingFromCompose = false
                    }
                }
            },
        )
    }
}
