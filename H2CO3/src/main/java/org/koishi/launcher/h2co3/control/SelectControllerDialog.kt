package org.koishi.launcher.h2co3.control

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.beans.property.ObjectProperty
import org.koishi.launcher.h2co3core.fakefx.beans.property.SimpleObjectProperty

class SelectControllerDialog(
    context: Context,
    id: String?,
    private val callback: Callback
) : H2CO3ComposeDialog(context) {

    fun interface Callback {
        fun onControllerSelected(controller: Controller?)
    }

    private var refreshTick by mutableStateOf(0)

    private val selectedController: ObjectProperty<Controller?> = object : SimpleObjectProperty<Controller>() {
        init {
            Controllers.getControllers().addListener(InvalidationListener { invalidated() })
        }

        override fun invalidated() {
            if (!Controllers.isInitialized()) return
            val controller = get()
            if (Controllers.getControllers().isEmpty()) {
                if (controller != null) {
                    set(null)
                }
            } else {
                if (!Controllers.getControllers().contains(controller)) {
                    set(Controllers.getControllers().get(0))
                }
            }
        }
    }

    init {
        setCancelable(false)
        var setFlag = true
        for (controller in Controllers.getControllers()) {
            if (controller.id == id) {
                setSelectedController(controller)
                setFlag = false
            }
        }
        if (setFlag) {
            setSelectedController(null)
        }

        setDialogContent {
            ControllerListContent()
        }
    }

    fun getSelectedController(): Controller? = selectedController.get()

    fun setSelectedController(selectedController: Controller?) {
        this.selectedController.set(selectedController)
    }

    fun refreshList() {
        refreshTick++
    }

    @Composable
    private fun ControllerListContent() {
        DisposableEffect(Unit) {
            val listener = InvalidationListener { refreshTick++ }
            Controllers.controllersProperty().addListener(listener)
            val selListener = InvalidationListener { refreshTick++ }
            selectedController.addListener(selListener)
            onDispose {
                Controllers.controllersProperty().removeListener(listener)
                selectedController.removeListener(selListener)
            }
        }
        val list = androidx.compose.runtime.remember(refreshTick) { Controllers.getControllers().toList() }
        val current = selectedController.get()

        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 440.dp)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = stringResource(R.string.control_select),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(top = 8.dp)
            ) {
                items(list, key = { it.id }) { controller ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { setSelectedController(controller) }
                            .padding(vertical = 6.dp)
                    ) {
                        RadioButton(
                            selected = controller == current,
                            onClick = null
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = controller.name ?: "",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = controller.version ?: "",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!controller.description.isNullOrBlank()) {
                                Text(
                                    text = controller.description,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Button(onClick = {
                    callback.onControllerSelected(selectedController.get())
                    dismiss()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.R.string.dialog_positive))
                }
            }
        }
    }
}