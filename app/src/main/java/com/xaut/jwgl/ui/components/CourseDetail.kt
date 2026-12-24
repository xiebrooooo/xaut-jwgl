package com.xaut.jwgl.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.xaut.jwgl.data.Course
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 课程详情内容（首页与周课表共用，放在 OverlayBottomSheet 内）。 */
@Composable
fun CourseDetailContent(course: Course) {
    val scheme = MiuixTheme.colorScheme
    val tone = courseTone(course.id)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    fun copy(text: String) {
        if (text.isBlank()) return
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, "已复制：$text", Toast.LENGTH_SHORT).show()
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tone.container),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    course.name.take(1),
                    style = MiuixTheme.textStyles.subtitle,
                    color = tone.content,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    course.name,
                    style = MiuixTheme.textStyles.title3,
                    color = scheme.onSurface,
                )
                Text(
                    listOf(course.teacher, course.className).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurfaceVariantSummary,
                )
            }
            TextButton(
                text = "复制",
                onClick = { copy(course.name) },
            )
        }
        Spacer(Modifier.size(16.dp))
        DetailLine("时间", "${weekdayName(course.slot.weekday)} 第 ${course.slot.startPeriod}–${course.slot.endPeriod} 节 · ${periodRangeText(course.slot.startPeriod, course.slot.endPeriod)}", onCopy = ::copy)
        DetailLine("地点", listOf(course.campus, course.room).filter { it.isNotBlank() }.joinToString(" "), onCopy = ::copy)
        DetailLine("周次", weeksText(course.weeks), onCopy = ::copy)
        if (course.className.isNotBlank()) DetailLine("班级", course.className, onCopy = ::copy)
        if (course.noticeNo.isNotBlank()) DetailLine("通知单", course.noticeNo, onCopy = ::copy)
        if (course.semester.isNotBlank()) DetailLine("学期", semesterLabel(course.semester), onCopy = ::copy)
    }
}

@Composable
private fun DetailLine(label: String, value: String, onCopy: ((String) -> Unit)? = null) {
    val scheme = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurfaceVariantSummary,
            modifier = Modifier.width(60.dp),
        )
        Text(
            value,
            style = MiuixTheme.textStyles.body1,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (onCopy != null && value.isNotBlank()) {
            TextButton(
                text = "复制",
                onClick = { onCopy(value) },
            )
        }
    }
}
