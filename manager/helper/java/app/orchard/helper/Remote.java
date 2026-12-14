package app.orchard.helper;

import android.view.KeyEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

/**
 * remote-helper：在电视上以 app_process 跑的遥控注入小工具。
 * 从 stdin 读命令，每行一条；先输出 RDY 表示就绪。
 *
 * 命令：
 *   TAP:<keycode>       按下并抬起一个键
 *   DOWN:<keycode>      只按下（配合 UP 做长按）
 *   UP:<keycode>        只抬起
 *   TAP:<keycode>:<ms>  按下 ms 毫秒后抬起（默认 60ms）
 *
 * keycode 用 Android KeyEvent 数字（如 19=上 20=下 21=左 22=右 23=OK 4=返回 3=Home）。
 * 通过反射调用 InputManager.injectInputEvent，比 adb shell input 快，且不占 shell 通道。
 */
public final class Remote {
    private static Method inject;
    private static Object inputManager;
    private static final int INJECT_MODE = 2; // INJECT_INPUT_EVENT_MODE_ASYNC

    public static void main(String[] args) throws Exception {
        Class<?> imClass = Class.forName("android.hardware.input.InputManager");
        Method getInstance = imClass.getMethod("getInstance");
        inputManager = getInstance.invoke(null);
        Method injectMethod = null;
        for (Method m : imClass.getMethods()) {
            if ("injectInputEvent".equals(m.getName()) && m.getParameterTypes().length == 2) {
                injectMethod = m;
                break;
            }
        }
        if (injectMethod == null || inputManager == null) {
            System.out.println("ERR:no-inject");
            System.out.flush();
            return;
        }
        inject = injectMethod;
        // 单次模式：命令当参数传入（app_process ... Remote TAP:23），打完就退。
        // 这样手机端一条 shell 命令就是一次按键，不必维护 stdin 长连接。
        if (args != null && args.length > 0) {
            try {
                handle(args[0]);
                System.out.println("OK");
            } catch (Throwable t) {
                System.out.println("ERR:" + t.getClass().getSimpleName());
            }
            System.out.flush();
            return;
        }
        System.out.println("RDY");
        System.out.flush();

        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) continue;
            try {
                handle(line);
                System.out.println("OK");
            } catch (Throwable t) {
                System.out.println("ERR:" + t.getClass().getSimpleName());
            }
            System.out.flush();
        }
    }

    private static void handle(String cmd) throws Exception {
        String[] parts = cmd.split(":");
        String op = parts[0].toUpperCase();
        int code;
        try {
            code = Integer.parseInt(parts[1].trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("bad keycode");
        }
        if ("DOWN".equals(op)) {
            send(code, KeyEvent.ACTION_DOWN);
        } else if ("UP".equals(op)) {
            send(code, KeyEvent.ACTION_UP);
        } else if ("TAP".equals(op)) {
            long hold = 60L;
            if (parts.length >= 3) {
                try { hold = Long.parseLong(parts[2].trim()); } catch (Exception ignored) {}
            }
            long now = System.currentTimeMillis();
            inject(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
            if (hold > 0) Thread.sleep(hold);
            long now2 = System.currentTimeMillis();
            inject(new KeyEvent(now2, now2, KeyEvent.ACTION_UP, code, 0));
        } else {
            throw new IllegalArgumentException("bad op");
        }
    }

    private static void send(int code, int action) throws Exception {
        long now = System.currentTimeMillis();
        inject(new KeyEvent(now, now, action, code, 0));
    }

    private static void inject(KeyEvent event) throws Exception {
        inject.invoke(inputManager, event, INJECT_MODE);
    }
}
