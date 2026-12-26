package com.pengz.vpet;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.SoundPool;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.util.HashMap;
import java.util.Map;

public class SoundEngine {

    public static final int VOL_MUTE = 0;
    public static final int VOL_LOW = 1;
    public static final int VOL_LOUD = 2;

    private final Context context;
    private final SoundPool soundPool;
    private final Map<String, Integer> soundIds = new HashMap<>();
    private final Vibrator vibrator;
    private int volumeLevel = VOL_LOUD;
    private volatile boolean marchPlaying = false;

    private static final String[] WAV_NAMES = {
        "alarm", "angry", "attack", "attackHit", "battle", "boot",
        "cancel", "champion", "click", "compatible", "confirm", "death",
        "eat", "error", "evolve", "happy", "hatch", "jogress",
        "largePoop", "lastBite", "lose", "menu", "poop", "refuse",
        "reward", "scroll", "select", "smallPoop", "startBattle",
        "strongAttack", "strongHit", "trainhit", "wash", "win"
    };

    public SoundEngine(Context ctx) {
        this(ctx, false);
    }

    public SoundEngine(Context ctx, boolean headless) {
        this.context = ctx.getApplicationContext();
        if (headless) {
            this.soundPool = null;
            this.vibrator = null;
            return;
        }
        AudioAttributes attrs = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();
        this.soundPool = new SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build();
        this.vibrator = (Vibrator) this.context.getSystemService(Context.VIBRATOR_SERVICE);

        for (String name : WAV_NAMES) {
            try {
                AssetFileDescriptor afd = this.context.getAssets().openFd("sounds/" + name + ".wav");
                int id = soundPool.load(afd, 1);
                soundIds.put(name, id);
                afd.close();
            } catch (Exception ignored) {
            }
        }
    }

    public void setVolumeLevel(int level) {
        this.volumeLevel = Math.max(VOL_MUTE, Math.min(VOL_LOUD, level));
    }

    public int getVolumeLevel() {
        return volumeLevel;
    }

    public void toggleMute() {
        if (volumeLevel == VOL_MUTE) {
            volumeLevel = VOL_LOUD;
        } else {
            volumeLevel = VOL_MUTE;
        }
    }

    public void play(String name) {
        if (soundPool == null || volumeLevel == VOL_MUTE) return;
        Integer id = soundIds.get(name);
        if (id != null) {
            float gain = (volumeLevel == VOL_LOUD) ? 0.95f : 0.32f;
            soundPool.play(id, gain, gain, 1, 0, 1.0f);
        }
    }

    public void hapticClick(int ms) {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Plays the classic 8-bit piezo Godzilla March motif when a Random Encounter triggers,
     * faithful to the Digimon Pendulum COLOR Godzilla Edition buzzer theme.
     */
    public void playGodzillaEncounterTheme() {
        if (soundPool == null) return;
        if (volumeLevel == VOL_MUTE || marchPlaying) {
            hapticClick(90);
            return;
        }
        marchPlaying = true;
        final float amp = (volumeLevel == VOL_LOUD) ? 0.35f : 0.14f;
        new Thread(() -> {
            try {
                // Classic Akira Ifukube Godzilla March motif (C5-B4-A4 x3, then C5-B4-A4-G4-A4-B4-C5-B4-A4)
                int[][] notes = {
                    {523, 150}, {494, 150}, {440, 320}, {0, 70},
                    {523, 150}, {494, 150}, {440, 320}, {0, 70},
                    {523, 140}, {494, 140}, {440, 180}, {392, 160},
                    {440, 160}, {494, 160}, {523, 160}, {494, 160}, {440, 360}
                };
                int sampleRate = 22050;
                int totalSamples = 0;
                for (int[] n : notes) totalSamples += (sampleRate * n[1]) / 1000;
                short[] pcm = new short[totalSamples];
                int pos = 0;
                for (int[] n : notes) {
                    int freq = n[0];
                    int count = (sampleRate * n[1]) / 1000;
                    for (int i = 0; i < count && pos < pcm.length; i++) {
                        if (freq == 0 || i > count - 280) {
                            pcm[pos++] = 0;
                        } else {
                            int period = sampleRate / freq;
                            short val = ((i % period) < (period / 2)) ? (short) (32767 * amp) : (short) (-32767 * amp);
                            pcm[pos++] = val;
                        }
                    }
                }
                AudioTrack track = new AudioTrack(
                    new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                    new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    pcm.length * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                );
                track.write(pcm, 0, pcm.length);
                track.play();
                Thread.sleep((totalSamples * 1000L) / sampleRate + 100);
                track.stop();
                track.release();
            } catch (Exception ignored) {
            } finally {
                marchPlaying = false;
            }
        }).start();
        hapticClick(100);
    }

    public void release() {
        try {
            soundPool.release();
        } catch (Exception ignored) {
        }
    }
}
