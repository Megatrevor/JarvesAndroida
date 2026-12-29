package com.jarves.android;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.text.SimpleDateFormat;
import java.util.*;

public class JarvesService extends Service {
    public static final String ACTION_START_LISTENING = "com.jarves.android.START_LISTENING";
    public static final String ACTION_STOP = "com.jarves.android.STOP";
    private TextToSpeech tts;
    private VoskEngine vosk;
    private boolean ttsReady = false;
    private boolean listening = false;
    private boolean finishing = false;
    private String pendingSpeech = null;
    private String pendingTaskerCommand = "";
    private NotificationManager notificationManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override public void onCreate() {
        super.onCreate();
        notificationManager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            notificationManager.createNotificationChannel(new NotificationChannel("jarves", "Jarves", NotificationManager.IMPORTANCE_LOW));
        showForeground("Aguardando comando. O microfone está desligado.");
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                configureJarvesVoice();
                ttsReady = true;
                if (pendingSpeech != null) speakNow(pendingSpeech);
            }
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { handler.post(() -> stopSelf()); }
            @Override public void onError(String id) { handler.post(() -> stopSelf()); }
        });
    }

    /**
     * Procura uma voz masculina instalada em português brasileiro.
     * Se o mecanismo TTS não identificar uma voz masculina, mantém a voz
     * pt-BR disponível e ajusta o tom e a velocidade para uma sonoridade
     * mais grave, calma e semelhante ao estilo de um assistente tecnológico.
     */
    private void configureJarvesVoice() {
        if (tts == null) return;
        int languageResult = tts.setLanguage(new Locale("pt", "BR"));
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(new Locale("pt"));
        }

        try {
            Voice bestMaleVoice = null;
            Set<Voice> available = tts.getVoices();
            if (available != null) {
                for (Voice voice : available) {
                    Locale locale = voice.getLocale();
                    if (locale == null || !"pt".equalsIgnoreCase(locale.getLanguage())) continue;
                    String country = locale.getCountry();
                    if (!"BR".equalsIgnoreCase(country)) continue;
                    String name = voice.getName().toLowerCase(Locale.ROOT);
                    if (name.contains("male") || name.contains("masculino") || name.contains("homem")) {
                        if (bestMaleVoice == null || voice.getQuality() > bestMaleVoice.getQuality()) {
                            bestMaleVoice = voice;
                        }
                    }
                }
            }
            if (bestMaleVoice != null) tts.setVoice(bestMaleVoice);
        } catch (Exception ignored) {
            // A seleção de voz varia conforme o mecanismo TTS instalado.
        }

        // Tom mais grave e fala ligeiramente mais pausada.
        tts.setPitch(0.82f);
        tts.setSpeechRate(0.92f);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopListening();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_START_LISTENING.equals(action)) {
            if (!listening && !finishing) startListening();
            return START_NOT_STICKY;
        }
        if ("TASKER_COMMAND".equals(action)) {
            pendingTaskerCommand = intent.getStringExtra("command");
            if (pendingTaskerCommand != null && !pendingTaskerCommand.trim().isEmpty()) {
                executeCommand(pendingTaskerCommand.trim().toLowerCase(Locale.ROOT));
            } else stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void startListening() {
        listening = true;
        showForeground("Carregando reconhecimento de voz...");
        vosk = new VoskEngine(this, new VoskEngine.Listener() {
            public void onText(String text) {
                handler.post(() -> {
                    listening = false;
                    if (vosk != null) { vosk.stop(); vosk = null; }
                    updateStatus("Comando reconhecido. Respondendo...");
                    handleSpeech(text);
                });
            }
            public void onStatus(String status) {
                handler.post(() -> updateStatus(status));
            }
            public void onError(Exception e) {
                handler.post(() -> {
                    listening = false;
                    updateStatus("Não foi possível ouvir: " + e.getMessage());
                    speak("Não consegui acessar o microfone. Verifique a permissão e tente novamente.");
                });
            }
        });
        vosk.start();
    }

    private void stopListening() {
        listening = false;
        if (vosk != null) { vosk.stop(); vosk = null; }
    }

    private void handleSpeech(String raw) {
        String text = raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{Nd} ]", " ").replaceAll("\\s+", " ").trim();
        text = text.replaceFirst("^(jarves|jarvis)\\s*", "").trim();
        if (text.isEmpty()) speak("Não entendi o que você disse. Toque no botão e fale novamente.");
        else executeCommand(text);
    }

    private void executeCommand(String c) {
        if (c.contains("hora") || c.contains("horas")) {
            String h = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
            speak("Agora são " + h);
        } else if (c.contains("whatsapp")) openPackage("com.whatsapp", "WhatsApp");
        else if (c.contains("youtube")) openPackage("com.google.android.youtube", "YouTube");
        else if (c.contains("instagram")) openPackage("com.instagram.android", "Instagram");
        else if (c.contains("facebook")) openPackage("com.facebook.katana", "Facebook");
        else if (c.contains("configurações") || c.contains("configuracoes") || c.contains("configuração")) {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            speak("Abrindo as configurações.");
        } else if (c.contains("aumenta o volume") || c.contains("aumentar o volume")) {
            ((AudioManager)getSystemService(AUDIO_SERVICE)).adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            speak("Volume aumentado.");
        } else if (c.contains("diminui o volume") || c.contains("diminuir o volume")) {
            ((AudioManager)getSystemService(AUDIO_SERVICE)).adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            speak("Volume diminuído.");
        } else if (c.contains("silêncio") || c.contains("silencio")) {
            ((AudioManager)getSystemService(AUDIO_SERVICE)).adjustVolume(AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            speak("Som silenciado.");
        } else if (c.matches(".*(ligar|ligue|chamar|chame).*\\\\d{8,}.*")) {
            String n = c.replaceAll("\\D", "");
            if (n.length() >= 8) call(n); else speak("Não consegui identificar o número.");
        } else {
            speak("Esse comando ainda não está cadastrado no Jarves. Posso executar os comandos que já foram programados. Em uma próxima atualização, poderei receber novos comandos.");
        }
    }

    private void openPackage(String pkg, String name) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            speak("Abrindo " + name + ".");
        } else speak(name + " não está instalado.");
    }

    private void call(String n) {
        if (checkSelfPermission("android.permission.CALL_PHONE") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            speak("A permissão para chamadas não foi concedida.");
            return;
        }
        Intent i = new Intent(Intent.ACTION_CALL, android.net.Uri.parse("tel:" + n));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        speak("Iniciando a chamada.");
    }

    private void showForeground(String status) {
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "jarves") : new Notification.Builder(this);
        Notification n = nb.setContentTitle("Jarves").setContentText(status)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(10, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(10, n);
    }

    private void updateStatus(String status) {
        if (notificationManager == null) return;
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "jarves") : new Notification.Builder(this);
        Notification n = nb.setContentTitle("Jarves").setContentText(status)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).build();
        notificationManager.notify(10, n);
    }

    private void speak(String message) {
        finishing = true;
        listening = false;
        if (vosk != null) { vosk.stop(); vosk = null; }
        updateStatus("Respondendo por voz...");
        pendingSpeech = message;
        if (ttsReady && tts != null) speakNow(message);
    }

    private void speakNow(String message) {
        pendingSpeech = null;
        if (tts == null) { stopSelf(); return; }
        int result = tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarves-response");
        if (result == TextToSpeech.ERROR) handler.postDelayed(() -> stopSelf(), 1000);
    }

    @Override public void onDestroy() {
        stopListening();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
