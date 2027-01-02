package org.koishi.launcher.h2co3.control

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import org.koishi.launcher.h2co3.control.data.QuickInputTexts
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.util.StringUtils

class AddInputTextDialog(
    context: Context,
    private val callback: Callback
) : H2CO3ComposeDialog(context) {

    fun interface Callback {
        fun onTextAdd()
    }

    init {
        setCancelable(false)
        setDialogContent {
            var text by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 420.dp)
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = stringResource(R.string.quick_input_add),
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.quick_input_text)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    TextButton(onClick = { dismiss() },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                        Text(stringResource(org.koishi.launcher.h2co3.R.string.dialog_negative))
                    }
                    Button(
                        onClick = {
                            when {
                                StringUtils.isBlank(text) -> Toast.makeText(
                                    context,
                                    context.getString(R.string.quick_input_empty),
                                    Toast.LENGTH_SHORT
                                ).show()
                                QuickInputTexts.getInputTexts().contains(text) -> Toast.makeText(
                                    context,
                                    context.getString(R.string.quick_input_exist),
                                    Toast.LENGTH_SHORT
                                ).show()
                                else -> {
                                    QuickInputTexts.addInputText(text)
                                    callback.onTextAdd()
                                    dismiss()
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).padding(start = 8.dp)
                    ) {
                        Text(stringResource(org.koishi.launcher.h2co3.R.string.dialog_positive))
                    }
                }
            }
        }
    }
}