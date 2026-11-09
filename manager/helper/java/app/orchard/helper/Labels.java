package app.orchard.helper;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * label-helper：在电视上以 app_process 跑的小工具，读 PackageManager，
 * 每个包输出一行 JSON：{"p":"包名","l":"应用名","v":版本号,"s":1|0,"i":"base64 PNG"}。
 * s=1 表示系统应用；拿不到 label / 图标时对应字段留空，不崩。
 *
 * 用法：
 *   --all              输出全部已装应用
 *   --pkg p1,p2,...    只输出指定包
 *   无参数             输出 {"usage":true} 一行后退出
 */
public final class Labels {

    private static final int MAX_PNG = 8 * 1024;

    public static void main(String[] args) {
        Looper.prepareMainLooper();
        Context context = getSystemContext();
        if (context == null) {
            System.out.println("{\"error\":\"no system context\"}");
            return;
        }

        boolean all = false;
        List<String> pkgs = new ArrayList<String>();
        for (int i = 0; i < args.length; i++) {
            if ("--all".equals(args[i])) {
                all = true;
            } else if ("--pkg".equals(args[i]) && i + 1 < args.length) {
                String[] parts = args[++i].split(",");
                for (String part : parts) {
                    String t = part.trim();
                    if (!t.isEmpty()) pkgs.add(t);
                }
            }
        }

        if (!all && pkgs.isEmpty()) {
            System.out.println("{\"usage\":true}");
            return;
        }

        PackageManager pm = context.getPackageManager();
        List<PackageInfo> list = new ArrayList<PackageInfo>();
        if (all) {
            list.addAll(listAll(pm));
        } else {
            for (String pkg : pkgs) {
                try {
                    PackageInfo info = pm.getPackageInfo(pkg, 0);
                    list.add(info);
                } catch (Throwable ignored) {
                    // 指定的包拿不到就跳过，不影响其它
                }
            }
        }

        for (PackageInfo info : list) {
            try {
                System.out.println(oneLine(pm, info));
            } catch (Throwable ignored) {
                // 单条崩了不拖垮整个输出
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static List<PackageInfo> listAll(PackageManager pm) {
        List<PackageInfo> out = new ArrayList<PackageInfo>();
        List<PackageInfo> installed = pm.getInstalledPackages(PackageManager.GET_META_DATA);
        if (installed != null) out.addAll(installed);
        return out;
    }

    private static String oneLine(PackageManager pm, PackageInfo info) {
        String pkg = info.packageName == null ? "" : info.packageName;
        String label = safeLabel(pm, info);
        long ver = safeVersion(info);
        int sys = (info.applicationInfo != null && (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) ? 1 : 0;
        String icon = safeIcon(pm, info);
        return "{\"p\":\"" + esc(pkg) + "\",\"l\":\"" + esc(label) + "\",\"v\":" + ver + ",\"s\":" + sys + ",\"i\":\"" + icon + "\"}";
    }

    private static String safeLabel(PackageManager pm, PackageInfo info) {
        try {
            if (info.applicationInfo == null) return "";
            CharSequence label = info.applicationInfo.loadLabel(pm);
            return label == null ? "" : label.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    @SuppressWarnings("deprecation")
    private static long safeVersion(PackageInfo info) {
        try {
            return info.versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String safeIcon(PackageManager pm, PackageInfo info) {
        try {
            if (info.applicationInfo == null) return "";
            Drawable d = info.applicationInfo.loadIcon(pm);
            if (d == null) return "";
            Bitmap bmp = null;
            if (d instanceof BitmapDrawable) {
                bmp = ((BitmapDrawable) d).getBitmap();
            }
            if (bmp == null) {
                bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                d.setBounds(0, 0, 96, 96);
                d.draw(canvas);
            }
            byte[] png = toPng(bmp);
            if (png.length > MAX_PNG) {
                Bitmap small = Bitmap.createScaledBitmap(bmp, 64, 64, true);
                png = toPng(small);
            }
            if (png.length > MAX_PNG) return "";
            return Base64.encodeToString(png, Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        }
    }

    private static byte[] toPng(Bitmap bmp) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos);
        return baos.toByteArray();
    }

    /** 最小 JSON 转义：只处理引号/反斜杠/常见控制字符，控制字符退化成空格。 */
    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (ch < 0x20) sb.append(' ');
                    else sb.append(ch);
            }
        }
        return sb.toString();
    }

    /**
     * app_process 里跑的进程没有正常的 Activity 上下文，要从 ActivityThread 拿系统级 Context。
     * 这些是隐藏 API（android.jar 里没有对应符号，直接引用会编译不过），所以走反射：
     * 优先 ActivityThread.systemMain().getSystemContext()，兜底 ActivityThread.systemContext()。
     */
    private static Context getSystemContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object thread = activityThread.getMethod("systemMain").invoke(null);
            Object ctx = activityThread.getMethod("getSystemContext").invoke(thread);
            if (ctx instanceof Context) return (Context) ctx;
        } catch (Throwable ignored) {
            // 落到下面 systemContext() 兜底
        }
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object ctx = activityThread.getMethod("systemContext").invoke(null);
            if (ctx instanceof Context) return (Context) ctx;
        } catch (Throwable ignored) {
            // 拿不到就算了，main 里会打印 error
        }
        return null;
    }

    private Labels() {}
}
