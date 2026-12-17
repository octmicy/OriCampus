package cn.edu.xyc.campus.ui.screens

import android.content.Intent
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.border
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.xyc.campus.R
import cn.edu.xyc.campus.data.local.CredStore
import cn.edu.xyc.campus.data.remote.LoginResult
import cn.edu.xyc.campus.data.remote.PortalApi
import cn.edu.xyc.campus.data.remote.SessionStore
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    initialAccount: String = "",
    initialPassword: String = "",
    initialMessage: String = "",
    onLoginSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var studentId by rememberSaveable { mutableStateOf(initialAccount) }
    var password by rememberSaveable { mutableStateOf(initialPassword) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var rememberPwd by rememberSaveable { mutableStateOf(true) }
    var loading by rememberSaveable { mutableStateOf(false) }
    // 自动登录超时等场景传入的顶部提示（如"请连接校园网后再试"）
    var banner by rememberSaveable { mutableStateOf(initialMessage) }

    fun doLogin() {
        if (studentId.isBlank() || password.isBlank()) {
            Toast.makeText(context, "请输入学号和密码", Toast.LENGTH_SHORT).show()
            return
        }
        loading = true
        scope.launch {
            val msg = when (val r = PortalApi.login(studentId.trim(), password)) {
                is LoginResult.Success -> {
                    SessionStore.token = r.token
                    SessionStore.account = studentId.trim()
                    // 加密保存凭证，冷启动静默重登
                    if (rememberPwd) CredStore.save(studentId.trim(), password)
                    onLoginSuccess()
                    null
                }
                is LoginResult.Timeout ->
                    "登录超时。如果你现在正在使用流量，请连接校园网后再尝试登录。"
                is LoginResult.NeedSms ->
                    "该设备首次登录需短信验证（${r.message}）。请先用浏览器登录一次门户完成设备绑定后再试。"
                is LoginResult.Failure -> "登录失败[${r.code}] ${r.message}"
                is LoginResult.Error -> "网络异常: ${r.throwable.message}"
            }
            msg?.let {
                banner = it
                Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            }
            loading = false
        }
    }

    val palette = cn.edu.xyc.campus.ui.theme.rememberOrbitPalette()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom))),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))

            // IP 主视觉（与桌面图标同款贴纸，可被主题包 login_logo 覆盖）
            cn.edu.xyc.campus.ui.components.ThemeImage(
                key = "login_logo",
                resId = R.drawable.ic_launcher_foreground,
                modifier = Modifier.size(132.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "原点助手",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(
                "新余学院校园服务",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // 顶部提示条（自动登录超时等场景）
            if (banner.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    banner,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            Spacer(Modifier.height(32.dp))
            PortalField(
                label = "学号",
                value = studentId,
                onValueChange = { studentId = it },
                autofillHint = android.view.View.AUTOFILL_HINT_USERNAME,
                inputType = android.text.InputType.TYPE_CLASS_NUMBER,
                imeAction = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT,
            )
            Spacer(Modifier.height(4.dp))
            PortalField(
                label = "移动门户密码",
                value = password,
                onValueChange = { password = it },
                autofillHint = android.view.View.AUTOFILL_HINT_PASSWORD,
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
                imeAction = android.view.inputmethod.EditorInfo.IME_ACTION_DONE,
                password = true,
                showPassword = showPassword,
                onTogglePassword = { showPassword = !showPassword },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Checkbox(checked = rememberPwd, onCheckedChange = { rememberPwd = it })
                Text("记住密码", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { doLogin() },
                enabled = !loading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.size(10.dp))
                    Text("登录中…")
                } else {
                    Text("登 录", fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "账号密码仅保存在本机设备，用于登录校园统一身份认证门户\n数据仅与学校官方服务器通信",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )

            Spacer(Modifier.height(28.dp))
            Text(
                "开源 · github.com/octmicy/OriCampus",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/octmicy/OriCampus")),
                        )
                    }
                },
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

/**
 * 登录输入框：原生 EditText + Compose 外观。
 *
 * 用 EditText 而不是 OutlinedTextField，是为了让 Android 自带的密码机制真正生效：
 * `setAutofillHints(USERNAME / PASSWORD)` + `IMPORTANT_FOR_AUTOFILL_YES` 之后，
 * 系统密码管理器（Google 自动填充、厂商密码本）会识别这是一组登录凭据，弹出填充建议；
 * 密码框再用 TYPE_TEXT_VARIATION_PASSWORD，键盘也会切到密码布局。
 * （Compose 1.7 的 TextField 还没有公开 contentType 语义，拿不到系统自动填充。）
 */
@Composable
private fun PortalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    autofillHint: String,
    inputType: Int,
    imeAction: Int,
    password: Boolean = false,
    showPassword: Boolean = true,
    onTogglePassword: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val onValue by rememberUpdatedState(onValueChange)
    val padH = with(density) { 16.dp.roundToPx() }
    val padV = with(density) { 15.dp.roundToPx() }
    val padEnd = with(density) { (if (password) 44.dp else 16.dp).roundToPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(scheme.surfaceVariant.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .border(1.dp, scheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
    ) {
        AndroidView(
            factory = { ctx ->
                EditText(ctx).apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    hint = label
                    textSize = 16f
                    isSingleLine = true
                    this.inputType = inputType
                    this.imeOptions = imeAction
                    setAutofillHints(autofillHint)
                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                    setPadding(padH, padV, padEnd, padV)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            onValue(s?.toString().orEmpty())
                        }
                    })
                }
            },
            update = { et ->
                et.setTextColor(scheme.onSurface.toArgb())
                et.setHintTextColor(scheme.onSurfaceVariant.toArgb())
                et.transformationMethod =
                    if (password && !showPassword) PasswordTransformationMethod.getInstance() else null
                if (et.text.toString() != value) {
                    et.setText(value)
                    et.setSelection(et.text.length)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (password) {
            IconButton(
                onClick = { onTogglePassword?.invoke() },
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Icon(
                    if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}