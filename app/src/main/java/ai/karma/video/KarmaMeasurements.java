package ai.karma.video;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class KarmaMeasurements {
    private static final long SAMPLE_MS = 2_000;
    private static final int MAX_REPORTS = 100;
    private static final ScheduledThreadPoolExecutor SAMPLER = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "karma-measurements");
        thread.setDaemon(true);
        return thread;
    });

    static { SAMPLER.setRemoveOnCancelPolicy(true); }

    private KarmaMeasurements() {}

    public static Span start(Context context, String operation, JSONObject parameters) {
        return new Span(context.getApplicationContext(), operation, parameters);
    }

    private static File directory(Context context) {
        return new File(context.getFilesDir(), "karma-measurements");
    }

    private static File[] reports(Context context) {
        File[] files = directory(context).listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return new File[0];
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        return files;
    }

    public static int count(Context context) { return Math.min(reports(context).length, MAX_REPORTS); }

    public static JSONObject history(Context context) throws Exception {
        JSONArray records = new JSONArray();
        File[] files = reports(context);
        for (int i = 0; i < Math.min(files.length, MAX_REPORTS); i++) {
            try {
                records.put(new JSONObject(new String(Files.readAllBytes(files[i].toPath()), StandardCharsets.UTF_8)));
            } catch (Exception e) {
                Log.w("KarmaMeasurements", "A local report could not be read", e);
            }
        }
        return new JSONObject().put("schema", 1).put("records", records);
    }

    public static JSONObject video(Context context, Uri uri) {
        JSONObject result = new JSONObject();
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(context, uri);
            putNumber(result, "width", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            putNumber(result, "height", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            putNumber(result, "duration_ms", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            putNumber(result, "frames", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT));
            putNumber(result, "rotation_degrees", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
            if (result.optLong("frames") > 0 && result.optLong("duration_ms") > 0) {
                result.put("fps_from_metadata", result.getLong("frames") * 1000.0 / result.getLong("duration_ms"));
            }
            result.put("has_audio", "yes".equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)));
        } catch (Exception e) {
            Log.w("KarmaMeasurements", "Video metadata unavailable", e);
        } finally {
            try { reader.release(); } catch (Exception ignored) {}
        }
        try (android.content.res.AssetFileDescriptor asset = context.getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (asset != null && asset.getLength() >= 0) result.put("bytes", asset.getLength());
        } catch (Exception ignored) {}
        return result;
    }

    private static void putNumber(JSONObject object, String key, String value) throws Exception {
        if (value != null) object.put(key, Long.parseLong(value));
    }

    public static final class Span {
        private final Context context;
        private final String operation;
        private final JSONObject parameters;
        private final long startedMs = SystemClock.elapsedRealtime();
        private final long timestamp = System.currentTimeMillis();
        private final ScheduledFuture<?> samples;
        private int sampleCount;
        private long peakRssKiB = -1;
        private int peakThermalStatus = -1;
        private int peakBatteryTenthsC = Integer.MIN_VALUE;
        private int chargeStart = Integer.MIN_VALUE;
        private int chargeEnd = Integer.MIN_VALUE;
        private boolean powerStateKnown = true;
        private boolean plugged;
        private boolean finished;

        private Span(Context context, String operation, JSONObject parameters) {
            this.context = context;
            this.operation = operation;
            this.parameters = parameters;
            sample();
            samples = SAMPLER.scheduleWithFixedDelay(this::sample, SAMPLE_MS, SAMPLE_MS, TimeUnit.MILLISECONDS);
        }

        private synchronized void sample() {
            if (finished) return;
            sampleCount++;
            try (BufferedReader status = new BufferedReader(new FileReader("/proc/self/status"))) {
                String line;
                while ((line = status.readLine()) != null) {
                    if (line.startsWith("VmRSS:")) {
                        peakRssKiB = Math.max(peakRssKiB, Long.parseLong(line.substring(6).trim().split("\\s+")[0]));
                        break;
                    }
                }
            } catch (Exception ignored) {}
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    PowerManager manager = context.getSystemService(PowerManager.class);
                    if (manager != null) peakThermalStatus = Math.max(peakThermalStatus, manager.getCurrentThermalStatus());
                } catch (RuntimeException ignored) {}
            }
            try {
                Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (battery == null || !battery.hasExtra(BatteryManager.EXTRA_PLUGGED)) powerStateKnown = false;
                else plugged |= battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                if (battery != null) peakBatteryTenthsC = Math.max(peakBatteryTenthsC,
                        battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE));
                BatteryManager manager = context.getSystemService(BatteryManager.class);
                chargeEnd = manager == null ? Integer.MIN_VALUE :
                        manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if (sampleCount == 1) chargeStart = chargeEnd;
            } catch (RuntimeException ignored) {
                powerStateKnown = false;
            }
        }

        public synchronized void finish(String outcome, JSONObject output) {
            if (finished) return;
            long elapsed = SystemClock.elapsedRealtime() - startedMs;
            sample();
            finished = true;
            samples.cancel(false);
            try {
                JSONObject report = new JSONObject()
                        .put("operation", operation).put("outcome", outcome)
                        .put("started_epoch_ms", timestamp).put("elapsed_ms", elapsed)
                        .put("android_api", Build.VERSION.SDK_INT).put("device_model", Build.MODEL)
                        .put("abi", Build.SUPPORTED_ABIS[0])
                        .put("process", processRole())
                        .put("sample_interval_ms", SAMPLE_MS).put("samples", sampleCount)
                        .put("peak_sampled_process_rss_kib", peakRssKiB >= 0 ? peakRssKiB : JSONObject.NULL)
                        .put("peak_android_thermal_status", peakThermalStatus >= 0 ? peakThermalStatus : JSONObject.NULL)
                        .put("peak_battery_c", peakBatteryTenthsC == Integer.MIN_VALUE ? JSONObject.NULL : peakBatteryTenthsC / 10.0)
                        .put("device_battery_delta_uah", powerStateKnown && !plugged && chargeStart > 0 && chargeEnd > 0
                                ? chargeStart - chargeEnd : JSONObject.NULL)
                        .put("parameters", parameters).put("output", output);
                File directory = directory(context);
                if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory()) return;
                AtomicFile target = new AtomicFile(new File(directory, timestamp + "-" + UUID.randomUUID() + ".json"));
                FileOutputStream stream = target.startWrite();
                try {
                    stream.write((report.toString() + "\n").getBytes(StandardCharsets.UTF_8));
                    target.finishWrite(stream);
                } catch (Exception error) {
                    target.failWrite(stream);
                    throw error;
                }
                File[] files = reports(context);
                for (int i = MAX_REPORTS; i < files.length; i++) files[i].delete();
            } catch (Exception e) {
                Log.w("KarmaMeasurements", "Could not save a local measurement", e);
            }
        }
    }

    private static String processRole() {
        String name = android.app.Application.getProcessName();
        if (name.endsWith(":engine_unified_cpu")) return "engine_unified_cpu";
        if (name.endsWith(":engine_unified_vulkan")) return "engine_unified_vulkan";
        return name.endsWith(":engine") ? "engine" : "app";
    }
}
