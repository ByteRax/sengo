package com.mario.assistant.infrastructure.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;
import com.mario.assistant.infrastructure.ui.Diag;
import io.github.hzkitty.RapidOCR;
import io.github.hzkitty.entity.OcrConfig;
import io.github.hzkitty.entity.OcrResult;
import io.github.hzkitty.entity.RecResult;
import org.opencv.core.Point;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** PP-OCRv4 det + rec，所有调用在锁内串行，首次识别时加载模型。 */
public final class PaddleOcrTextReader implements TextReader {
    private static final String TAG = "MarioOCR";
    private final Context context;
    private RapidOCR engine;
    private boolean failed;
    private boolean closed;

    public PaddleOcrTextReader(Context context) { this.context = context.getApplicationContext(); }

    @Override public synchronized boolean isReady() { return engine != null && !closed && !failed; }

    @Override public synchronized List<TextBlock> readText(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return Collections.emptyList();
        return readText(bitmap, new Bounds(0, 0, bitmap.getWidth(), bitmap.getHeight()));
    }

    @Override public synchronized List<TextBlock> readText(Bitmap bitmap, Bounds roi) {
        if (bitmap == null || bitmap.isRecycled() || roi == null || closed) return Collections.emptyList();
        int left = Math.max(0, Math.min(bitmap.getWidth(), roi.left));
        int top = Math.max(0, Math.min(bitmap.getHeight(), roi.top));
        int right = Math.max(left, Math.min(bitmap.getWidth(), roi.right));
        int bottom = Math.max(top, Math.min(bitmap.getHeight(), roi.bottom));
        if (right <= left || bottom <= top || !initialize()) return Collections.emptyList();
        Bitmap crop = null;
        Bitmap software = null;
        long start = SystemClock.elapsedRealtime();
        try {
            crop = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);
            Bitmap input = crop;
            if (crop.getConfig() != Bitmap.Config.ARGB_8888) {
                software = crop.copy(Bitmap.Config.ARGB_8888, false);
                if (software == null) throw new IllegalStateException("cannot create software bitmap");
                input = software;
            }
            List<TextBlock> blocks = new ArrayList<>();
            OcrResult inference = engine.run(input);
            for (RecResult result : inference.getRecRes()) {
                Point[] points = result.getDtBoxes();
                if (points == null || points.length == 0) continue;
                double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
                double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
                for (Point point : points) {
                    x0 = Math.min(x0, point.x); y0 = Math.min(y0, point.y);
                    x1 = Math.max(x1, point.x); y1 = Math.max(y1, point.y);
                }
                blocks.add(new TextBlock(result.getText(), left + (int) Math.floor(x0),
                        top + (int) Math.floor(y0), left + (int) Math.ceil(x1),
                        top + (int) Math.ceil(y1), result.getConfidence()));
            }
            Diag.i(TAG, "inference ms=" + (SystemClock.elapsedRealtime() - start)
                    + " detMs=" + Math.round(inference.getDetTime() * 1000)
                    + " recMs=" + Math.round(inference.getRecTime() * 1000)
                    + " roi=" + new Bounds(left, top, right, bottom) + " lines=" + blocks.size());
            return blocks;
        } catch (Exception | LinkageError e) {
            Diag.e(TAG, "inference failed: " + e);
            failed = true;
            return Collections.emptyList();
        } finally {
            if (software != null && software != crop && software != bitmap) software.recycle();
            if (crop != null && crop != bitmap) crop.recycle();
        }
    }

    private boolean initialize() {
        if (failed || closed) return false;
        if (engine != null) return true;
        long start = SystemClock.elapsedRealtime();
        try {
            File det = checkedModel("det.onnx", ModelIntegrity.DET_SHA256);
            File rec = checkedModel("rec.onnx", ModelIntegrity.REC_SHA256);
            File keys = checkedModel("keys.txt", ModelIntegrity.KEYS_SHA256);
            OcrConfig config = new OcrConfig();
            config.getGlobal().useCls = false;
            config.getGlobal().maxSideLen = 960;
            config.getDet().modelPath = det.getAbsolutePath();
            config.getDet().limitSideLen = 64;
            config.getDet().useDilation = false;
            config.getDet().useArena = false;
            config.getDet().intraOpNumThreads = 4;
            config.getRec().modelPath = rec.getAbsolutePath();
            config.getRec().recKeysPath = keys.getAbsolutePath();
            config.getRec().useArena = false;
            config.getRec().intraOpNumThreads = 4;
            config.getRec().recBatchNum = 4;
            engine = new RapidOCR(context, config);
            Diag.i(TAG, "PP-OCRv4 ready, cls=false, load ms=" + (SystemClock.elapsedRealtime() - start));
            return true;
        } catch (Exception | LinkageError e) {
            failed = true;
            Diag.e(TAG, "PP-OCRv4 unavailable: " + e);
            return false;
        }
    }

    private File checkedModel(String name, String sha) throws IOException {
        try (InputStream input = context.getAssets().open("ocr/" + name)) {
            if (!ModelIntegrity.matches(input, sha)) throw new IOException("invalid asset " + name);
        }
        File dir = new File(context.getCacheDir(), "ocr");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create OCR cache");
        File target = new File(dir, name);
        if (target.isFile()) {
            try (InputStream input = new FileInputStream(target)) {
                if (ModelIntegrity.matches(input, sha)) return target;
            }
        }
        File temporary = File.createTempFile("model-", ".tmp", dir);
        try {
            try (InputStream input = context.getAssets().open("ocr/" + name);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            if (!temporary.renameTo(target)) throw new IOException("cannot install " + name);
            return target;
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    @Override public synchronized void close() {
        closed = true;
        if (engine != null) {
            try { engine.close(); } catch (RuntimeException e) { Diag.e(TAG, "close failed: " + e); }
            engine = null;
        }
    }
}
