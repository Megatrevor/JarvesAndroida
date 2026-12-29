package com.jarves.android;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public final class VoskEngine {
    public interface Listener {
        void onText(String text);
        void onStatus(String status);
        void onError(Exception e);
    }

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

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(this::runRecognition, "Jarves-Vosk");
        thread.start();
    }

    private void runRecognition() {
        boolean failed = false;
        try {
            listener.onStatus("Carregando modelo de português...");
            File modelDir = copyAssetTree("vosk-model-small-pt-0.3");
            if (!new File(modelDir, "am/final.mdl").isFile()) {
                throw new IOException("Modelo de português incompleto ou ausente.");
            }

            model = new Model(modelDir.getAbsolutePath());
            listener.onStatus("Modelo carregado. Preparando microfone...");

            int minBuffer = AudioRecord.getMinBufferSize(
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
            );
            if (minBuffer == AudioRecord.ERROR || minBuffer == AudioRecord.ERROR_BAD_VALUE) {
                throw new IOException("O Android não conseguiu preparar o buffer do microfone. Código: " + minBuffer);
            }

            int bufferBytes = Math.max(minBuffer, 8192);
            recorder = new AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes * 2
            );

            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IOException("AudioRecord não foi inicializado. Verifique a permissão do microfone.");
            }

            recognizer = new Recognizer(model, 16000.0f);
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IOException("O Android não iniciou a gravação do microfone.");
            }

            listener.onStatus("JARVES ouvindo. Diga Jarvis.");
            byte[] data = new byte[bufferBytes];

            while (running) {
                int count = recorder.read(data, 0, data.length, AudioRecord.READ_BLOCKING);

                if (count > 0) {
                    boolean isFinal = recognizer.acceptWaveForm(data, count);
                    String json = isFinal ? recognizer.getResult() : recognizer.getPartialResult();
                    String text = extractText(json, isFinal);

                    if (!text.isEmpty()) {
                        String normalized = text.toLowerCase(Locale.ROOT);
                        if (isFinal || normalized.contains("jarves") || normalized.contains("jarvis")) {
                            listener.onText(text);
                        }
                    }
                } else if (count < 0) {
                    if (!running) break;
                    throw new IOException("Falha ao ler o microfone. Código AudioRecord: " + count);
                }
            }
        } catch (Exception e) {
            if (running) {
                failed = true;
                listener.onError(e);
            }
        } finally {
            running = false;
            releaseResources();
            if (!failed) listener.onStatus("Escuta encerrada.");
        }
    }

    public synchronized void stop() {
        running = false;
        AudioRecord current = recorder;
        if (current != null) {
            try {
                current.stop();
            } catch (IllegalStateException ignored) {
                // A thread de reconhecimento pode já ter encerrado a gravação.
            }
        }
    }

    private synchronized void releaseResources() {
        if (recorder != null) {
            try {
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop();
            } catch (Exception ignored) {
            }
            try {
                recorder.release();
            } catch (Exception ignored) {
            }
            recorder = null;
        }
        if (recognizer != null) {
            recognizer.close();
            recognizer = null;
        }
        if (model != null) {
            model.close();
            model = null;
        }
    }

    private String extractText(String json, boolean isFinal) throws Exception {
        JSONObject object = new JSONObject(json);
        return object.optString(isFinal ? "text" : "partial", "").trim();
    }

    private File copyAssetTree(String root) throws IOException {
        File output = new File(context.getFilesDir(), root);
        if (new File(output, "am/final.mdl").isFile()) return output;
        if (output.exists()) deleteRecursively(output);
        copyDirectory(context.getAssets(), root, output);
        if (!new File(output, "am/final.mdl").isFile()) {
            throw new IOException("O modelo Vosk não foi encontrado nos arquivos do aplicativo.");
        }
        return output;
    }

    private void copyDirectory(AssetManager assets, String path, File destination) throws IOException {
        String[] children = assets.list(path);
        if (children == null || children.length == 0) {
            File parent = destination.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Não foi possível criar a pasta do modelo.");
            }
            try (InputStream input = assets.open(path); OutputStream output = new FileOutputStream(destination)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            return;
        }

        if (!destination.exists() && !destination.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta " + destination.getName());
        }
        for (String child : children) {
            copyDirectory(assets, path + "/" + child, new File(destination, child));
        }
    }

    private void deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        if (!file.delete()) throw new IllegalStateException("Não foi possível remover arquivo incompleto do modelo.");
    }
}
