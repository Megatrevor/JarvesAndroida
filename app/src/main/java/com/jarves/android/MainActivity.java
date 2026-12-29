package com.jarves.android;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int PERMISSIONS = 10;
    private TextView status;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("JARVES\\nAssistente Android v0.5");
        title.setTextSize(28);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("Toque no botão para falar. O microfone fica desligado enquanto você não estiver usando.\\n\\nExemplos: que horas são, abrir WhatsApp, abrir YouTube, aumentar o volume.");
        info.setTextSize(16);
        root.addView(info);

        status = new TextView(this);
        status.setText("Microfone desligado.");
        status.setTextSize(16);
        root.addView(status);

        Button listen = new Button(this);
        listen.setText("🎙  FALAR COM JARVES");
        root.addView(listen);

        Button stop = new Button(this);
        stop.setText("PARAR");
        root.addView(stop);

        Button phone = new Button(this); phone.setText("PERMITIR CHAMADAS"); root.addView(phone);
        Button overlay = new Button(this); overlay.setText("PERMITIR SOBREPOSIÇÃO"); root.addView(overlay);
        Button access = new Button(this); access.setText("CONFIGURAR ACESSIBILIDADE"); root.addView(access);

        setContentView(root);

        listen.setOnClickListener(v -> requestPermissionAndListen());
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, JarvesService.class).setAction(JarvesService.ACTION_STOP));
            status.setText("Microfone desligado.");
        });
        phone.setOnClickListener(v -> requestPhone());
        overlay.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()))));
        access.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    }

    private void requestPermissionAndListen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSIONS);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERMISSIONS + 1);
            return;
        }
        startListening();
    }

    private void startListening() {
        Intent i = new Intent(this, JarvesService.class).setAction(JarvesService.ACTION_START_LISTENING);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        status.setText("Jarves está ouvindo. Fale seu comando.");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            status.setText("Permissão não concedida. O microfone continua desligado.");
            return;
        }
        if (requestCode == PERMISSIONS && Manifest.permission.RECORD_AUDIO.equals(permissions[0])) {
            requestPermissionAndListen();
        } else if (requestCode == PERMISSIONS + 1) {
            startListening();
        }
    }

    private void requestPhone() {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, PERMISSIONS + 2);
    }
}
