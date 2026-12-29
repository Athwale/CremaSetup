package com.android.provision;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.Objects;


public final class WelcomeActivity extends android.app.Activity {
    // TODO needs privapp-permissions-provision.xml placed in
    //  /system/etc/permissions/privapp-permissions-provision.xml inside emulator.

    public static final String ACTION_INITIAL_WAIT_COMPLETE = "provisioning_task_complete";
    public static final String ACTION_POST_WAIT_COMPLETE = "wait_task_complete";
    private String start_code = null;
    private Handler handler = null;
    private Runnable initialDelayedTask = null;
    private Runnable postDelayedTask = null;
    private final int delay = 3000;

    private final BroadcastReceiver taskCompleteReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ACTION_INITIAL_WAIT_COMPLETE.equals(intent.getAction())) {
                copy_assets();
                do_provision();
                // Wait 5 seconds to finish then disable the apk.
                handler.postDelayed(postDelayedTask, delay);
            }

            if (ACTION_POST_WAIT_COMPLETE.equals(intent.getAction())) {
                Toast.makeText(context, R.string.setup_complete, Toast.LENGTH_LONG).show();
                // Disable and kill setup wizard
                getPackageManager().setApplicationEnabledSetting(getPackageName(),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0);
                finish();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Hide buttons.
        View decorView = getWindow().getDecorView();
        int uiOptions = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        decorView.setSystemUiVisibility(uiOptions);

        // Hide status bar.
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        this.getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        // Read activity start code.
        BufferedReader reader;
        try {
            final InputStream file = getAssets().open("start_code.ptx");
            reader = new BufferedReader(new InputStreamReader(file));
            this.start_code = reader.readLine();
            file.close();
        } catch (Exception e) {
            finish();
        }

        String code = getIntent().getStringExtra("start_code");
        if (!Objects.equals(code, this.start_code)) {
            finish();
        }

        handler = new Handler(Looper.getMainLooper());

        initialDelayedTask = () -> {
            Intent completionIntent = new Intent(ACTION_INITIAL_WAIT_COMPLETE);
            sendBroadcast(completionIntent);
        };
        postDelayedTask = () -> {
            Intent completionIntent = new Intent(ACTION_POST_WAIT_COMPLETE);
            sendBroadcast(completionIntent);
        };

        setContentView(R.layout.welcome_activity);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_INITIAL_WAIT_COMPLETE);
        filter.addAction(ACTION_POST_WAIT_COMPLETE);
        registerReceiver(taskCompleteReceiver, filter, RECEIVER_EXPORTED);

        // Wait before doing the actual provisioning actions.
        handler.postDelayed(initialDelayedTask, delay);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(taskCompleteReceiver);
    }

    @Override
    public void onBackPressed() {
    }

    private void copy_assets() {
        AssetManager assetManager = getAssets();

        try {
            String[] files = assetManager.list("");
            File dow_dir = new File(getString(R.string.sdcard_download));

            assert files != null;
            for(String filename : files) {
                if (filename.endsWith(".pdf") || filename.endsWith(".epub")) {
                    File out_file = new File(dow_dir.getAbsolutePath(), filename);

                    InputStream in = assetManager.open(filename);
                    OutputStream out = new FileOutputStream(out_file);

                    byte[] buffer = new byte[1024];
                    int read;
                    while((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }

                    out.flush();
                    in.close();
                    out.close();
                    // Required for the next loop.
                    in = null;
                    out = null;
                }
            }
        } catch(IOException | NullPointerException e) {
            Toast.makeText(this, getString(R.string.copying_books_failed) + e,
                    Toast.LENGTH_LONG).show();
        }
    }

    public void do_provision() {
        try {
            // Finish device provisioning. This enables control buttons and normal operation.
            // Set device provisioned in launcher after admin so Settings and controls are not enabled too early.
            Settings.Secure.putInt(getContentResolver(), "user_setup_complete", 1);

            // Global:
            Settings.Global.putInt(getContentResolver(), "location_global_kill_switch", 1);
            Settings.Global.putInt(getContentResolver(), "netstats_enabled", 0);
            Settings.Global.putInt(getContentResolver(), "usb_mass_storage_enabled", 0);
            Settings.Global.putInt(getContentResolver(), "add_users_when_locked", 0);
            Settings.Global.putInt(getContentResolver(), "auto_wifi", 0);
            Settings.Global.putInt(getContentResolver(), "cell_on", 0);
            Settings.Global.putInt(getContentResolver(), "mobile_data", 0);
            Settings.Global.putInt(getContentResolver(), "mobile_data_always_on", 0);
            Settings.Global.putInt(getContentResolver(), "obtain_paired_device_location", 0);
            Settings.Global.putInt(getContentResolver(), "smart_replies_enabled", 0);
            Settings.Global.putInt(getContentResolver(), "assisted_gps_enabled", 0);
            Settings.Global.putInt(getContentResolver(), "user_switcher_enabled", 0);
            Settings.Global.putString(getContentResolver(), "device_name", "Device");
            Settings.Global.putString(getContentResolver(), "private_dns_mode", "hostname");
            Settings.Global.putString(getContentResolver(), "private_dns_specifier", "1dot1dot1dot1.cloudflare-dns.com");
            // Needed for settings overlay:
            Settings.Global.putInt(getContentResolver(), "settings_enable_spa", 0);

            // System:
            Settings.System.putInt(getContentResolver(), "screen_off_timeout", 300000);
            // Does not work
            Settings.System.putInt(getContentResolver(), "shutdown_timeout", 60);
            Settings.System.putInt(getContentResolver(), "wifi_off_timeout", 60);
            Settings.System.putInt(getContentResolver(), "bluetooth_off_timeout", 5);
            Settings.System.putInt(getContentResolver(), "show_password", 0);
            Settings.System.putString(getContentResolver(), "system_locales", "en-US");

            // Secure:
            // todo Generated on factory reset /data/system/users/0/settings_ssaid.xml
            // todo android_id=y6ik39kdf0
            Settings.Secure.putInt(getContentResolver(), "speak_password", 0);
            Settings.Secure.putInt(getContentResolver(), "lock_screen_allow_private_notifications", 0);
            Settings.Secure.putInt(getContentResolver(), "lock_screen_owner_info_enabled", 0);
            Settings.Secure.putInt(getContentResolver(), "lock_screen_show_notifications", 0);
            Settings.Secure.putInt(getContentResolver(), "ui_night_mode", 2);
            Settings.Secure.putInt(getContentResolver(), "clock_seconds", 1);
            Settings.Secure.putInt(getContentResolver(), "location_mode", 0);
            Settings.Secure.putInt(getContentResolver(), "media_controls_lock_screen", 0);
            Settings.Secure.putInt(getContentResolver(), "camera_extensions_fallback", 0);
            Settings.Secure.putInt(getContentResolver(), "show_zen_settings_suggestion", 0);
            Settings.Secure.putInt(getContentResolver(), "notification_history_enabled", 0);
            Settings.Secure.putInt(getContentResolver(), "screensaver_enabled", 0);
            Settings.Secure.putInt(getContentResolver(), "sleep_timeout", 300000);
            Settings.Secure.putString(getContentResolver(), "default_input_method", "rkr.simplekeyboard.inputmethod/.latin.LatinIME");
            /*
             Settings.Global.putInt(getContentResolver(), "adb_enabled", 0);
             Settings.Global.putInt(getContentResolver(), "adb_wifi_enabled", 0);
             Settings.Global.putInt(getContentResolver(), "development_settings_enabled", 0);
             Deprecated:
             Settings.Global.putInt(getContentResolver(), "require_password_to_decrypt", 1);
            */
        } catch (Exception e) {
            Toast.makeText(this, e.toString(), Toast.LENGTH_LONG).show();
        }
    }
}
