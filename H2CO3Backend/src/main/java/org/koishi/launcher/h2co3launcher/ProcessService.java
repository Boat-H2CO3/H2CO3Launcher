package org.koishi.launcher.h2co3launcher;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.logging.Level;

import org.koishi.launcher.h2co3core.download.InstallerProcessRunner;
import org.koishi.launcher.h2co3core.download.ProcessServiceLauncher;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3core.util.Logging;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridgeCallback;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import androidx.annotation.Nullable;

public class ProcessService extends Service {

    public static final int PROCESS_SERVICE_PORT = ProcessServiceLauncher.PROCESS_SERVICE_PORT;
    private boolean firstLog = true;

    /** 当前运行的会话 ID，决定退出码与启动标记的文件名 */
    private String session = "";

    /** 是否已通过 onExit 写入退出码，供守护线程判断 JVM 是否异常终止 */
    private volatile boolean exitCodeWritten = false;

    /**
     * 向核心层注册外部 JVM 进程启动器（供 Forge/OptiFine 等安装任务使用）。
     */
    public static void registerStarter() {
        ProcessServiceLauncher.setStarter(new ProcessServiceLauncher.Starter() {
            @Override
            public void start(android.content.Context context, String[] command, int javaVersion) {
                startWithSession(context, command, javaVersion, "");
            }

            @Override
            public void startWithSession(android.content.Context context, String[] command, int javaVersion, String session) {
                Intent service = new Intent(context, ProcessService.class);
                Bundle bundle = new Bundle();
                bundle.putStringArray("command", command);
                bundle.putInt("java", javaVersion);
                bundle.putString(InstallerProcessRunner.EXTRA_SESSION, session);
                service.putExtras(bundle);
                context.startService(service);
            }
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
        // 会话 ID：主进程每次运行生成，退出码与启动标记文件名以其结尾，
        // 保证取消后重试等并发场景下新旧运行互不覆盖
        session = extras.getString(InstallerProcessRunner.EXTRA_SESSION, "");
        Logging.LOG.info("Installer process service started, java: " + java);
        // 记录启动标记，供主进程确认安装器服务已启动（内容为 :jvm 的 pid）
        try {
            FileUtils.writeText(
                    new File(getApplicationContext().getCacheDir(), InstallerProcessRunner.STARTED_FILE_PREFIX + session + ".txt"),
                    String.valueOf(Process.myPid()));
        } catch (IOException e) {
            Logging.LOG.log(Level.WARNING, "Can't write installer started marker", e);
        }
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
        // launchAPIInstaller 抛出即进程内异常：不能任其顶出 onStartCommand 崩掉 :jvm，
        // 否则连续两次安装尝试就会被 AMS 标记 bad process，后续启动直接被拒绝
        H2CO3LauncherBridge bridge;
        try {
            bridge = H2CO3Launcher.launchAPIInstaller(config);
        } catch (Throwable e) {
            Logging.LOG.log(Level.WARNING, "Installer JVM failed to launch", e);
            writeExitCode(-1);
            Process.killProcess(Process.myPid());
            return;
        }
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
                exitCodeWritten = true;
                writeExitCode(code);
                sendCode(code);
                // 写完退出码后立即自杀：进程必须马上回收，否则下一个 startService
                // 会被系统分发给本进程里存活的 service 实例（而非新建进程），
                // 延迟自杀还会误杀复用后的新任务。
                // 不能调 stopSelf()：其 stop 请求可能与主进程的下一个 start 请求在系统侧乱序。
                Process.killProcess(Process.myPid());
            }
        };
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> {
            try {
                bridge.execute(null, callback);
            } catch (Throwable e) {
                Logging.LOG.log(Level.WARNING, "Installer JVM failed to start", e);
                writeExitCode(-1);
                Process.killProcess(Process.myPid());
                return;
            }
            // 安装器 JVM 在 bridge 的 launch 线程上运行；该线程结束而退出码尚未写入时，
            // 说明 JVM 异常终止（启动失败只 printStackTrace），补写退出码避免主进程干等
            Thread watcher = new Thread(() -> {
                Thread launchThread = bridge.getThread();
                if (launchThread != null) {
                    try {
                        launchThread.join();
                    } catch (InterruptedException e) {
                        // ignore
                    }
                }
                if (!exitCodeWritten) {
                    Logging.LOG.warning("Installer JVM terminated unexpectedly, writing exit code -1");
                    writeExitCode(-1);
                    // 随后自杀，避免 :jvm 残留被下一个 startService 复用
                    Process.killProcess(Process.myPid());
                }
            });
            watcher.setDaemon(true);
            watcher.start();
        }, 1000);
    }

    private void writeExitCode(int code) {
        try {
            File cacheDir = getApplicationContext().getCacheDir();
            File exitCodeFile = new File(cacheDir, InstallerProcessRunner.EXIT_CODE_FILE_PREFIX + session + ".txt");
            // 先写临时文件再改名，保证主进程读到的退出码文件内容完整
            File tmp = new File(cacheDir, InstallerProcessRunner.EXIT_CODE_FILE_PREFIX + session + ".txt.tmp");
            FileUtils.writeText(tmp, String.valueOf(code));
            if (!tmp.renameTo(exitCodeFile)) {
                FileUtils.writeText(exitCodeFile, String.valueOf(code));
            }
        } catch (IOException e) {
            Logging.LOG.log(Level.WARNING, "Can't write installer exit code file", e);
        }
    }

    /** UDP 退出码通道：兼容仍经 SocketServer 监听退出码的旧调用方 */
    private void sendCode(int code) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", PROCESS_SERVICE_PORT));
            byte[] data = (code + "").getBytes();
            DatagramPacket packet = new DatagramPacket(data, data.length);
            socket.send(packet);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Process.killProcess(Process.myPid());
    }
}
