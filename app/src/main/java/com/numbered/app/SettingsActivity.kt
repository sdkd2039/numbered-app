package com.sutstudio.numberedapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.ui.NColors
import com.sutstudio.numberedapp.ui.NumberedTheme

/** صفحة الإعدادات: التواصل، وإعدادات بسيطة، وعن التطبيق. */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent { NumberedTheme { SettingsScreen(onBack = ::finish) } }
    }

    private fun open(intent: Intent, fallback: String) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, fallback, Toast.LENGTH_SHORT).show()
        }
    }

    private fun email() = open(
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${AppSettings.CONTACT_EMAIL}"))
            .putExtra(Intent.EXTRA_SUBJECT, "تطبيق معدودات"),
        AppSettings.CONTACT_EMAIL
    )

    private fun x() = open(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://x.com/${AppSettings.X_HANDLE}")),
        "@${AppSettings.X_HANDLE}"
    )

    private fun site() = open(Intent(Intent.ACTION_VIEW, Uri.parse(Config.SITE_URL)), Config.SITE_URL)

    private fun shareApp() = open(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(
                Intent.EXTRA_TEXT,
                "تطبيق معدودات: تلاوات، المتبقي، الأذكار، نبض العدة والبث المباشر.\n${Config.SITE_URL}"
            ),
            "مشاركة التطبيق"
        ),
        "تعذرت المشاركة"
    )

    private fun refreshWidgets() {
        try {
            RemainingWidgets.refreshAll(this)
            DhikrWidgets.refreshAll(this)
            LiveWidgets.refreshAll(this)
            sendBroadcast(Intent(this, LiveWidget::class.java).setAction(LiveWidgets.ACTION_SYNC))
        } catch (_: Exception) {
        }
        Toast.makeText(this, "تم تحديث الويدجت", Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun SettingsScreen(onBack: () -> Unit) {
        var intro by remember { mutableStateOf(AppSettings.showIntro(this)) }
        var vibration by remember { mutableStateOf(AppSettings.tasbeehVibration(this)) }

        Column(
            Modifier.fillMaxSize().background(NColors.Background).statusBarsPadding().navigationBarsPadding()
        ) {
            Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text("الإعدادات", style = MaterialTheme.typography.titleLarge, color = NColors.Text, fontWeight = FontWeight.Bold)
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(painterResource(R.drawable.ic_chevron_right), "رجوع", tint = NColors.Gold)
                }
            }
            HorizontalDivider(color = NColors.Border)

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle("تواصل معنا")
                Card {
                    Row1("البريد الإلكتروني", AppSettings.CONTACT_EMAIL, ::email)
                    Divider()
                    Row1("حساب X", "@${AppSettings.X_HANDLE}", ::x)
                }

                SectionTitle("الإعدادات")
                Card {
                    SwitchRow("عرض المقدمة عند فتح التطبيق", intro) {
                        intro = it; AppSettings.setShowIntro(this@SettingsActivity, it)
                    }
                    Divider()
                    SwitchRow("اهتزاز المسبحة الإلكترونية", vibration) {
                        vibration = it; AppSettings.setTasbeehVibration(this@SettingsActivity, it)
                    }
                    Divider()
                    Row1("تحديث الويدجت", "إعادة رسم الويدجت وجلب صور البث", ::refreshWidgets)
                }

                SectionTitle("عن التطبيق")
                Card {
                    Row1("موقع معدودات", Config.SITE_URL.removePrefix("https://").trimEnd('/'), ::site)
                    Divider()
                    Row1("مشاركة التطبيق", "أرسل التطبيق لمن تحب", ::shareApp)
                    Divider()
                    Row1("الإصدار", BuildConfig.VERSION_NAME, null)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    @Composable
    private fun SectionTitle(text: String) {
        Text(
            text, color = NColors.Gold, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp)
        )
    }

    @Composable
    private fun Card(content: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NColors.Surface)
                .border(1.dp, NColors.Border, RoundedCornerShape(18.dp))
        ) { content() }
    }

    @Composable
    private fun Divider() = HorizontalDivider(color = NColors.Border, modifier = Modifier.padding(horizontal = 14.dp))

    @Composable
    private fun Row1(title: String, subtitle: String, onClick: (() -> Unit)?) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = NColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = NColors.Muted, fontSize = 12.sp)
            }
            if (onClick != null) {
                Icon(painterResource(R.drawable.ic_chevron_left), null, tint = NColors.Muted, modifier = Modifier.size(18.dp))
            }
        }
    }

    @Composable
    private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = NColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = checked, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NColors.Background, checkedTrackColor = NColors.Gold,
                    uncheckedThumbColor = NColors.Muted, uncheckedTrackColor = NColors.SurfaceHigh,
                    uncheckedBorderColor = NColors.Border
                )
            )
        }
    }
}
