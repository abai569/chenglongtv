package com.chenglong.installer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 接住“用其他应用打开”的 apk / apk.1 文件，把它复制成标准 .apk，
 * 再通过 content:// 交给系统安装器。
 */
public class InstallActivity extends Activity {

    public static final String PREFS = "installer_prefs";
    public static final String KEY_PENDING_URI = "pending_uri";

    private static final String APK_MIME = "application/vnd.android.package-archive";
    private static final int REQ_UNKNOWN_SOURCES = 1001;
    private static final int REQ_STORAGE = 1002;
    /** 进入本页时，2 分钟前的旧安装包直接清掉 */
    private static final long CACHE_KEEP_MS = 2 * 60 * 1000L;
    /** 交给系统安装器后，等待 5 分钟再删掉本次的缓存文件 */
    private static final long INSTALL_DELAY_CLEAN_MS = 5 * 60 * 1000L;

    private Uri sourceUri;
    private boolean waitingPermission;
    private boolean working;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_install);

        sourceUri = extractUri(getIntent());
        if (sourceUri == null) {
            toast(getString(R.string.toast_no_file));
            finish();
            return;
        }

        cleanOldCache();

        if (isLauncherIconHidden()) {
            showRestoreDialog();
        } else {
            startFlow();
        }
    }

    private Uri extractUri(Intent intent) {
        if (intent == null) {
            return null;
        }
        Uri data = intent.getData();
        if (data != null) {
            return data;
        }
        if (intent.getClipData() != null && intent.getClipData().getItemCount() > 0) {
            return intent.getClipData().getItemAt(0).getUri();
        }
        return null;
    }

    private void startFlow() {
        if (needStoragePermission()) {
            requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},
                    REQ_STORAGE);
            return;
        }
        if (!canInstallFromUnknownSources()) {
            requestUnknownSources();
            return;
        }
        prepareAndInstall();
    }

    /** Android 6~10 上，file:// 路径需要读存储权限才能拿到文件流 */
    private boolean needStoragePermission() {
        if (sourceUri == null || !"file".equals(sourceUri.getScheme())) {
            return false;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Build.VERSION.SDK_INT > 29) {
            return false;
        }
        return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startFlow();
            } else {
                toast(getString(R.string.toast_need_storage));
                finish();
            }
        }
    }

    // ---------------------------------------------------------------- 权限

    private boolean canInstallFromUnknownSources() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    private void requestUnknownSources() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_permission_title)
                .setMessage(R.string.dialog_permission_message)
                .setPositiveButton(R.string.go_settings, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        savePending(sourceUri);
                        waitingPermission = true;
                        try {
                            Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName()));
                            startActivityForResult(intent, REQ_UNKNOWN_SOURCES);
                        } catch (Exception e) {
                            toast(getString(R.string.toast_open_settings_failed));
                            finish();
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        clearPending();
                        finish();
                    }
                })
                .setCancelable(false)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingPermission && !working) {
            waitingPermission = false;
            if (canInstallFromUnknownSources()) {
                Uri pending = readPending();
                clearPending();
                if (pending != null) {
                    sourceUri = pending;
                    prepareAndInstall();
                    return;
                }
            }
            toast(getString(R.string.toast_permission_still_off));
            finish();
        }
    }

    // ---------------------------------------------------------------- 主流程

    private void prepareAndInstall() {
        if (working) {
            return;
        }
        working = true;
        setText(R.string.preparing_package);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final File apkFile = copyToCache(sourceUri);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (apkFile == null) {
                            toast(getString(R.string.toast_copy_failed));
                            finish();
                            return;
                        }
                        launchInstaller(ApkFileProvider.uriForFile(InstallActivity.this, apkFile), apkFile);
                    }
                });
            }
        }).start();
    }

    /** 把来源 Uri 复制成缓存目录里的标准 .apk，返回缓存文件 */
    private File copyToCache(Uri src) {
        String displayName = queryDisplayName(src);
        String fileName = buildFileName(displayName, src);

        File dir = ApkFileProvider.apkDir(this);
        File out = new File(dir, fileName);
        if (out.exists() && !out.delete()) {
            out = new File(dir, System.currentTimeMillis() + "_" + fileName);
        }

        InputStream in = null;
        OutputStream os = null;
        try {
            in = getContentResolver().openInputStream(src);
            if (in == null) {
                return null;
            }
            os = new FileOutputStream(out);
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) {
                os.write(buf, 0, len);
            }
            os.flush();
            if (out.length() <= 0) {
                return null;
            }
            return out;
        } catch (Exception e) {
            out.delete();
            return null;
        } finally {
            close(in);
            close(os);
        }
    }

    /**
     * 微信/QQ 会把 xxx.apk 改名成 xxx.apk.1，安装器按文件名判断会出现异常，
     * 这里去掉结尾的 .1/.2… 并统一补上 .apk。
     */
    private String buildFileName(String displayName, Uri src) {
        String name = displayName;
        if (name == null || name.trim().length() == 0) {
            name = src.getLastPathSegment();
        }
        if (name == null) {
            name = "package";
        }
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        while (name.matches("(?i).+\\.(apk|apks)\\.[0-9]+")) {
            name = name.substring(0, name.lastIndexOf('.'));
        }
        if (!name.toLowerCase().endsWith(".apk")) {
            name = name + ".apk";
        }
        return name;
    }

    private String queryDisplayName(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    return cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return null;
    }

    private void launchInstaller(Uri apkUri, File apkFile) {
        setText(R.string.calling_installer);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(apkUri, APK_MIME);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);

        ResolveInfo info = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (info == null || info.activityInfo == null) {
            toast(getString(R.string.toast_no_installer));
            finish();
            return;
        }
        // 显式授权给真正接收的安装器，兼容部分 ROM 不认 FLAG 的情况
        try {
            grantUriPermission(info.activityInfo.packageName, apkUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }

        try {
            startActivity(intent);
            scheduleCacheClean(apkFile);
        } catch (Exception e) {
            toast(getString(R.string.toast_no_installer));
        }
        finish();
    }

    // ---------------------------------------------------------------- 隐藏图标

    private ComponentName mainComponent() {
        return new ComponentName(this, MainActivity.class);
    }

    private boolean isLauncherIconHidden() {
        int state = getPackageManager().getComponentEnabledSetting(mainComponent());
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                || state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER;
    }

    private void showRestoreDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_hidden_title)
                .setMessage(R.string.dialog_hidden_message)
                .setPositiveButton(R.string.restore_icon, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        getPackageManager().setComponentEnabledSetting(mainComponent(),
                                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                                PackageManager.DONT_KILL_APP);
                        toast(getString(R.string.toast_icon_restored));
                        startActivity(new Intent(InstallActivity.this, MainActivity.class));
                        finish();
                    }
                })
                .setNegativeButton(R.string.continue_install, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startFlow();
                    }
                })
                .setCancelable(false)
                .show();
    }

    // ---------------------------------------------------------------- 杂项

    private void cleanOldCache() {
        ApkFileProvider.cleanCache(this, CACHE_KEEP_MS);
    }

    /** 系统安装器读完包后，自动删掉本次缓存，失败则留到下次进入时统一清理 */
    private void scheduleCacheClean(final File apkFile) {
        if (apkFile == null) {
            return;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(INSTALL_DELAY_CLEAN_MS);
                } catch (InterruptedException ignored) {
                }
                apkFile.delete();
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void savePending(Uri uri) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        sp.edit().putString(KEY_PENDING_URI, uri == null ? null : uri.toString()).apply();
    }

    private Uri readPending() {
        String s = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_PENDING_URI, null);
        return s == null ? null : Uri.parse(s);
    }

    private void clearPending() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(KEY_PENDING_URI).apply();
    }

    private void setText(int resId) {
        TextView tv = (TextView) findViewById(R.id.tv_progress);
        if (tv != null) {
            tv.setText(resId);
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private static void close(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
            }
        }
    }
}
