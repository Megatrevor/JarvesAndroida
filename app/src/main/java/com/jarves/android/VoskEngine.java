package com.jarves.android;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;

public final class VoskEngine {
    public interface Listener { void onText(String text); void onStatus(String status); void onError(Exception e); }
    private final Context context;
    private final Listener listener;
    private volatile boolean running;
    private Thread thread;
    private Model model;
    private Recognizer recognizer;
    private AudioRecord recorder;

    public VoskEngine(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    // Cada acionamento captura somente uma fala e encerra a gravação.
    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            try {
                listener.onStatus("Carregando modelo de português...");
                File modelDir = copyAssetTree("vosk-model-small-pt-0.3");
                model = new Model(modelDir.getAbsolutePath());
                listener.onStatus("Microfone ligado. Fale seu comando agora.");
                int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (min <= 0) throw new IllegalStateException("Não foi possível inicializar o áudio");
                int buffer = Math.max(min, 4096);
                recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, buffer * 2);
                recognizer = new Recognizer(model, 16000.0f);
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED)
                    throw new IllegalStateException("Microfone indisponível");
                recorder.startRecording();
                if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                    throw new IllegalStateException("Gravação do microfone não iniciou");
                listener.onStatus("Estou ouvindo. Diga seu comando.");
                byte[] data = new byte[buffer];
                while (running) {
                    int n = recorder.read(data, 0, data.length);
                    if (n < 0) throw new IllegalStateException("Falha na leitura do microfone: " + n);
                    if (n > 0 && recognizer.acceptWaveForm(data, n)) {
                        String text = extractText(recognizer.getResult());
                        if (!text.isEmpty()) {
                            listener.onText(text);
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                if (running) listener.onError(e);
            } finally {
                stopInternal();
            }
        }, "Jarves-Push-To-Talk");
        thread.start();
    }

    public void stop() {
        running = false;
        AudioRecord current = recorder;
        if (current != null) {
            try { current.stop(); } catch (Exception ignored) { }
        }
    }

    private void stopInternal() {
        running = false;
        if (recorder != null) {
            try { recorder.stop(); } catch (Exception ignored) { }
            recorder.release();
            recorder = null;
        }
        if (recognizer != null) { recognizer.close(); recognizer = null; }
        if (model != null) { model.close(); model = null; }
    }

    private String extractText(String json) {
        try {
            org.json.JSONObject result = new org.json.JSONObject(json);
            return result.optString("text", "").trim();
        } catch (Exception ignored) { return ""; }
    }

    private File copyAssetTree(String root) throws IOException {
        File out = new File(context.getFilesDir(), root);
        if (out.exists()) return out;
        copyDir(context.getAssets(), root, out);
        return out;
    }

    private void copyDir(AssetManager assets, String path, File dest) throws IOException {
        String[] children = assets.list(path);
        if (children == null || children.length == 0) {
            File parent = dest.getParentFile();
            if (parent != null) parent.mkdirs();
            try (InputStream in = assets.open(path); OutputStream out = new FileOutputStream(dest)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            return;
        }
        dest.mkdirs();
        for (String child : children) copyDir(assets, path + "/" + child, new File(dest, child));
    }
}
