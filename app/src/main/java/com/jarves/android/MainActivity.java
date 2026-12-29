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
    private static final int MIC_PERMISSION_REQUEST = 10;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 11;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("JARVES\nAssistente Android v0.4.2");
        title.setTextSize(28);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("Diga: “Jarvis, que horas são?”\nTambém: WhatsApp, YouTube, Instagram, configurações, volume e chamadas.\n\nA notificação informa o estado real do reconhecimento.");
        info.setTextSize(16);
        root.addView(info);

        Button start = new Button(this); start.setText("ATIVAR JARVES"); root.addView(start);
        Button stop = new Button(this); stop.setText("DESATIVAR"); root.addView(stop);
        Button mic = new Button(this); mic.setText("PERMITIR MICROFONE"); root.addView(mic);
        Button phone = new Button(this); phone.setText("PERMITIR CHAMADAS"); root.addView(phone);
        Button overlay = new Button(this); overlay.setText("PERMITIR SOBREPOSIÇÃO"); root.addView(overlay);
        Button access = new Button(this); access.setText("CONFIGURAR ACESSIBILIDADE"); root.addView(access);

        setContentView(root);

        start.setOnClickListener(v -> activate());
        stop.setOnClickListener(v -> stopService(new Intent(this, JarvesService.class)));
        mic.setOnClickListener(v -> requestMic());
        phone.setOnClickListener(v -> requestPhone());
        overlay.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()))));
        access.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    }

    private void activate() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestMic();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_REQUEST);
            return;
        }
        startJarvesService();
    }

    private void startJarvesService() {
        Intent i = new Intent(this, JarvesService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
    }

    private void requestMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MIC_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                activate();
            }
        } else if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            // A recusa da permissão de notificação não deve bloquear a escuta:
            // o Android ainda exige a notificação de foreground service no sistema.
            startJarvesService();
        }
    }

    private void requestPhone() {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, 12);
    }
}
