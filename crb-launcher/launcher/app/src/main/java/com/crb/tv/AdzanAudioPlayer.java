package com.crb.tv;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * Pemutar Suara Adzan Otomatis untuk CleanYourTV Launcher (Kota Cirebon).
 * Perbaikan penuh untuk Android TV (Xiaomi Mi TV / Smart TV):
 * 1. Menghasilkan file standar RIFF WAVE (.wav) 16-bit PCM untuk Melodi Adzan Maqam Hijaz
 *    dan memutarnya melalui MediaPlayer bawaan Android TV (serta fallback AudioTrack MODE_STATIC),
 *    sehingga 100% terdengar jelas melalui speaker TV / HDMI.
 * 2. Mendukung file MP3/WAV Adzan kustom dari memori internal bila tersedia.
 */
public final class AdzanAudioPlayer {

    public interface OnAdzanListener {
        void onLafadzChanged(String arabicTranslit, String indonesianMeaning);
        void onAdzanFinished();
    }

    private MediaPlayer mediaPlayer;
    private AudioTrack staticTrack;
    private volatile boolean isPlaying = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable finishRunnable = new Runnable() {
        @Override
        public void run() {
            if (isPlaying) {
                OnAdzanListener l = activeListener;
                stop();
                if (l != null) {
                    l.onAdzanFinished();
                }
            }
        }
    };
    private OnAdzanListener activeListener;

    public synchronized boolean isPlaying() {
        return isPlaying;
    }

    public synchronized void stop() {
        isPlaying = false;
        activeListener = null;
        mainHandler.removeCallbacksAndMessages(null);
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
        if (staticTrack != null) {
            try {
                staticTrack.stop();
            } catch (Exception ignored) {
            }
            try {
                staticTrack.release();
            } catch (Exception ignored) {
            }
            staticTrack = null;
        }
    }

    public File findAvailableCustomAdzanFile(Context context, String configuredPath) {
        if (configuredPath != null && !configuredPath.trim().isEmpty()) {
            File f = new File(configuredPath.trim());
            if (f.exists() && f.isFile() && f.length() > 1024) {
                return f;
            }
        }
        File internalDir = new File(context.getFilesDir(), "adzan");
        if (internalDir.exists() && internalDir.isDirectory()) {
            File[] files = internalDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.length() > 1024 && !f.getName().startsWith("synth_")) {
                        return f;
                    }
                }
            }
        }
        try {
            File extRoot = Environment.getExternalStorageDirectory();
            if (extRoot != null) {
                String[] candidates = new String[]{
                        "Download/adzan.mp3",
                        "Download/Adzan.mp3",
                        "Download/adzan.wav",
                        "Music/adzan.mp3",
                        "adzan.mp3"
                };
                for (String rel : candidates) {
                    File f = new File(extRoot, rel);
                    if (f.exists() && f.isFile() && f.length() > 1024) {
                        return f;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public synchronized void playAdzan(
            final Context context,
            final String prayerName,
            final String customAdzanPath,
            final OnAdzanListener listener) {
        stop();
        isPlaying = true;
        activeListener = listener;

        ensureTvAudioVolumeAudible(context);

        final File customFile = findAvailableCustomAdzanFile(context, customAdzanPath);
        if (customFile != null) {
            if (playFileWithMediaPlayer(context, customFile, listener)) {
                if (listener != null) {
                    listener.onLafadzChanged(
                            "Allahu Akbar, Allahu Akbar",
                            "Memutar Audio Adzan " + prayerName + " (" + customFile.getName() + ")"
                    );
                }
                return;
            }
        }

        // Bangun file WAV Melodi Adzan Maqam Hijaz bawaan di background thread lalu putar via MediaPlayer
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final boolean isSubuh = (prayerName != null && prayerName.toLowerCase().contains("subuh"));
                    final File wavFile = ensureSynthesizedHijazWavFile(context, isSubuh);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isPlaying) return;
                            scheduleLafadzTimeline(prayerName, isSubuh, listener);
                            boolean ok = false;
                            if (wavFile != null && wavFile.exists()) {
                                ok = playFileWithMediaPlayer(context, wavFile, listener);
                            }
                            if (!ok) {
                                // Cadangan langsung menggunakan AudioTrack MODE_STATIC jika MediaPlayer gagal
                                playWithStaticAudioTrackFallback(wavFile, listener);
                            }
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        }, "AdzanWavBuilder").start();
    }

    private void ensureTvAudioVolumeAudible(Context context) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.requestAudioFocus(
                        null,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                );
                int curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                int maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                if (curVol <= 0 && maxVol > 0) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(1, maxVol / 3), 0);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private boolean playFileWithMediaPlayer(Context context, File audioFile, final OnAdzanListener listener) {
        FileInputStream fis = null;
        try {
            mediaPlayer = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setLegacyStreamType(AudioManager.STREAM_MUSIC)
                        .build());
            } else {
                mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
            }

            fis = new FileInputStream(audioFile);
            mediaPlayer.setDataSource(fis.getFD());
            mediaPlayer.setVolume(1.0f, 1.0f);
            mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    stop();
                    if (listener != null) {
                        listener.onAdzanFinished();
                    }
                }
            });
            mediaPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    return false;
                }
            });
            mediaPlayer.prepare();
            mediaPlayer.start();
            return true;
        } catch (Exception e) {
            if (mediaPlayer != null) {
                try {
                    mediaPlayer.release();
                } catch (Exception ignored) {
                }
                mediaPlayer = null;
            }
            return false;
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void playWithStaticAudioTrackFallback(File wavFile, final OnAdzanListener listener) {
        if (wavFile == null || !wavFile.exists()) return;
        FileInputStream fis = null;
        try {
            int fileLen = (int) wavFile.length();
            if (fileLen <= 44) return;
            int pcmBytesLen = fileLen - 44;
            byte[] pcmData = new byte[pcmBytesLen];
            fis = new FileInputStream(wavFile);
            long skipped = fis.skip(44);
            if (skipped < 44) return;
            int offset = 0;
            while (offset < pcmBytesLen) {
                int r = fis.read(pcmData, offset, pcmBytesLen - offset);
                if (r <= 0) break;
                offset += r;
            }

            int sampleRate = 22050;
            AudioTrack track = new AudioTrack(
                    AudioManager.STREAM_MUSIC,
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    pcmBytesLen,
                    AudioTrack.MODE_STATIC
            );
            track.write(pcmData, 0, pcmBytesLen);
            staticTrack = track;
            track.play();

            long durationMs = (pcmBytesLen / 2L) * 1000L / sampleRate;
            mainHandler.postDelayed(finishRunnable, durationMs + 300L);
        } catch (Exception ignored) {
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void scheduleLafadzTimeline(final String prayerName, boolean isSubuh, final OnAdzanListener listener) {
        if (listener == null) return;

        postLafadzAt(0L,
                "Allahu Akbar, Allahu Akbar",
                "Allah Maha Besar, Allah Maha Besar");
        postLafadzAt(6800L,
                "Asyhadu alla ilaha illallah",
                "Aku bersaksi bahwa tiada Tuhan selain Allah");
        postLafadzAt(13500L,
                "Asyhadu anna Muhammadar Rasulullah",
                "Aku bersaksi bahwa Nabi Muhammad adalah utusan Allah");
        postLafadzAt(20500L,
                "Hayya 'alash sholah",
                "Marilah mendirikan sholat (" + prayerName + ")");
        postLafadzAt(26800L,
                "Hayya 'alal falah",
                "Marilah meraih kemenangan");

        long nextMs = 33000L;
        if (isSubuh) {
            postLafadzAt(nextMs,
                    "Ash-sholatu khoirum minan naum",
                    "Sholat itu lebih baik daripada tidur");
            nextMs += 5800L;
        }
        postLafadzAt(nextMs,
                "Allahu Akbar, Allahu Akbar - La ilaha illallah",
                "Allah Maha Besar - Tiada Tuhan selain Allah");
    }

    private void postLafadzAt(long delayMs, final String arab, final String meaning) {
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isPlaying && activeListener != null) {
                    activeListener.onLafadzChanged(arab, meaning);
                }
            }
        }, delayMs);
    }

    /**
     * Membangun file standar RIFF WAVE (.wav) berisi Melodi Adzan Maqam Hijaz
     * dengan harmonik vokal hangat dan gema masjid lembut.
     */
    private File ensureSynthesizedHijazWavFile(Context context, boolean isSubuh) {
        File dir = new File(context.getFilesDir(), "adzan");
        if (!dir.exists()) dir.mkdirs();
        File outWav = new File(dir, isSubuh ? "synth_adzan_subuh_v2.wav" : "synth_adzan_hijaz_v2.wav");
        if (outWav.exists() && outWav.length() > 100000) {
            return outWav;
        }

        final int sampleRate = 22050;
        ByteArrayOutputStream pcmOut = new ByteArrayOutputStream(sampleRate * 80);

        // Nada Maqam Hijaz (Root D4 = 293.66 Hz):
        // D4=293.66, Eb4=311.13, F#4=369.99, G4=392.00, A4=440.00, Bb4=466.16, C5=523.25, D5=587.33
        final double D4 = 293.66;
        final double Eb4 = 311.13;
        final double Fs4 = 369.99;
        final double G4 = 392.00;
        final double A4 = 440.00;
        final double Bb4 = 466.16;
        final double D5 = 587.33;

        // 1. Takbir: Allahu Akbar, Allahu Akbar
        appendPhrasePcm(pcmOut, sampleRate, new double[]{
                D4, 0.45, G4, 0.55, A4, 0.95, G4, 0.45, Fs4, 0.50, G4, 1.15,
                0.0, 0.25,
                G4, 0.45, A4, 0.65, Bb4, 0.65, A4, 0.55, G4, 0.55, Fs4, 0.50, Eb4, 0.45, D4, 1.40,
                0.0, 0.45
        });

        // 2. Asyhadu alla ilaha illallah
        appendPhrasePcm(pcmOut, sampleRate, new double[]{
                D4, 0.45, Eb4, 0.50, Fs4, 0.70, G4, 0.90, A4, 0.75, G4, 0.55, Fs4, 0.65, Eb4, 0.50, D4, 1.35,
                0.0, 0.45
        });

        // 3. Asyhadu anna Muhammadar Rasulullah
        appendPhrasePcm(pcmOut, sampleRate, new double[]{
                G4, 0.50, A4, 0.75, Bb4, 0.70, A4, 0.65, D5, 0.90, A4, 0.65, G4, 0.55, Fs4, 0.55, G4, 1.40,
                0.0, 0.45
        });

        // 4. Hayya 'alash sholah
        appendPhrasePcm(pcmOut, sampleRate, new double[]{
                G4, 0.50, A4, 0.75, Bb4, 0.85, A4, 0.65, G4, 0.60, Fs4, 0.65, G4, 1.35,
                0.0, 0.45
        });

        // 5. Hayya 'alal falah
        appendPhrasePcm(pcmOut, sampleRate, new double[]{
                A4, 0.55, Bb4, 0.70, A4, 0.60, G4, 0.55, Fs4, 0.55, Eb4, 0.55, D4, 1.40,
                0.0, 0.45
        });

        // 6. Khusus Subuh: Ash-sholatu khoirum minan naum
        if (isSubuh) {
            appendPhrasePcm(pcmOut, sampleRate, new double[]{
                    G4, 0.55, A4, 0.70, G4, 0.60, Fs4, 0.60, Eb4, 0.55, D4, 1.35,
                    0.0, 0.45
            });
        }

        // 7. Penutup: Allahu Akbar, Allahu Akbar - La ilaha illallah
        appendPhrasePcm(pcmOut, sampleRate, new double[]{
                D4, 0.45, G4, 0.55, A4, 0.80, G4, 0.55, Fs4, 0.50, G4, 0.95,
                0.0, 0.25,
                G4, 0.55, Fs4, 0.60, Eb4, 0.60, D4, 1.75
        });

        byte[] rawPcm = pcmOut.toByteArray();
        // Tambahkan efek gema (reverb) ruang masjid agar terdengar merdu dan alami
        applyGentleEcho(rawPcm, sampleRate);

        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(outWav);
            writeWavHeader(fos, rawPcm.length, sampleRate, 1, 16);
            fos.write(rawPcm);
            fos.flush();
            return outWav;
        } catch (Exception e) {
            return null;
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void appendPhrasePcm(ByteArrayOutputStream out, int sampleRate, double[] pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            double freq = pairs[i];
            double durSec = pairs[i + 1];
            int totalSamples = (int) (sampleRate * durSec);
            if (freq <= 1.0) {
                for (int s = 0; s < totalSamples; s++) {
                    out.write(0);
                    out.write(0);
                }
                continue;
            }

            int attack = Math.min(totalSamples / 5, (int) (sampleRate * 0.055));
            int release = Math.min(totalSamples / 4, (int) (sampleRate * 0.11));

            for (int s = 0; s < totalSamples; s++) {
                double t = (double) s / sampleRate;
                double vibrato = 1.0 + 0.0075 * Math.sin(2.0 * Math.PI * 5.4 * t);
                double f = freq * vibrato;

                // Harmonik vokal Maqam Hijaz yang kaya dan jelas di speaker TV
                double wave = 0.58 * Math.sin(2.0 * Math.PI * f * t)
                        + 0.25 * Math.sin(2.0 * Math.PI * (f * 2.0) * t)
                        + 0.12 * Math.sin(2.0 * Math.PI * (f * 3.0) * t)
                        + 0.05 * Math.sin(2.0 * Math.PI * (f * 4.0) * t);

                double env = 1.0;
                if (s < attack && attack > 0) {
                    env = (double) s / attack;
                } else if (s > totalSamples - release && release > 0) {
                    env = (double) (totalSamples - s) / release;
                }

                short sample = (short) (wave * env * 22000);
                out.write(sample & 0xFF);
                out.write((sample >> 8) & 0xFF);
            }
        }
    }

    private void applyGentleEcho(byte[] pcmBytes, int sampleRate) {
        int delaySamples = (int) (sampleRate * 0.14); // 140ms echo
        int delayBytes = delaySamples * 2;
        for (int i = delayBytes; i + 1 < pcmBytes.length; i += 2) {
            short cur = (short) ((pcmBytes[i] & 0xFF) | (pcmBytes[i + 1] << 8));
            short prev = (short) ((pcmBytes[i - delayBytes] & 0xFF) | (pcmBytes[i - delayBytes + 1] << 8));
            int mixed = (int) (cur * 0.78f + prev * 0.28f);
            if (mixed > 32760) mixed = 32760;
            if (mixed < -32760) mixed = -32760;
            pcmBytes[i] = (byte) (mixed & 0xFF);
            pcmBytes[i + 1] = (byte) ((mixed >> 8) & 0xFF);
        }
    }

    private void writeWavHeader(
            FileOutputStream out, int pcmDataBytes, int sampleRate, int channels, int bitsPerSample)
            throws Exception {
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        int totalDataLen = pcmDataBytes + 36;

        byte[] header = new byte[44];
        header[0] = 'R'; header[1] = 'I'; header[2] = 'F'; header[3] = 'F';
        header[4] = (byte) (totalDataLen & 0xff);
        header[5] = (byte) ((totalDataLen >> 8) & 0xff);
        header[6] = (byte) ((totalDataLen >> 16) & 0xff);
        header[7] = (byte) ((totalDataLen >> 24) & 0xff);
        header[8] = 'W'; header[9] = 'A'; header[10] = 'V'; header[11] = 'E';
        header[12] = 'f'; header[13] = 'm'; header[14] = 't'; header[15] = ' ';
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0;
        header[20] = 1; header[21] = 0; // PCM = 1
        header[22] = (byte) channels; header[23] = 0;
        header[24] = (byte) (sampleRate & 0xff);
        header[25] = (byte) ((sampleRate >> 8) & 0xff);
        header[26] = (byte) ((sampleRate >> 16) & 0xff);
        header[27] = (byte) ((sampleRate >> 24) & 0xff);
        header[28] = (byte) (byteRate & 0xff);
        header[29] = (byte) ((byteRate >> 8) & 0xff);
        header[30] = (byte) ((byteRate >> 16) & 0xff);
        header[31] = (byte) ((byteRate >> 24) & 0xff);
        header[32] = (byte) blockAlign; header[33] = 0;
        header[34] = (byte) bitsPerSample; header[35] = 0;
        header[36] = 'd'; header[37] = 'a'; header[38] = 't'; header[39] = 'a';
        header[40] = (byte) (pcmDataBytes & 0xff);
        header[41] = (byte) ((pcmDataBytes >> 8) & 0xff);
        header[42] = (byte) ((pcmDataBytes >> 16) & 0xff);
        header[43] = (byte) ((pcmDataBytes >> 24) & 0xff);
        out.write(header, 0, 44);
    }
}
