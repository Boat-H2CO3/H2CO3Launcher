package org.koishi.launcher.h2co3.ui.manage

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import java.util.function.Consumer

class EditDialog(
    context: Context,
    private val callback: Consumer<String>
) : H2ComposeDialog(context) {

    private val compatEditText: org.koishi.launcher.h2co3library.component.view.H2CO3LauncherEditText by lazy {
        org.koishi.launcher.h2co3library.component.view.H2CO3LauncherEditText(context)
    }

    // Temporary bridge for legacy callers; removed in P5C-2/P5C-3 when callers migrate.
    fun getEditText(): org.koishi.launcher.h2co3library.component.view.H2CO3LauncherEditText = compatEditText

    init {
        setCancelable(false)
        setDialogContent {
            var text by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .widthIn(min = 260.dp, max = 380.dp)
                    .padding(20.dp)
            ) {
                Text(
                    text = stringResource(R.string.edit),
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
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
                    TextButton(onClick = { dismiss() }) {
                        Text(stringResource(org.koishi.launcher.h2co3library.R.string.dialog_negative))
                    }
                    Button(
                        onClick = {
                            if (text.trim().isNotEmpty()) {
                                callback.accept(text)
                                dismiss()
                            }
                        },
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text(stringResource(org.koishi.launcher.h2co3library.R.string.dialog_positive))
                    }
                }
            }
        }
    }
}