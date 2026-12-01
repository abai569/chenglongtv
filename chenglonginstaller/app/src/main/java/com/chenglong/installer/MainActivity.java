package com.chenglong.installer;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    /** 作者私人微信号 */
    private static final String WECHAT_ACCOUNT = "abai531";
    private static final String WECHAT_PACKAGE = "com.tencent.mm";

    private TextView tvStatus;
    private TextView tvStatusDesc;
    private Button btnPermission;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyStatusBar();

        tvStatus = (TextView) findViewById(R.id.tv_status);
        tvStatusDesc = (TextView) findViewById(R.id.tv_status_desc);
        btnPermission = (Button) findViewById(R.id.btn_permission);

        btnPermission.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUnknownSourcesSettings();
            }
        });

        findViewById(R.id.btn_wechat).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openWeChat();
            }
        });

        TextView version = (TextView) findViewById(R.id.tv_version);
        String v = versionName();
        version.setText(v.length() > 0 ? "v" + v : getString(R.string.app_name));
    }

    /**
     * 状态栏适配：浅色背景 + 深色图标，避免老式都变白、看不清时间电量。
     */
    private void applyStatusBar() {
        Window window = getWindow();
        int bg = getResources().getColor(R.color.bg);
        int dark = getResources().getColor(R.color.text_primary);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // 6.0+ 支持深色状态栏图标，可以做成浅色背景
            window.setStatusBarColor(bg);
            int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.setNavigationBarColor(bg);
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                // 6.0~7.1 导航栏图标只能是白色，用深色底保证可见
                window.setNavigationBarColor(dark);
            }
            window.getDecorView().setSystemUiVisibility(flags);
        } else {
            // 5.x 不支持深色图标，状态栏用深橙、导航栏用深色
            window.setStatusBarColor(getResources().getColor(R.color.orange_dark));
            window.setNavigationBarColor(dark);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionState();
    }

    private boolean canInstallFromUnknownSources() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    private void refreshPermissionState() {
        boolean granted = canInstallFromUnknownSources();
        if (granted) {
            tvStatus.setText(R.string.status_on);
            tvStatus.setTextColor(getResources().getColor(R.color.green));
            tvStatusDesc.setText(R.string.status_on_desc);
            btnPermission.setText(R.string.permission_opened);
            btnPermission.setEnabled(false);
            btnPermission.setAlpha(0.55f);
        } else {
            tvStatus.setText(R.string.status_off);
            tvStatus.setTextColor(getResources().getColor(R.color.red));
            tvStatusDesc.setText(R.string.status_off_desc);
            btnPermission.setText(R.string.go_enable);
            btnPermission.setEnabled(true);
            btnPermission.setAlpha(1f);
        }
    }

    private void openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
                return;
            } catch (Exception ignored) {
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
        } catch (Exception e) {
            toast(getString(R.string.toast_open_settings_failed));
        }
    }

    /** 复制微信号 → 直接打开微信 */
    private void openWeChat() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("微信号", WECHAT_ACCOUNT));
            }
            toast(getString(R.string.toast_wechat_copied));
        } catch (Exception e) {
            toast(getString(R.string.toast_no_wechat));
        }

        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(WECHAT_PACKAGE);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } else {
                toast(getString(R.string.toast_no_wechat));
            }
        } catch (Exception e) {
            toast(getString(R.string.toast_no_wechat));
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }
}
