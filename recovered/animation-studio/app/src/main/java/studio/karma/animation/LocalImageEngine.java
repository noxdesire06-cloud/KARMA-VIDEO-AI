package studio.karma.animation;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class LocalImageEngine {
    private static final String MODEL_URL = "https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF/resolve/"
            + "031b5f5df991f511b3f5fa8fed6d99048ababb69/stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf";
    private static final String MODEL_DIGEST = "b8944e9fe0b69b36ae1b5bb0185b3a7b8ef14347fe0fa9af6c64c4829022261f";
    private static final long MODEL_SIZE = 1566768416L;
    private static final boolean NATIVE_LOADED;
    static {
        boolean loaded = false;
        try { System.loadLibrary("karma_local_image"); loaded = true; }
        catch (LinkageError ignored) {}
        NATIVE_LOADED = loaded;
    }

    private static LocalImageEngine instance;

    static synchronized LocalImageEngine get(Context context) {
        if (instance == null) instance = new LocalImageEngine(context.getApplicationContext());
        return instance;
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final File model;
    private volatile long downloadBytes;
    private volatile boolean downloading;
    private volatile String downloadError = "";
    private int jobId;
    private boolean running;
    private String jobResult = "";
    private long nativeContext; // Accessed only from the worker.

    private LocalImageEngine(Context context) {
        model = new File(context.getFilesDir(), "sd15-" + MODEL_DIGEST.substring(0, 16) + ".gguf");
    }

    @JavascriptInterface public boolean supported() { return NATIVE_LOADED; }
    @JavascriptInterface public boolean ready() { return supported() && model.length() == MODEL_SIZE; }

    @JavascriptInterface public synchronized String install() {
        if (!supported()) return "Moteur local indisponible sur cet appareil.";
        if (ready() || downloading) return "";
        if (model.getParentFile().getUsableSpace() < MODEL_SIZE + 150000000L)
            return "Espace insuffisant. Prévoyez environ 1,8 Go libres.";
        downloadBytes = 0;
        downloadError = "";
        downloading = true;
        worker.execute(this::download);
        return "";
    }

    @JavascriptInterface public String installation() {
        return json("ready", ready(), "running", downloading, "bytes", downloadBytes, "total", MODEL_SIZE, "error", downloadError);
    }

    private void download() {
        File part = new File(model.getParentFile(), "sd15-download.part");
        HttpURLConnection connection = null;
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            connection = (HttpURLConnection) new URL(MODEL_URL).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK)
                throw new IOException("Téléchargement du modèle indisponible (HTTP " + connection.getResponseCode() + ").");
            try (InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(part)) {
                byte[] buffer = new byte[131072];
                for (int read; (read = input.read(buffer)) != -1;) {
                    if (read > MODEL_SIZE - downloadBytes) throw new IOException("Taille du modèle inattendue.");
                    output.write(buffer, 0, read);
                    sha256.update(buffer, 0, read);
                    downloadBytes += read;
                }
                output.getFD().sync();
            }
            if (downloadBytes != MODEL_SIZE || !MessageDigest.isEqual(sha256.digest(), expectedDigest()))
                throw new IOException("Le modèle téléchargé est incomplet ou son empreinte SHA256 diffère.");
            if (!part.renameTo(model)) throw new IOException("Impossible de conserver le modèle sur le téléphone.");
        } catch (Exception error) {
            downloadError = describe(error, "Impossible de télécharger le modèle.");
        } finally {
            if (connection != null) connection.disconnect();
            part.delete();
            downloading = false;
        }
    }

    private static byte[] expectedDigest() {
        byte[] bytes = new byte[32];
        for (int i = 0; i < bytes.length; i++)
            bytes[i] = (byte) Integer.parseInt(MODEL_DIGEST.substring(i * 2, i * 2 + 2), 16);
        return bytes;
    }

    @JavascriptInterface public synchronized int start(String reference, String mask, String prompt,
                                                        int seed, int steps, double strength) {
        if (!ready() || running || reference == null || reference.length() > 1600000 ||
                !reference.startsWith("data:image/jpeg;base64,") || mask == null || mask.length() > 150 ||
                prompt == null || prompt.isEmpty() || prompt.length() > 1800 ||
                steps < 4 || steps > 20 || !Double.isFinite(strength) || strength < .1 || strength > .95) return 0;
        return enqueue(() -> edit(reference, mask, prompt, seed, steps, strength));
    }

    @JavascriptInterface public synchronized int startText(String prompt, int seed) {
        if (!ready() || running || prompt == null || prompt.trim().isEmpty() || prompt.length() > 1800) return 0;
        return enqueue(() -> {
            int edge = 384;
            byte[] result = nativeGenerate(context(), edge, prompt, seed, 16);
            return encodePng(result, edge, new Rect(0, 0, edge, edge));
        });
    }

    private int enqueue(Callable<String> operation) {
        int id = ++jobId;
        running = true;
        jobResult = "";
        worker.execute(() -> completeEdit(id, operation));
        return id;
    }

    @JavascriptInterface public synchronized String result(int id) {
        if (id != jobId || id == 0) return json("error", "Cette génération n’est plus disponible.");
        return running ? json("running", true) : jobResult;
    }

    private void completeEdit(int id, Callable<String> operation) {
        String output;
        try {
            output = json("image", operation.call());
        } catch (Exception | LinkageError error) {
            if (nativeContext != 0) { nativeClose(nativeContext); nativeContext = 0; }
            output = json("error", describe(error, "Génération locale impossible."));
        } catch (OutOfMemoryError error) {
            if (nativeContext != 0) { nativeClose(nativeContext); nativeContext = 0; }
            output = json("error", "Mémoire insuffisante pour générer l’image.");
        }
        synchronized (this) {
            if (jobId == id) { jobResult = output; running = false; }
        }
    }

    private String edit(String reference, String maskJson, String prompt, int seed, int steps, double strength) throws Exception {
        byte[] jpeg = Base64.decode(reference.substring(reference.indexOf(',') + 1), Base64.DEFAULT);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, bounds);
        if (bounds.outWidth < 1 || bounds.outHeight < 1 || bounds.outWidth > 512 || bounds.outHeight > 512)
            throw new IOException("Dimensions de référence invalides.");
        Bitmap original = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        if (original == null) throw new IOException("Image de référence illisible.");

        int edge = 320;
        int w = Math.max(1, (int) Math.round(edge * original.getWidth() / (double) Math.max(original.getWidth(), original.getHeight())));
        int h = Math.max(1, (int) Math.round(edge * original.getHeight() / (double) Math.max(original.getWidth(), original.getHeight())));
        int x = (edge - w) / 2, y = (edge - h) / 2;
        Rect content = new Rect(x, y, x + w, y + h);
        Bitmap canvasImage = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(canvasImage);
            canvas.drawColor(Color.rgb(127, 127, 127));
            canvas.drawBitmap(original, null, content, new Paint(Paint.FILTER_BITMAP_FLAG));
            int[] pixels = new int[edge * edge];
            canvasImage.getPixels(pixels, 0, edge, 0, 0, edge, edge);
            byte[] rgb = new byte[3 * pixels.length], mask = new byte[pixels.length];
            int[] selection = selection(maskJson, content);
            for (int i = 0; i < pixels.length; i++) {
                rgb[3*i] = (byte) Color.red(pixels[i]);
                rgb[3*i+1] = (byte) Color.green(pixels[i]);
                rgb[3*i+2] = (byte) Color.blue(pixels[i]);
                int row = i / edge, col = i % edge;
                if (col >= selection[0] && col < selection[2] && row >= selection[1] && row < selection[3])
                    mask[i] = (byte) 255;
            }
            byte[] output = nativeEdit(context(), rgb, mask, edge, edge, prompt, seed, steps, strength);
            if (java.util.Arrays.equals(rgb, output)) throw new IOException("La zone sélectionnée est restée identique.");
            return encodePng(output, edge, content);
        } finally {
            canvasImage.recycle();
            original.recycle();
        }
    }

    private long context() throws IOException {
        if (nativeContext == 0) nativeContext = nativeOpen(model.getAbsolutePath(),
                Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors())));
        if (nativeContext == 0) throw new IOException("Chargement du modèle local impossible.");
        return nativeContext;
    }

    private static String encodePng(byte[] rgb, int edge, Rect crop) throws IOException {
        if (rgb == null || rgb.length != edge * edge * 3) throw new IOException("Aucune image locale générée.");
        int[] editedPixels = new int[crop.width() * crop.height()];
        for (int row = 0; row < crop.height(); row++) {
            for (int col = 0; col < crop.width(); col++) {
                int offset = 3 * ((row + crop.top) * edge + col + crop.left);
                editedPixels[row * crop.width() + col] = Color.rgb(rgb[offset] & 255, rgb[offset + 1] & 255, rgb[offset + 2] & 255);
            }
        }
        Bitmap edited = Bitmap.createBitmap(editedPixels, crop.width(), crop.height(), Bitmap.Config.ARGB_8888);
        try (ByteArrayOutputStream png = new ByteArrayOutputStream()) {
            if (!edited.compress(Bitmap.CompressFormat.PNG, 100, png)) throw new IOException("PNG local indisponible.");
            return "data:image/png;base64," + Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP);
        } finally { edited.recycle(); }
    }

    private static int[] selection(String mask, Rect content) throws Exception {
        JSONArray box = new JSONArray(mask);
        if (box.length() != 4) throw new IOException("Choisissez une zone à redessiner.");
        double[] coords = new double[4];
        for (int i = 0; i < coords.length; i++) {
            coords[i] = box.getDouble(i);
            if (!Double.isFinite(coords[i]) || coords[i] < 0 || coords[i] > 1)
                throw new IOException("Zone de redessin invalide.");
        }
        if (coords[2] - coords[0] < .04 || coords[3] - coords[1] < .04)
            throw new IOException("Sélection trop petite.");
        return new int[]{content.left + (int) Math.floor(coords[0] * content.width()),
                content.top + (int) Math.floor(coords[1] * content.height()),
                content.left + (int) Math.ceil(coords[2] * content.width()),
                content.top + (int) Math.ceil(coords[3] * content.height())};
    }

    private static String describe(Throwable error, String fallback) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? fallback : message;
    }

    private static String json(Object... args) {
        JSONObject result = new JSONObject();
        try { for (int i = 0; i < args.length; i += 2) result.put((String) args[i], args[i+1]); }
        catch (org.json.JSONException error) { return "{\"error\":\"Réponse locale invalide.\"}"; }
        return result.toString();
    }

    private static native long nativeOpen(String model, int threads) throws IOException;
    private static native byte[] nativeEdit(long context, byte[] rgb, byte[] mask, int width, int height,
                                            String prompt, int seed, int steps, double strength) throws IOException;
    private static native byte[] nativeGenerate(long context, int edge, String prompt, int seed, int steps) throws IOException;
    private static native void nativeClose(long context);
}
