package id.manabupatch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class LearningTab(val label: String) {
    CURRENT("⌂ Current"),
    HISTORY("▤ History"),
    DECK("▦ Deck"),
    SETTINGS("⚙ Settings"),
}

/**
 * Learning Screen living in the Secondary slot.
 *
 * M2 scope: the panel, its tabs and the patch toggle are real. OCR capture
 * from the game frame lands next; the Scan button reports that honestly
 * instead of pretending to work.
 */
@Composable
fun LearningScreen(
    profile: ManabuProfile,
    onDisable: () -> Unit,
) {
    var tab by remember { mutableStateOf(LearningTab.CURRENT) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0F0C))
                .border(2.dp, Color(0xFF2E7D32))
                .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "ManabuPatch",
                color = Color(0xFF8FE388),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = profile.systemId.uppercase(),
                color = Color(0xFF9AA7B4),
                fontSize = 12.sp,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LearningTab.entries.forEach { entry ->
                TextButton(onClick = { tab = entry }) {
                    Text(
                        text = entry.label,
                        color =
                            if (entry == tab) {
                                Color(0xFF8FE388)
                            } else {
                                Color(0xFF9AA7B4)
                            },
                        fontSize = 13.sp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (tab) {
            LearningTab.CURRENT -> {
                Text(
                    text = "Learning Screen",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text =
                        if (profile.coreHasSecondScreen) {
                            "Learning menempati slot Secondary, menggantikan layar bawah. Ikon ⇄ di pojok kanan bawah untuk kembali."
                        } else {
                            "Game di Primary, Learning di Secondary. Ikon ⇄ di pojok kanan bawah untuk menyembunyikan."
                        },
                    color = Color(0xFFC7D0DA),
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(shape = RoundedCornerShape(0.dp), onClick = { status = "OCR dari frame game: milestone berikutnya." }) {
                    Text(text = "Scan teks")
                }
                status?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = it, color = Color(0xFFFFD479), fontSize = 12.sp)
                }
            }

            LearningTab.HISTORY ->
                Text(
                    text = "Belum ada riwayat scan.",
                    color = Color(0xFFC7D0DA),
                    fontSize = 13.sp,
                )

            LearningTab.DECK ->
                Text(
                    text = "Deck kosong. Hasil scan nanti masuk sini dan bisa diekspor ke Anki.",
                    color = Color(0xFFC7D0DA),
                    fontSize = 13.sp,
                )

            LearningTab.SETTINGS -> {
                Text(
                    text = "Pengaturan ManabuPatch",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Matikan patch untuk kembali ke tampilan AlphaLemuroid polos.",
                    color = Color(0xFFC7D0DA),
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(shape = RoundedCornerShape(0.dp), onClick = onDisable) {
                    Text(text = "Matikan ManabuPatch")
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "ManabuPatch M2.2",
            color = Color(0xFF5C6B7A),
            fontSize = 11.sp,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
