package org.koishi.launcher.h2co3launcher;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;

import androidx.annotation.Nullable;

import org.koishi.launcher.h2co3core.download.ProcessServiceLauncher;
import org.koishi.launcher.h2co3core.util.Logging;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3launcher.H2CO3Launcher;
import org.koishi.launcher.h2co3launcher.H2CO3LauncherConfig;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridgeCallback;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.logging.Level;

public class ProcessService extends Service {

    public static final int PROCESS_SERVICE_PORT = ProcessServiceLauncher.PROCESS_SERVICE_PORT;
    private boolean firstLog = true;

    /**
     * 向核心层注册外部 JVM 进程启动器（供 Forge/OptiFine 等安装任务使用）。
     */
    public static void registerStarter() {
        ProcessServiceLauncher.setStarter((context, command, java) -> {
            Intent service = new Intent(context, ProcessService.class);
            Bundle bundle = new Bundle();
            bundle.putStringArray("command", command);
            bundle.putInt("java", java);
            service.putExtras(bundle);
            context.startService(service);
        });
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Bundle extras = intent != null ? intent.getExtras() : null;
        String[] command = extras != null ? extras.getStringArray("command") : null;
        if (command == null) {
            Logging.LOG.warning("ProcessService started without a command; ignoring");
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        int java = extras.getInt("java", 8);
        String jre = "jre" + java;
        H2CO3LauncherConfig config = new H2CO3LauncherConfig(
                getApplicationContext(),
                Environment.getExternalStorageDirectory().getAbsolutePath() + "/H2CO3Launcher/log",
                getApplicationContext().getDir("runtime", 0).getAbsolutePath() + "/java/" + jre,
                getApplicationContext().getCacheDir() + "/H2CO3Launcher",
                null,
                command
        );
        startProcess(config);
        return START_NOT_STICKY;
    }

    public void startProcess(H2CO3LauncherConfig config) {
        H2CO3LauncherBridge bridge = H2CO3Launcher.launchAPIInstaller(config);
        H2CO3LauncherBridgeCallback callback = new H2CO3LauncherBridgeCallback() {
            @Override
            public void onCursorModeChange(int mode) {
                // Ignore
            }

            @Override
            public void onHitResultTypeChange(int type) {
                // Ignore
            }

            @Override
            public void onLog(String log) {
                try {
                    if (firstLog) {
                        FileUtils.writeText(new File(bridge.getLogPath()), log + "\n");
                        firstLog = false;
                    } else {
                        FileUtils.writeTextWithAppendMode(new File(bridge.getLogPath()), log + "\n");
                    }
                } catch (IOException e) {
                    Logging.LOG.log(Level.WARNING, "Can't log game log to target file", e.getMessage());
                }
            }

            @Override
            public void onExit(int code) {
                sendCode(code);
            }
        };
        Handler handler = new Handler();
        handler.postDelayed(() -> bridge.execute(null, callback), 1000);
    }

    private void sendCode(int code) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", PROCESS_SERVICE_PORT));
            byte[] data = (code + "").getBytes();
            DatagramPacket packet = new DatagramPacket(data, data.length);
            socket.send(packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        android.os.Process.killProcess(android.os.Process.myPid());
    }
}
