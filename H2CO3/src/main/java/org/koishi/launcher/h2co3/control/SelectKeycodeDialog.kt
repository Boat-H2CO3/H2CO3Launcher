package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.koishi.launcher.h2co3.compose.control.KeycodeSelectionLogic
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import org.koishi.launcher.h2co3.control.view.KeycodeView
import org.koishi.launcher.h2co3.control.view.KeycodeView.OnKeycodeChangeListener
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleIntegerProperty
import org.koishi.launcher.h2co3core.fakefx.collections.ObservableList

class SelectKeycodeDialog(
    context: Context,
    private val list: ObservableList<Int>,
    private val singleSelection: Boolean,
    mouse: Boolean
) : H2CO3ComposeDialog(context) {
    private val selectionProperty = SimpleIntegerProperty(this, "selection", -1)

    private val mouseEnabled: Boolean = mouse

    private var onConfirm: (SelectKeycodeDialog) -> Unit = {}

    fun selectionProperty(): SimpleIntegerProperty {
        return selectionProperty
    }

    init {
        setPreferredMaxWidth(880f)
        setCancelable(false)
        if (singleSelection && !list.isEmpty()) {
            selectionProperty.set(list[0])
        }
        setDialogContent {
            KeycodeDialogContent()
        }
    }

    constructor(
        context: Context,
        list: ObservableList<Int>,
        singleSelection: Boolean,
        mouse: Boolean,
        onConfirm: (SelectKeycodeDialog) -> Unit
    ) : this(context, list, singleSelection, mouse) {
        this.onConfirm = onConfirm
    }

    @Composable
    private fun KeycodeDialogContent() {
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
            AndroidView(
                factory = { ctx ->
                    val root = LayoutInflater.from(ctx).inflate(R.layout.dialog_select_keycode, null) as ViewGroup
                    val mouseLayout = root.findViewById<View>(R.id.mouse)
                    if (mouseLayout != null) {
                        mouseLayout.visibility = if (mouseEnabled) View.VISIBLE else View.GONE
                    }
                    val posBtn = root.findViewById<View>(R.id.positive)
                    if (posBtn != null) {
                        posBtn.visibility = View.GONE
                    }
                    val container = root.findViewById<ViewGroup>(R.id.parent_layout)
                    if (container != null) {
                        initializeAllButtons(container)
                        checkSelection(container)
                    }
                    root
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            )
            }
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Button(onClick = {
                    onConfirm(this@SelectKeycodeDialog)
                    dismiss()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.R.string.dialog_positive))
                }
            }
        }
    }

    private fun checkSelection(container: ViewGroup) {
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child is KeycodeView) {
                val l = KeycodeSelectionLogic.selectionSnapshot(list, singleSelection, selectionProperty.get())
                child.checkSelection(l)
            } else if (child is ViewGroup) {
                checkSelection(child)
            }
        }
    }

    private fun initializeAllButtons(container: ViewGroup) {
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child is KeycodeView) {
                child.setOnKeycodeChangeListener(object : OnKeycodeChangeListener {
                    override fun onKeycodeAdd(view: KeycodeView, keycode: Int) {
                        val nextSingle = KeycodeSelectionLogic.onKeycodeAdd(list, singleSelection, keycode, selectionProperty.get())
                        if (singleSelection) {
                            selectionProperty.set(nextSingle)
                            checkSelection(container)
                        }
                    }

                    override fun onKeycodeRemove(view: KeycodeView, keycode: Int) {
                        val allowUnselect = KeycodeSelectionLogic.onKeycodeRemove(list, singleSelection, keycode)
                        if (!allowUnselect) {
                            view.setSelectedWithoutCallback(true)
                        }
                    }
                })
            } else if (child is ViewGroup) {
                initializeAllButtons(child)
            }
        }
    }
}