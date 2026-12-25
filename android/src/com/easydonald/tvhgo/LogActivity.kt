package com.easydonald.tvhgo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.EmptyStateBox
import com.easydonald.tvhgo.ui.components.FlatActionButton
import com.easydonald.tvhgo.ui.components.FlatIconButton
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import com.easydonald.tvhgo.ui.theme.TvhTheme
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/** 日志查看页：Tvheadend 服务端实时日志（comet）与应用日志 */
class LogActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SOURCE = "source"
        const val SOURCE_SERVER = "server"
        const val SOURCE_APP = "app"
        private const val MAX_LINES = 1500
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs.load(this)
        I18n.setLang(prefs.lang)
        val serverMode = SOURCE_SERVER == intent.getStringExtra(EXTRA_SOURCE)

        setContent {
            TvhTheme(themeMode = prefs.themeMode) {
                LogScreen(prefs = prefs, serverMode = serverMode)
            }
        }
    }

    @Composable
    private fun LogScreen(prefs: Prefs, serverMode: Boolean) {
        val c = LocalTvhColors.current
        val hms = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
        val scroll = rememberScrollState()
        val lineBuf = remember { ArrayDeque<String>(256) }
        var logText by remember {
            mutableStateOf(
                if (serverMode) "${hms.format(Date())}  ---- ${tr("正在连接服务端日志通道…")}\n"
                else AppLog.dump().orEmpty()
            )
        }

        fun appendLine(line: String) {
            if (lineBuf.size >= MAX_LINES) lineBuf.removeFirst()
            lineBuf.addLast(line)
            logText = lineBuf.joinToString("\n", postfix = "\n")
        }

        if (serverMode) {
            DisposableEffect(prefs.base(), prefs.user) {
                lineBuf.clear()
                lineBuf.addLast("${hms.format(Date())}  ---- ${tr("正在连接服务端日志通道…")}")
                var connectedOnce = false
                var down = false
                val comet = TvhComet(prefs.base(), prefs.user, prefs.pass, object : TvhComet.Listener {
                    override fun onLog(text: String) {
                        runOnUiThread { appendLine("${hms.format(Date())}  $text") }
                    }

                    override fun onConnected(ok: Boolean) {
                        runOnUiThread {
                            if (ok && !connectedOnce) {
                                connectedOnce = true
                                down = false
                                appendLine("${hms.format(Date())}  ---- ${tr("已连接，显示服务端实时日志（仅包含打开本页之后产生的记录）")}")
                            } else if (!ok && !down) {
                                down = true
                                appendLine("${hms.format(Date())}  ---- ${tr("与 Tvheadend 的日志通道断开，正在重连…")}")
                            } else if (ok && down) {
                                down = false
                                appendLine("${hms.format(Date())}  ---- ${tr("已重新连接")}")
                            }
                        }
                    }
                })
                comet.start()
                onDispose { comet.stop() }
            }
        }

        // 仅当用户本来就停在底部附近时自动滚底，避免打断向上翻阅或选中复制
        LaunchedEffect(logText.length) {
            if (serverMode && (scroll.maxValue - scroll.value) < 160) {
                scroll.animateScrollTo(scroll.maxValue)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlatIconButton(
                    iconRes = R.drawable.ic_back,
                    contentDescription = tr("返回"),
                    onClick = { finish() },
                    size = 36.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (serverMode) tr("Tvheadend 日志") else tr("App 日志"),
                    color = c.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FlatActionButton(
                    label = tr("复制"),
                    accent = true,
                    enabled = logText.isNotBlank(),
                    onClick = {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("TvhGO log", logText))
                        Toast.makeText(this@LogActivity, tr("已复制"), Toast.LENGTH_SHORT).show()
                    }
                )
            }
            HorizontalDivider(thickness = 0.8.dp, color = c.line)
            if (logText.isBlank()) {
                EmptyStateBox(tr("暂无日志记录"), modifier = Modifier.weight(1f))
            } else {
                SelectionContainer(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = logText,
                        color = c.text,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}
