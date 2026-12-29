package com.jarves.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class JarvesService extends Service {
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingSpeech;
    private VoskEngine vosk;
    private boolean waitingCommand = false;
    private String pendingTaskerCommand = "";
    private NotificationManager notificationManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean startBeepPlayed = false;

    @Override public void onCreate() {
        super.onCreate();
        notificationManager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            notificationManager.createNotificationChannel(
                    new NotificationChannel("jarves", "Jarves", NotificationManager.IMPORTANCE_LOW)
            );
        }

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "jarves")
                : new Notification.Builder(this);
        Notification notification = builder
                .setContentTitle("Jarves iniciando")
                .setContentText("Preparando o reconhecimento de voz...")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(10, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(10, notification);
        }

        tts = new TextToSpeech(this, result -> mainHandler.post(() -> {
            if (result == TextToSpeech.SUCCESS) {
                int languageResult = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = languageResult != TextToSpeech.LANG_MISSING_DATA
                        && languageResult != TextToSpeech.LANG_NOT_SUPPORTED;
                if (ttsReady && pendingSpeech != null) {
                    String message = pendingSpeech;
                    pendingSpeech = null;
                    speak(message);
                } else if (!ttsReady) {
                    updateStatus("Voz indisponível: instale dados de português no mecanismo de voz.");
                }
            } else {
                updateStatus("Mecanismo de voz não inicializou.");
            }
        }));

        vosk = new VoskEngine(this, new VoskEngine.Listener() {
            @Override public void onText(String text) {
                mainHandler.post(() -> handleSpeech(text));
            }

            @Override public void onStatus(String status) {
                mainHandler.post(() -> {
                    updateStatus(status);
                    if ("JARVES ouvindo. Diga Jarvis.".equals(status) && !startBeepPlayed) {
                        startBeepPlayed = true;
                        playTone(ToneGenerator.TONE_PROP_BEEP, 180);
                    }
                    if ("Escuta encerrada.".equals(status)) startBeepPlayed = false;
                });
            }

            @Override public void onError(Exception error) {
                mainHandler.post(() -> {
                    updateStatus("ERRO: " + safeMessage(error));
                    playTone(ToneGenerator.TONE_PROP_NACK, 350);
                    speak("Não consegui iniciar ou manter a escuta. " + safeMessage(error));
                });
            }
        });
        vosk.start();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "TASKER_COMMAND".equals(intent.getAction())) {
            pendingTaskerCommand = intent.getStringExtra("command");
        }
        if (pendingTaskerCommand != null && !pendingTaskerCommand.trim().isEmpty()) {
            String command = pendingTaskerCommand.trim();
            pendingTaskerCommand = "";
            executeCommand(command.toLowerCase(Locale.ROOT));
        }
        return START_STICKY;
    }

    private void handleSpeech(String raw) {
        String text = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{Nd} ]", " ")
                .replaceAll("\\s+", " ")
                .trim();

        String wakeWord = text.contains("jarves") ? "jarves"
                : (text.contains("jarvis") ? "jarvis" : null);

        if (wakeWord != null) {
            String command = text.substring(text.indexOf(wakeWord) + wakeWord.length()).trim();
            if (!waitingCommand) {
                waitingCommand = true;
                playTone(ToneGenerator.TONE_PROP_ACK, 140);
                updateStatus("Palavra Jarvis reconhecida. Aguardando comando...");
            }
            if (!command.isEmpty()) {
                waitingCommand = false;
                executeCommand(command);
            }
        } else if (waitingCommand && !text.isEmpty()) {
            waitingCommand = false;
            executeCommand(text);
        }
    }

    private void executeCommand(String command) {
        if (command.contains("hora") || command.contains("horas")) {
            String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
            speak("Agora são " + time);
        } else if (command.contains("whatsapp")) {
            openPackage("com.whatsapp", "WhatsApp");
        } else if (command.contains("youtube")) {
            openPackage("com.google.android.youtube", "YouTube");
        } else if (command.contains("instagram")) {
            openPackage("com.instagram.android", "Instagram");
        } else if (command.contains("facebook")) {
            openPackage("com.facebook.katana", "Facebook");
        } else if (command.contains("configurações") || command.contains("configuracoes")
                || command.contains("configuração")) {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            speak("Abrindo as configurações.");
        } else if (command.contains("aumenta o volume") || command.contains("aumentar o volume")) {
            ((AudioManager) getSystemService(AUDIO_SERVICE))
                    .adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            speak("Volume aumentado.");
        } else if (command.contains("diminui o volume") || command.contains("diminuir o volume")) {
            ((AudioManager) getSystemService(AUDIO_SERVICE))
                    .adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            speak("Volume diminuído.");
        } else if (command.contains("silêncio") || command.contains("silencio")) {
            ((AudioManager) getSystemService(AUDIO_SERVICE))
                    .adjustVolume(AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            speak("Som silenciado.");
        } else if (command.matches(".*(ligar|ligue|chamar|chame).*\\d{8,}.*")) {
            String number = command.replaceAll("\\D", "");
            if (number.length() >= 8) call(number);
            else speak("Não consegui identificar o número.");
        } else {
            speak("Ainda não tenho esse comando. Posso receber novos comandos pelo Tasker.");
        }
    }

    private void openPackage(String packageName, String label) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            speak("Abrindo " + label + ".");
        } else {
            speak(label + " não está instalado.");
        }
    }

    private void call(String number) {
        if (checkSelfPermission("android.permission.CALL_PHONE") != PackageManager.PERMISSION_GRANTED) {
            speak("A permissão para chamadas não foi concedida.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CALL, android.net.Uri.parse("tel:" + number));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        speak("Iniciando a chamada.");
    }

    private void updateStatus(String status) {
        if (notificationManager == null) return;
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "jarves")
                : new Notification.Builder(this);
        Notification notification = builder
                .setContentTitle("Jarves")
                .setContentText(status)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build();
        notificationManager.notify(10, notification);
    }

    private void playTone(int tone, int durationMs) {
        mainHandler.post(() -> {
            final ToneGenerator generator = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70);
            generator.startTone(tone, durationMs);
            mainHandler.postDelayed(generator::release, durationMs + 100L);
        });
    }

    private void speak(String message) {
        if (tts == null || !ttsReady) {
            pendingSpeech = message;
            return;
        }
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarves");
    }

    private String safeMessage(Exception error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? error.getClass().getSimpleName()
                : message;
    }

    @Override public void onDestroy() {
        if (vosk != null) vosk.stop();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
