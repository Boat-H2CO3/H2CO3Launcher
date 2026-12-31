package org.koishi.launcher.h2co3.ui.manage;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.view.View;

import androidx.annotation.NonNull;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3core.mod.LocalModFile;
import org.koishi.launcher.h2co3core.mod.ModLoaderType;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.util.StringUtils;
import org.koishi.launcher.h2co3core.util.io.CompressingUtils;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherButton;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherImageView;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherTextView;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;

public class ModInfoDialog extends H2CO3LauncherDialog implements View.OnClickListener {

    private final LocalModFile localModFile;

    private H2CO3LauncherImageView icon;
    private H2CO3LauncherTextView name;
    private H2CO3LauncherTextView version;
    private H2CO3LauncherTextView fileName;
    private H2CO3LauncherTextView description;

    private H2CO3LauncherButton website;
    private H2CO3LauncherButton positive;

    @SuppressLint("UseCompatLoadingForDrawables")
    public ModInfoDialog(@NonNull Context context, LocalModFile localModFile) {
        super(context);
        this.localModFile = localModFile;
        setCancelable(false);
        setContentView(R.layout.dialog_mod_info);

        icon = findViewById(R.id.icon);
        name = findViewById(R.id.name);
        version = findViewById(R.id.version);
        fileName = findViewById(R.id.file_name);
        description = findViewById(R.id.description);

        website = findViewById(R.id.website);
        positive = findViewById(R.id.positive);
        website.setOnClickListener(this);
        positive.setOnClickListener(this);

        if (StringUtils.isNotBlank(localModFile.getLogoPath())) {
            Task.supplyAsync(() -> {
                try (FileSystem fs = CompressingUtils.createReadOnlyZipFileSystem(localModFile.getFile())) {
                    Path iconPath = fs.getPath(localModFile.getLogoPath());
                    if (Files.exists(iconPath)) {
                        ByteArrayOutputStream stream = new ByteArrayOutputStream();
                        Files.copy(iconPath, stream);
                        return new ByteArrayInputStream(stream.toByteArray());
                    }
                }
                return null;
            }).whenComplete(Schedulers.androidUIThread(), (stream, exception) -> {
                if (stream != null) {
                    icon.setImageBitmap(BitmapFactory.decodeStream(stream));
                } else {
                    icon.setImageDrawable(getContext().getDrawable(R.drawable.img_command));
                }
            }).start();
        }

        name.setText(localModFile.getName());
        version.setText(getTag(localModFile));
        fileName.setText(FileUtils.getName(localModFile.getFile()));
        description.setText(localModFile.getDescription().toString());

        website.setVisibility(StringUtils.isNotBlank(localModFile.getUrl()) ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onClick(View v) {
        if (v == website && StringUtils.isNotBlank(localModFile.getUrl())) {
            AndroidUtils.openLink(getContext(), localModFile.getUrl());
        }
        if (v == positive) {
            dismiss();
        }
    }

    private String getTag(LocalModFile localModFile) {
        String modLoaderType = getModLoader(localModFile.getModLoaderType());
        String split = modLoaderType.equals("") ? "" : "   ";
        return modLoaderType + split + localModFile.getVersion();
    }

    private String getModLoader(ModLoaderType modLoaderType) {
        switch (modLoaderType) {
            case FORGE:
                return getContext().getString(R.string.install_installer_forge);
            case NEO_FORGED:
                return getContext().getString(R.string.install_installer_neoforge);
            case FABRIC:
                return getContext().getString(R.string.install_installer_fabric);
            case LITE_LOADER:
                return getContext().getString(R.string.install_installer_liteloader);
            case QUILT:
                return getContext().getString(R.string.install_installer_quilt);
            default:
                return "";
        }
    }
}
